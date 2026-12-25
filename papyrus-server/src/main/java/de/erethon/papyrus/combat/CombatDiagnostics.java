package de.erethon.papyrus.combat;

import de.erethon.papyrus.PDamageType;
import de.erethon.papyrus.telemetry.CombatHeal;
import de.erethon.papyrus.telemetry.CombatHit;
import de.erethon.papyrus.telemetry.RejectedHit;
import de.erethon.papyrus.telemetry.Telemetry;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Reports what the damage pipeline did, to {@link Telemetry} and as an optional trace in the log. */
public final class CombatDiagnostics {

    private static final Logger LOGGER = LoggerFactory.getLogger(CombatDiagnostics.class);
    private static final boolean TRACE = Boolean.getBoolean("papyrus.traceCombat");

    private CombatDiagnostics() {
    }

    /** @param source null if it has not been looked up yet */
    public static void rejected(LivingEntity target, RejectedHit.Reason reason, DamageSource damageSource, @Nullable CombatSource source, double requested) {
        // Fire and the like are rejected nearly every tick, which is of no interest.
        boolean record = Telemetry.isActive() && damageSource.getEntity() != null;
        if (!TRACE && !record) {
            return;
        }
        CombatSource known = source == null ? CombatContext.capture() : source;
        if (known == null) {
            known = CombatSource.basicAttack();
        }
        if (record) {
            Telemetry.rejected(new RejectedHit(target.getBukkitEntity(), damageSource.getEntity().getBukkitEntity(), known, reason, requested));
        }
        if (TRACE) {
            LOGGER.info("combat rejected target={} reason={} source={} ability={} requested={}",
                    target.getId(), reason, damageSource, known.attributionId(), requested);
        }
    }

    /** @param breakdown null for damage without an attacker */
    public static void hit(LivingEntity target, DamageSource damageSource, CombatSource source, PDamageType type,
                           @Nullable CombatDamageBreakdown breakdown, double dealt, float healthBefore) {
        double healthAfter = Math.max(0, target.getHealth());
        double applied = Math.max(0, healthBefore - healthAfter);
        if (Telemetry.isActive()) {
            Telemetry.hit(new CombatHit(target.getBukkitEntity(),
                    damageSource.getEntity() == null ? null : damageSource.getEntity().getBukkitEntity(), source,
                    damageSource.typeHolder().getRegisteredName(), type, breakdown, dealt, applied, healthAfter));
        }
        if (TRACE && breakdown != null) {
            LOGGER.info("combat hit target={} attacker={} source={} ability={} element={} requested={} afterCrit={} "
                            + "resistance={} penetration={} afterResistance={} afterModifiers={} final={} applied={} critical={}",
                    target.getId(), damageSource.getEntity().getId(), damageSource, source.attributionId(), type,
                    breakdown.requestedDamage(), breakdown.damageAfterCritical(), breakdown.resistance(),
                    breakdown.penetration(), breakdown.damageAfterResistance(), breakdown.damageAfterModifiers(),
                    breakdown.finalDamage(), applied, breakdown.critical());
        }
    }

    public static void healed(LivingEntity target, EntityRegainHealthEvent.RegainReason reason, double amount, float healthBefore) {
        if (!Telemetry.isActive()) {
            return;
        }
        // Only skills and plugins heal with this reason. Finding out which one is too slow for natural healing.
        CombatSource source = reason == EntityRegainHealthEvent.RegainReason.CUSTOM ? CombatContext.capture() : CombatContext.current();
        Telemetry.heal(new CombatHeal(target.getBukkitEntity(), source, reason.name(), amount, Math.max(0, target.getHealth() - healthBefore)));
    }
}
