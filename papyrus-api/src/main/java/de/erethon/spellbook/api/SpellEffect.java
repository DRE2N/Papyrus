package de.erethon.spellbook.api;

import de.erethon.papyrus.PDamageType;
import de.erethon.papyrus.combat.CombatContext;
import de.erethon.papyrus.combat.CombatSource;
import org.bukkit.entity.LivingEntity;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class SpellEffect {

    protected LivingEntity target;
    protected final LivingEntity caster;
    public final EffectData data;
    private @Nullable CombatSource originSource;

    protected int ticksLeft;
    protected int stacks;
    protected final List<Integer> stackDurations = new ArrayList<>();

    public SpellEffect(EffectData data, LivingEntity caster, LivingEntity target, int duration, int stacks) {
        this.data = data;
        this.caster = caster;
        this.target = target;
        this.stacks = stacks;
        this.originSource = CombatContext.current();

        for (int i = 0; i < stacks; i++) {
            this.stackDurations.add(duration);
        }
        this.ticksLeft = duration;
    }

    public void tick() {
        try (CombatContext.Scope ignored = CombatContext.enter(CombatSource.effect(this))) {
            if (!stackDurations.isEmpty()) {
                stackDurations.replaceAll(t -> t - 1);
                stackDurations.removeIf(t -> t <= 0);
                this.stacks = stackDurations.size();
                this.ticksLeft = stackDurations.isEmpty() ? 0 : Collections.max(stackDurations);
            } else {
                ticksLeft--;
                stacks = 0;
            }

            onTick();
        }
    }

    public void add(int duration, int stacksToAdd) {
        CombatSource applyingSource = CombatContext.current();
        if (applyingSource != null && applyingSource.type() != CombatSource.Type.EFFECT) {
            originSource = applyingSource;
        }
        try (CombatContext.Scope ignored = CombatContext.enter(CombatSource.effect(this))) {
            if (data.getStackMode() == EffectData.StackMode.PROLONG) {
                stackDurations.replaceAll(t -> prolong(t, duration, data.getMaxDuration()));
                if (stackDurations.isEmpty()) {
                    stackDurations.add(duration);
                }

            } else if (data.getStackMode() == EffectData.StackMode.INTENSIFY) {
                for (int i = 0; i < stacksToAdd; i++) {
                    if (this.stackDurations.size() < data.getMaxStacks()) {
                        this.stackDurations.add(duration);
                    }
                }
            }

            this.stacks = stackDurations.size();
            this.ticksLeft = stackDurations.isEmpty() ? 0 : Collections.max(stackDurations);

            onApply();
        }
    }

    /** Whether there is room for any of it. What goes beyond the cap is cut off when it is added. */
    public boolean canAdd(int duration, int newStacks) {
        if (data.getStackMode() == EffectData.StackMode.INTENSIFY) {
            return this.stacks < data.getMaxStacks();
        }
        if (data.getStackMode() == EffectData.StackMode.PROLONG) {
            return this.ticksLeft < data.getMaxDuration();
        }

        return true;
    }

    /** A longer time, up to the cap. A time that is already beyond the cap stays as it is. */
    static int prolong(int ticks, int added, int maxDuration) {
        return Math.max(ticks, Math.min(ticks + added, maxDuration));
    }

    public boolean shouldRemove() {
        return stackDurations.isEmpty() || ticksLeft <= 0;
    }

    public void onTick() {
    }

    public void onApply() {
    }

    public void onRemove() {
    }

    /**
     * @return what this effect currently multiplies all damage of its target with, shown to players. The server applies
     * it to every hit, so onAttack must not do it again.
     */
    public double damageDealtFactor() {
        return 1;
    }

    /** @return what this effect currently multiplies all damage against its target with, shown to players */
    public double damageTakenFactor() {
        return 1;
    }

    public double onDamage(LivingEntity damager, double damage, PDamageType type) {
        return damage;
    }

    public double onAttack(LivingEntity target, double damage, PDamageType type) {
        return damage;
    }

    public boolean onCast(SpellbookSpell spell) {
        return true;
    }

    public boolean onSpellTick(SpellbookSpell spell) {
        return true;
    }

    public boolean onRemoveEffect(SpellEffect effect) {
        return true;
    }

    public boolean onAddEffect(SpellEffect effect, boolean isNew) {
        return true;
    }

    public int getStacks() {
        return stacks;
    }

    public void setStacks(int stacks) {

        int diff = stacks - this.stackDurations.size();

        if (diff > 0) {
            int duration = this.ticksLeft > 0 ? this.ticksLeft : 20; // Default or current
            for (int i = 0; i < diff; i++) {
                this.stackDurations.add(duration);
            }
        } else if (diff < 0) {
            for (int i = 0; i < Math.abs(diff); i++) {
                if (!stackDurations.isEmpty()) {
                    Integer min = Collections.min(stackDurations);
                    stackDurations.remove(min);
                }
            }
        }
        this.stacks = stackDurations.size();
    }

    public int getTicksLeft() {
        return ticksLeft; // Returns the duration of the stack that lasts the longest
    }

    public void setTicksLeft(int ticksLeft) {
        this.ticksLeft = ticksLeft;
        this.stackDurations.replaceAll(t -> ticksLeft);
    }

    public LivingEntity getCaster() {
        return caster;
    }

    public LivingEntity getTarget() {
        return target;
    }

    public @Nullable CombatSource getOriginSource() {
        return originSource;
    }

    public void setTarget(LivingEntity target) {
        this.target = target;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj instanceof SpellEffect other) {
            return other.data.equals(data);
        }
        return false;
    }

    // Effects are kept in hash sets, which only find them again if equal effects have the same hash.
    @Override
    public int hashCode() {
        return data.hashCode();
    }
}
