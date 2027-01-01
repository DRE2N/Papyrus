package de.erethon.spellbook.api;

import de.erethon.papyrus.PDamageType;
import de.erethon.papyrus.combat.CombatContext;
import de.erethon.papyrus.combat.CombatSource;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import de.erethon.papyrus.combat.CombatMath;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.Set;

public interface SpellCaster {
    default void cast(SpellData spellData) {
        if (!canCast(spellData)) {
            return;
        }
        spellData.queue((LivingEntity) this);
    }

    /**
     * Shortcut method
     */
    Location getLocation();

    /**
     * @return A map of SpellData and long timestamps.
     * The timestamp is the time when a Spell was last cast successfully.
     */
    Map<SpellData, Long> getUsedSpells();

    /**
     * @return the SpelLEffects currently active on this SpellCaster
     */
    Set<SpellEffect> getEffects();

    /**
     * @return a Set of SpellbookSpells that were added using addPassiveSpell()
     * @deprecated PassiveSpells should be replaced by SpellTraits if possible
     */
    @Deprecated
    Set<SpellbookSpell> getPassiveSpells();

    /**
     * @return a Set of SpellbookSpells that are currently active (being ticked and not expired) on this SpellCaster
     */
    Set<SpellbookSpell> getActiveSpells();

    /**
     * @return a Set of Spells this SpellCaster could use. Spell can be added using addSpell() and removeSpell()
     */
    Set<SpellData> getUnlockedSpells();
    @Deprecated
    Set<SpellData> getUnlockedPassives();

    /**
     * @return a Set of SpellTraits that are currently on the SpelLCaster.
     * All traits in this set will receive triggers.
     */
    Set<SpellTrait> getActiveTraits();

    /**
     * @return a Set of Tags that are currently on the SpellCaster.
     */
    Set<String> getTags();

    boolean isChanneling();

    void setChanneling(boolean channeling);

    default void tick() {
        // This runs for every living entity in every tick, and most have neither effects nor traits to copy.
        Set<SpellEffect> effects = getEffects();
        for (SpellEffect effect : effects.isEmpty() ? Collections.<SpellEffect>emptyList() : new ArrayList<>(effects)) {
            if (!getEffects().contains(effect)) {
                continue;
            }
            if (effect.shouldRemove()) {
                SpellEffectRemoveEvent event = new SpellEffectRemoveEvent(this, effect, effect.data, SpellEffectRemoveEvent.Reason.EXPIRED);
                event.callEvent();
                if (event.isCancelled()) {
                    continue; // The other effects and the traits still have to tick
                }
                try (CombatContext.Scope ignored = CombatContext.enter(CombatSource.effect(effect))) {
                    effect.onRemove();
                }
                getEffects().remove(effect);
                for (SpellEffect eventEffect: new ArrayList<>(getEffects())) {
                    try (CombatContext.Scope ignored = CombatContext.enter(CombatSource.effect(eventEffect))) {
                        eventEffect.onRemoveEffect(effect);
                    }
                }} else {
                effect.tick();
            }
        }
        Set<SpellTrait> traits = getActiveTraits();
        for (SpellTrait trait : traits.isEmpty() ? Collections.<SpellTrait>emptyList() : new ArrayList<>(traits)) {
            if (!trait.active) {
                continue;
            }
            try (CombatContext.Scope ignored = CombatContext.enter(CombatSource.trait(trait))) {
                trait.onTick();
            }
        }
    }

    /**
     * Called when this entity takes damage
     */
    default double onDamage(LivingEntity damager, double damage, PDamageType type) {
        for (SpellbookSpell spell : new ArrayList<>(getActiveSpells())) {
            try (CombatContext.Scope ignored = CombatContext.enter(CombatSource.spell(spell))) {
                damage = spell.onDamage(damager, damage, type);
            }
        }
        for (SpellEffect effect : new ArrayList<>(getEffects())) {
            try (CombatContext.Scope ignored = CombatContext.enter(CombatSource.effect(effect))) {
                damage = effect.onDamage(damager, damage, type);
            }
        }
        for (SpellTrait trait : new ArrayList<>(getActiveTraits())) {
            try (CombatContext.Scope ignored = CombatContext.enter(CombatSource.trait(trait))) {
                damage = trait.onDamage(damager, damage, type);
            }
        }
        return Math.max(damage, 0);
    }


    /**
     * What the effects on this entity multiply all damage it deals with. The server applies it once to every hit,
     * whether it comes from a weapon, a skill, an effect or a trait.
     */
    default double damageDealtFactor() {
        double factor = 1;
        for (SpellEffect effect : getEffects()) {
            factor *= effect.damageDealtFactor();
        }
        return Double.isFinite(factor) ? Math.max(factor, 0) : 1;
    }

    /**
     * For damage that is a share of a hit that already landed. The effects are part of that hit and would count again
     * when the share is dealt.
     */
    default double withoutDealtFactor(double damage) {
        double factor = damageDealtFactor();
        return factor > 0 ? damage / factor : damage;
    }

    /**
     * Called when this entity hits with its weapon, before the hit lands. Skills do not come through here.
     */
    default double onAttack(LivingEntity target, double damage, PDamageType type) {
        for (SpellbookSpell spell : new ArrayList<>(getActiveSpells())) {
            try (CombatContext.Scope ignored = CombatContext.enter(CombatSource.spell(spell))) {
                damage = spell.onAttack(target, damage, type);
            }
        }
        for (SpellEffect effect : new ArrayList<>(getEffects())) {
            try (CombatContext.Scope ignored = CombatContext.enter(CombatSource.effect(effect))) {
                damage = effect.onAttack(target, damage, type);
            }
        }
        for (SpellTrait trait : new ArrayList<>(getActiveTraits())) {
            try (CombatContext.Scope ignored = CombatContext.enter(CombatSource.trait(trait))) {
                damage = trait.onAttack(target, damage, type);
            }
        }
        return Math.max(damage, 0);
    }

    default void addPassiveSpell(SpellbookSpell spell) {
        getPassiveSpells().add(spell);
        spell.ready();
        addActiveSpell(spell);
    }

    default void removePassiveSpell(SpellbookSpell spell) {
        removeActiveSpell(spell);
        getPassiveSpells().remove(spell);
    }

    default void addSpell(SpellData spell) {
        getUnlockedSpells().add(spell);
    }

    default void removeSpell(SpellData spell) {
        getUnlockedSpells().remove(spell);
    }

    default void addActiveSpell(SpellbookSpell spell) {
        getActiveSpells().add(spell);
    }

    default void removeActiveSpell(SpellbookSpell spell) {
        getActiveSpells().remove(spell);
    }

    default void addEffect(LivingEntity caster, EffectData data, int fullDuration, int stacks) {
        // Every harmful effect comes through here, whatever skill, trait or area it is from.
        if (!data.isPositive() && !Hostility.allows(caster, (LivingEntity) this)) {
            return;
        }
        int duration = data.isControl() && caster != this ? shortenControl(fullDuration) : fullDuration;
        if (hasEffect(data)) {
            SpellEffect oldEffect = getEffects().stream().filter(e -> e.data.equals(data)).findFirst().get();
            if (oldEffect.canAdd(duration, stacks)) {
                SpellEffectAddEvent event = new SpellEffectAddEvent(this, oldEffect, data, true, caster);
                event.callEvent();
                if (event.isCancelled()) {
                    return;
                }
                if (!onEffectAdd(oldEffect, false)) {
                    return;
                }
                oldEffect.add(duration, stacks);
            }
        } else {
            SpellEffect effect = data.getActiveEffect(caster, (LivingEntity) this, duration, stacks);
            SpellEffectAddEvent event = new SpellEffectAddEvent(this, effect, data, false, caster);
            event.callEvent();
            if (event.isCancelled()) {
                return;
            }
            if (!onEffectAdd(effect, true)) {
                return;
            }
            getEffects().add(effect);
            try (CombatContext.Scope ignored = CombatContext.enter(CombatSource.effect(effect))) {
                effect.onApply();
            }}
    }

    /** @return the ticks that are left of a stun, slow or similar effect after tenacity */
    default int shortenControl(int ticks) {
        AttributeInstance tenacity = ((LivingEntity) this).getAttribute(Attribute.STAT_TENACITY);
        return tenacity == null || ticks <= 0 ? ticks
                : Math.max(1, (int) Math.round(ticks * CombatMath.controlFactor(tenacity.getValue())));
    }

    default void removeEffect(EffectData effect) {
        for (SpellEffect itr : new ArrayList<>(getEffects())) {
            if (itr.data == effect) {
                SpellEffectRemoveEvent event = new SpellEffectRemoveEvent(this, itr, effect, SpellEffectRemoveEvent.Reason.REMOVED);
                event.callEvent();
                if (event.isCancelled()) {
                    continue;
                }
                if (!onEffectRemove(itr)) {
                    continue;
                }
                getEffects().remove(itr);
                try (CombatContext.Scope ignored = CombatContext.enter(CombatSource.effect(itr))) {
                    itr.onRemove();
                }
            }
        }
    }

    default boolean hasEffect(EffectData effect) {
        return getEffects().stream().anyMatch(e -> e.data.equals(effect));
    }

    default void addTrait(TraitData traitData) {
        SpellTrait trait = traitData.getActiveTrait((LivingEntity) this);
        getActiveTraits().add(trait);
        try (CombatContext.Scope ignored = CombatContext.enter(CombatSource.trait(trait))) {
            trait.onAdd();
        }
        onTraitAdd(traitData);
    }

    default void removeTrait(TraitData traitData) {
        for (SpellTrait itr : new ArrayList<>(getActiveTraits())) {
            if (itr.data == traitData) {
                try (CombatContext.Scope ignored = CombatContext.enter(CombatSource.trait(itr))) {
                    itr.onRemove();
                }
                onTraitRemove(traitData);
                getActiveTraits().remove(itr);
            }
        }
    }

    default boolean hasTrait(TraitData data) {
        return getActiveTraits().stream().anyMatch(t -> t.data.equals(data));
    }

    default int calculateCooldown(SpellData spellData) {
        long passed = System.currentTimeMillis() - getCooldown(spellData);
        return (int) Math.max((getCooldownMillis(spellData) - passed + 999) / 1000, 1); // 1 because amount = 0 removes the item.
    }

    /** @return how long the skill needs to be ready again, including the cooldown reduction of this caster */
    default long getCooldownMillis(SpellData spellData) {
        AttributeInstance reduction = ((LivingEntity) this).getAttribute(Attribute.STAT_CDR);
        double factor = reduction == null ? 1 : CombatMath.cooldownFactor(reduction.getValue());
        return Math.round(spellData.getCooldown() * 1000L * factor);
    }

    default boolean canCast(SpellData spellData) {
        long time = getUsedSpells().getOrDefault(spellData, 0L);
        return System.currentTimeMillis() - time > getCooldownMillis(spellData);
    }

    default long getCooldown(SpellData spellData) {
        return getUsedSpells().getOrDefault(spellData, 0L);
    }

    default void setCooldown(SpellData skill) {
        getUsedSpells().put(skill, System.currentTimeMillis());
    }

    int getEnergy();
    int setEnergy(int energy);
    int getMaxEnergy();
    int setMaxEnergy(int maxEnergy);
    int addEnergy(int energy);
    int removeEnergy(int energy);
    
    private boolean onEffectAdd(SpellEffect effect, boolean isNew) {
        for (SpellbookSpell eventSpell : new ArrayList<>(getActiveSpells())) {
            try (CombatContext.Scope ignored = CombatContext.enter(CombatSource.spell(eventSpell))) {
                if (!eventSpell.onAddEffect(effect, isNew)) {
                    return false;
                }
            }
        }
        for (SpellEffect eventEffect : new ArrayList<>(getEffects())) {
            try (CombatContext.Scope ignored = CombatContext.enter(CombatSource.effect(eventEffect))) {
                if (!eventEffect.onAddEffect(effect, isNew)) {
                    return false;
                }
            }
        }
        for (SpellTrait eventTrait : new ArrayList<>(getActiveTraits())) {
            try (CombatContext.Scope ignored = CombatContext.enter(CombatSource.trait(eventTrait))) {
                if (!eventTrait.onAddEffect(effect, isNew)) {
                    if (!eventTrait.active) {
                        continue;
                    }
                    return false;
                }
            }
        }
        return true;
    }

    private boolean onEffectRemove(SpellEffect effect) {
        for (SpellbookSpell eventSpell : new ArrayList<>(getActiveSpells())) {
            try (CombatContext.Scope ignored = CombatContext.enter(CombatSource.spell(eventSpell))) {
                if (!eventSpell.onRemoveEffect(effect)) {
                    return false;
                }
            }
        }
        for (SpellEffect eventEffect : new ArrayList<>(getEffects())) {
            try (CombatContext.Scope ignored = CombatContext.enter(CombatSource.effect(eventEffect))) {
                if (!eventEffect.onRemoveEffect(effect)) {
                    return false;
                }
            }
        }
        for (SpellTrait eventTrait : new ArrayList<>(getActiveTraits())) {
            try (CombatContext.Scope ignored = CombatContext.enter(CombatSource.trait(eventTrait))) {
                if (!eventTrait.onRemoveEffect(effect)) {
                    if (!eventTrait.active) {
                        continue;
                    }
                    return false;
                }
            }
        }
        return true;
    }

    default void onSpellCast(SpellbookSpell spell) {
        for (SpellTrait trait : new ArrayList<>(getActiveTraits())) {
            if (!trait.active) {
                continue;
            }
            if (trait.data.affectedBySpell(spell.data)) {
                try (CombatContext.Scope ignored = CombatContext.enter(CombatSource.trait(trait))) {
                    SpellbookSpell afterTrait = trait.onSpellCast(spell);
                    if (afterTrait == null) {
                        spell.cancel();
                        continue;
                    }
                    SpellData afterTraitData = afterTrait.data;
                    if (afterTraitData != spell.data) {
                        spell.cancel();
                        cast(afterTraitData);
                    }
                }
            }
        }
    }

    default void triggerTraits(TraitTrigger trigger) {
        for (SpellTrait trait : new ArrayList<>(getActiveTraits())) {
            if (!trait.active) {
                continue;
            }
            if (trigger.getSpell() != null && trait.data.affectedBySpell(trigger.getSpell().data)) {
                try (CombatContext.Scope ignored = CombatContext.enter(CombatSource.trait(trait))) {
                    trait.onTrigger(trigger);
                }
            }
            if (trigger.getTrait() != null && trait.data.affectedByTrait(trigger.getTrait().data)) {
                try (CombatContext.Scope ignored = CombatContext.enter(CombatSource.trait(trait))) {
                    trait.onTrigger(trigger);
                }
            }
        }
    }

    default void onTraitAdd(TraitData traitData) {
        for (SpellTrait trait : new ArrayList<>(getActiveTraits())) {
           trait.onOtherTraitAdd(traitData);
        }
    }

    default void onTraitRemove(TraitData traitData) {
        for (SpellTrait trait : new ArrayList<>(getActiveTraits())) {
            trait.onOtherTraitRemove(traitData);
        }
    }

    /**
     * This will only interrupt channeling spells for now.
     */
    default void interrupt() {
        for (SpellbookSpell spell : new ArrayList<>(getActiveSpells())) {
            if (spell.isChanneling) {
                spell.interrupt();
                setChanneling(false);
            }
        }
    }

    default void interruptFromMovement() {
        for (SpellbookSpell spell : new ArrayList<>(getActiveSpells())) {
            if (spell.isChanneling && spell.isMovementInterrupted) {
                spell.interrupt();
                setChanneling(false);
            }
        }
    }

}
