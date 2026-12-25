package de.erethon.spellbook.api;

import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

public class SpellEffectRemoveEvent extends Event implements Cancellable {

    public enum Reason {
        EXPIRED,
        /** Cleansed, used up by a skill or taken away by a plugin. */
        REMOVED
    }

    private final SpellCaster target;
    private final SpellEffect effect;
    private final EffectData data;
    private final Reason reason;
    private boolean cancelled = false;

    public SpellEffectRemoveEvent(SpellCaster target, SpellEffect activeSpell, EffectData data, Reason removalReason) {
        this.target = target;
        this.effect = activeSpell;
        this.data = data;
        this.reason = removalReason;
    }

    public SpellCaster getTarget() {
        return target;
    }

    public SpellEffect getEffect() {
        return effect;
    }

    public EffectData getData() {
        return data;
    }

    public Reason getReason() {
        return reason;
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
