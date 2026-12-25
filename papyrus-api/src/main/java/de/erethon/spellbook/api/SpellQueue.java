package de.erethon.spellbook.api;

import de.erethon.papyrus.telemetry.CastOutcome;
import de.erethon.papyrus.telemetry.Telemetry;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.plugin.PluginManager;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

public class SpellQueue {

    SpellbookAPI spellbookAPI;
    private final List<SpellbookSpell> queue = new ArrayList<>();
    private final Set<SpellbookSpell> activeSpells = new LinkedHashSet<>();

    private final PluginManager pluginManager = Bukkit.getServer().getPluginManager();

    private int maxActiveSpellsPerTick;
    private int currentActiveSpells;
    private int maxSpellsPerTick;
    private int currentSpells;

    private final Server server;

    private static final long OVERFLOW_WARNING_INTERVAL = TimeUnit.SECONDS.toNanos(5);
    private long lastOverflowWarning = System.nanoTime() - OVERFLOW_WARNING_INTERVAL;

    /** How many spells may run in a tick while the average tick takes longer than the threshold. */
    private record Limits(double threshold, int activeSpells, int newSpells) {}

    private static final List<Limits> DEFAULT_LIMITS = List.of(new Limits(50, 8, 2), new Limits(40, 16, 4),
            new Limits(30, 32, 8), new Limits(20, 64, 16), new Limits(Double.NEGATIVE_INFINITY, 128, 64));
    private List<Limits> limits = DEFAULT_LIMITS; // From the highest threshold down, the last one always applies

    // configuration
    private YamlConfiguration config;
    private File configFile;

    public SpellQueue(SpellbookAPI spellbookAPI) {
        this.spellbookAPI = spellbookAPI;
        this.server = spellbookAPI.getServer();
        loadOrCreateConfig();
    }

    private void loadOrCreateConfig() {
        try {
            configFile = new File("spellbook.yml");
            if (!configFile.exists()) {
                // copy default from resources
                InputStream in = getClass().getClassLoader().getResourceAsStream("spellbook.yml");
                if (in != null) {
                    Files.copy(in, configFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    spellbookAPI.getServer().getLogger().info("Created default spellbook.yml in server root");
                } else {
                    // no resource bundled, create an empty file
                    configFile.createNewFile();
                    spellbookAPI.getServer().getLogger().info("Created empty spellbook.yml in server root");
                }
            }
            config = YamlConfiguration.loadConfiguration(configFile);
        } catch (IOException e) {
            spellbookAPI.getServer().getLogger().log(Level.SEVERE, "Could not load or create spellbook.yml: " + e.getMessage());
            e.printStackTrace();
            config = null;
        }
        limits = readLimits();
    }

    public void reloadConfig() {
        if (configFile == null) configFile = new File("spellbook.yml");
        try {
            config = YamlConfiguration.loadConfiguration(configFile);
            limits = readLimits();
            spellbookAPI.getServer().getLogger().info("Reloaded spellbook.yml");
        } catch (Exception e) {
            spellbookAPI.getServer().getLogger().log(Level.WARNING, "Failed to reload spellbook.yml: " + e.getMessage());
        }
    }

    public void run() {
        currentSpells = 0;
        currentActiveSpells = 0;
        updateMaxSpellsPerTick();
        List<SpellbookSpell> activeSpellsToTick = List.copyOf(activeSpells);
        for (SpellbookSpell spell : activeSpellsToTick) {
            currentActiveSpells++;
            if (currentActiveSpells >= maxActiveSpellsPerTick) {
                warnOverflow("Active spell queue overflow! " + activeSpells.size() + "/" + maxActiveSpellsPerTick);
                // Those that had their turn go to the back, so the rest comes first in the next tick
                for (SpellbookSpell ticked : activeSpellsToTick.subList(0, currentActiveSpells - 1)) {
                    if (activeSpells.remove(ticked)) activeSpells.add(ticked);
                }
                break;
            }
            if (!activeSpells.contains(spell)) {
                continue;
            }
            try {
                if (spell.shouldRemove()) {
                    activeSpells.remove(spell);
                    spell.getCaster().removeActiveSpell(spell); // Instant and rejected spells never tick, so they don't do this themselves
                } else if (canTickSpell(spell)){
                    spell.tick();
                }
            } catch (Exception e) {
                server.getLogger().log(Level.SEVERE, "An error occurred while executing " + spell.getId() + " for " + spell.getCaster().getName() + ": " + e.getMessage());
                e.printStackTrace();
            }

        }

        int spellsToProcess = queue.size();
        while (!queue.isEmpty() && currentSpells < spellsToProcess) {
            currentSpells++;
            if (currentSpells >= maxSpellsPerTick) {
                warnOverflow("New spell queue overflow! " + queue.size() + "/" + maxSpellsPerTick);
                break;
            }
            SpellbookSpell spell = queue.remove(0);
            try {
                SpellCastEvent event = new SpellCastEvent(spell.getCaster(), spell, spell.getData());
                pluginManager.callEvent(event);
                if (event.isCancelled()) {
                    Telemetry.cast(spell.getCaster(), spell.getData(), null, CastOutcome.CANCELLED);
                    continue;
                }
                if (!canCastSpell(spell)) {
                    Telemetry.cast(spell.getCaster(), spell.getData(), null, CastOutcome.PREVENTED);
                    continue;
                }
                try {
                    Telemetry.takeCastProblem();
                    spell.ready();
                    CastOutcome problem = Telemetry.takeCastProblem();
                    if (spell.failed) {
                        Telemetry.cast(spell.getCaster(), spell.getData(), null, problem == null ? CastOutcome.REQUIREMENT : problem);
                    } else {
                        Telemetry.cast(spell.getCaster(), spell.getData(), spell.getUuid(), CastOutcome.CAST);
                    }
                } catch (Exception exception) {
                    server.getLogger().log(Level.SEVERE, "An error occurred while readying " + spell.getId() + " for " + spell.getCaster().getName() + ": " + exception.getMessage());
                    exception.printStackTrace();
                }
                activeSpells.add(spell);
                spell.getCaster().addActiveSpell(spell);
            } catch (Exception e) {
                server.getLogger().log(Level.SEVERE, "An error occurred while readying " + spell.getId() + " for " + spell.getCaster().getName() + ": " + e.getMessage());
                e.printStackTrace();
            }
        }
    }

    private void warnOverflow(String message) {
        long now = System.nanoTime();
        if (now - lastOverflowWarning < OVERFLOW_WARNING_INTERVAL) return;
        lastOverflowWarning = now;
        server.getLogger().warning(message + " | Tick time: " + server.getAverageTickTime());
    }

    private void updateMaxSpellsPerTick() {
        double tickTime = server.getAverageTickTime();
        for (Limits limit : limits) {
            if (tickTime > limit.threshold()) {
                maxActiveSpellsPerTick = limit.activeSpells();
                maxSpellsPerTick = limit.newSpells();
                return;
            }
        }
    }

    /** Reads the mspt section. Without any valid thresholds in it, the defaults apply. */
    private List<Limits> readLimits() {
        List<Limits> read = new ArrayList<>();
        if (config != null) {
            for (Map<?, ?> entry : config.getMapList("mspt.thresholds")) {
                double threshold = toDouble(entry.get("threshold"));
                if (Double.isNaN(threshold)) {
                    server.getLogger().warning("Ignoring an entry without a valid threshold in spellbook.yml");
                    continue;
                }
                read.add(new Limits(threshold, toInt(entry.get("maxActiveSpellsPerTick"), fallbackActiveForThreshold(threshold)),
                        toInt(entry.get("maxSpellsPerTick"), fallbackNewForThreshold(threshold))));
            }
        }
        if (read.isEmpty()) return DEFAULT_LIMITS;
        read.sort(Comparator.comparingDouble(Limits::threshold).reversed());
        read.add(new Limits(Double.NEGATIVE_INFINITY, config.getInt("mspt.default.maxActiveSpellsPerTick", 128),
                config.getInt("mspt.default.maxSpellsPerTick", 64)));
        return List.copyOf(read);
    }

    private static double toDouble(Object o) {
        if (o == null) return Double.NaN;
        if (o instanceof Number) return ((Number) o).doubleValue();
        try {
            return Double.parseDouble(o.toString());
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    private static int toInt(Object o, int fallback) {
        if (o == null) return fallback;
        if (o instanceof Number) return ((Number) o).intValue();
        try {
            return Integer.parseInt(o.toString());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static int fallbackActiveForThreshold(double thr) {
        if (thr >= 50.0) return 8;
        if (thr >= 40.0) return 16;
        if (thr >= 30.0) return 32;
        if (thr >= 20.0) return 64;
        return 128;
    }

    private static int fallbackNewForThreshold(double thr) {
        if (thr >= 50.0) return 2;
        if (thr >= 40.0) return 4;
        if (thr >= 30.0) return 8;
        if (thr >= 20.0) return 16;
        return 64;
    }

    public SpellbookSpell addToQueue(SpellbookSpell spell) {
        queue.add(spell);
        return spell;
    }

    public void clear() {
        queue.clear();
        activeSpells.clear();
    }

    private boolean canCastSpell(SpellbookSpell spell) {
        for (SpellbookSpell spellbookSpell : new ArrayList<>(spell.getCaster().getActiveSpells())) {
            if (!spellbookSpell.onCast(spell)) {
                return false;
            }
        }
        for (SpellEffect effect : new ArrayList<>(spell.getCaster().getEffects())) {
            if (!effect.onCast(spell)) {
                return false;
            }
        }
        return true;
    }

    private boolean canTickSpell(SpellbookSpell spell) {
        for (SpellbookSpell spellbookSpell : new ArrayList<>(spell.getCaster().getActiveSpells())) {
            if (!spellbookSpell.onSpellTick(spell)) {
                return false;
            }
        }
        for (SpellEffect effect : new ArrayList<>(spell.getCaster().getEffects())) {
            if (!effect.onSpellTick(spell)) {
                 return false;
            }
        }
        return true;
    }

}
