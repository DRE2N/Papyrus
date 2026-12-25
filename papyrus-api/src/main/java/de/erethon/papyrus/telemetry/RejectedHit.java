package de.erethon.papyrus.telemetry;

import de.erethon.papyrus.combat.CombatSource;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;

/** A hit by an attacker that did nothing. */
public record RejectedHit(@NotNull LivingEntity target, @NotNull Entity attacker, @NotNull CombatSource source,
                          @NotNull Reason reason, double requested) {

    public enum Reason {
        INVULNERABLE,
        /** The target was hit by a basic attack a moment ago. */
        HURT_IMMUNITY,
        /** A plugin cancelled it, for example because the target dodged. */
        CANCELLED,
        /** Nothing was left of the damage. */
        ABSORBED
    }
}
