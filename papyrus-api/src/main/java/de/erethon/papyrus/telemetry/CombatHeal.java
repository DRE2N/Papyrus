package de.erethon.papyrus.telemetry;

import de.erethon.papyrus.combat.CombatSource;
import org.bukkit.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Health that was given back, including healing that was wasted on full health.
 *
 * @param source the skill, effect or trait behind it, null for natural healing
 * @param reason the Bukkit regain reason
 */
public record CombatHeal(@NotNull LivingEntity target, @Nullable CombatSource source, @NotNull String reason,
                         double amount, double applied) {
}
