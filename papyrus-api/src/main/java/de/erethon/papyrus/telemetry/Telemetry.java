package de.erethon.papyrus.telemetry;

import de.erethon.spellbook.api.SpellData;
import org.bukkit.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Where plugins and the server record data for balancing. Does nothing until a plugin installs a sink, so nobody has
 * to depend on the plugin that collects it.
 */
public final class Telemetry {

    private static final Logger LOGGER = Logger.getLogger("Telemetry");
    private static final int LOGGED_FAILURES = 10;

    private static volatile @Nullable TelemetrySink sink;
    private static int failures;
    /** Why the skill that is being cast right now cannot start. Only used on the main thread. */
    private static @Nullable CastOutcome castProblem;

    private Telemetry() {
    }

    public static void install(@NotNull TelemetrySink newSink) {
        sink = newSink;
    }

    /** Does nothing if another sink has been installed since. */
    public static void uninstall(@NotNull TelemetrySink oldSink) {
        if (sink == oldSink) sink = null;
    }

    /** Whether anything is recorded. Lets callers skip work that is only needed for the record. */
    public static boolean isActive() {
        return sink != null;
    }

    public static void hit(@NotNull CombatHit hit) {
        send(target -> target.onHit(hit));
    }

    public static void rejected(@NotNull RejectedHit hit) {
        send(target -> target.onRejectedHit(hit));
    }

    public static void heal(@NotNull CombatHeal heal) {
        send(target -> target.onHeal(heal));
    }

    public static void cast(@NotNull LivingEntity caster, @NotNull SpellData spell, @Nullable UUID castId, @NotNull CastOutcome outcome) {
        send(target -> target.onCast(caster, spell, castId, outcome));
    }

    public static void contentPublished(@NotNull String author, @NotNull Collection<String> files) {
        send(target -> target.onContentPublished(author, files));
    }

    /** Skills call this when they tell the caster why they do not work. */
    public static void castProblem(@NotNull CastOutcome reason) {
        castProblem = reason;
    }

    /** @return the last reason since the previous call, or null */
    public static @Nullable CastOutcome takeCastProblem() {
        CastOutcome reason = castProblem;
        castProblem = null;
        return reason;
    }

    /** A mistake while recording must never stop damage or a skill. */
    private static void send(Consumer<TelemetrySink> action) {
        TelemetrySink target = sink;
        if (target == null) return;
        try {
            action.accept(target);
        } catch (RuntimeException | LinkageError exception) {
            if (failures++ < LOGGED_FAILURES) LOGGER.log(Level.WARNING, "Could not record telemetry", exception);
        }
    }
}
