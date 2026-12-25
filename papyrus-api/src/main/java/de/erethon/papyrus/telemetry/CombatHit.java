package de.erethon.papyrus.telemetry;

import de.erethon.papyrus.PDamageType;
import de.erethon.papyrus.combat.CombatDamageBreakdown;
import de.erethon.papyrus.combat.CombatSource;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Damage that was dealt. Called after the health has changed and before the target dies.
 *
 * @param attacker  the owner for projectiles, null for the environment
 * @param cause     the key of the vanilla damage type
 * @param breakdown null for damage without an attacker, which nothing reduces
 * @param dealt     the damage after everything that reduces it
 * @param applied   the health the target lost, which is less than dealt for the last hit
 */
public record CombatHit(@NotNull LivingEntity target, @Nullable Entity attacker, @NotNull CombatSource source,
                        @NotNull String cause, @NotNull PDamageType type, @Nullable CombatDamageBreakdown breakdown,
                        double dealt, double applied, double healthAfter) {
}
