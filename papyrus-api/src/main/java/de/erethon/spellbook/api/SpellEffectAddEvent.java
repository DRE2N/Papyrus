package de.erethon.spellbook.api;

import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

public class SpellEffectAddEvent extends Event implements Cancellable {

    private final SpellCaster target;
    private final SpellEffect effect;
    private final EffectData data;
    private final boolean isExtension;
    private final LivingEntity caster;
    private boolean cancelled = false;

    public SpellEffectAddEvent(SpellCaster target, SpellEffect activeSpell, EffectData data, boolean isExtension) {
        this(target, activeSpell, data, isExtension, activeSpell.getCaster());
    }

    public SpellEffectAddEvent(SpellCaster target, SpellEffect activeSpell, EffectData data, boolean isExtension, LivingEntity caster) {
        this.target = target;
        this.effect = activeSpell;
        this.data = data;
        this.isExtension = isExtension;
        this.caster = caster;
    }

    public SpellCaster getTarget() {
        return target;
    }

    /** Who adds it now. An effect that is extended may have been started by somebody else. */
    public LivingEntity getCaster() {
        return caster;
    }

    public SpellEffect getEffect() {
        return effect;
    }

    public EffectData getData() {
        return data;
    }

    public boolean wasExtended() {
        return isExtension;
    }

    private static final HandlerList handlers = new HandlerList();

    @Override
    public @NotNull HandlerList getHandlers() {
        return handlers;
    }

    public static @NotNull HandlerList getHandlerList() {
        return handlers;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        cancelled = cancel;
    }
}
