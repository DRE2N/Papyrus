package de.erethon.papyrus.combat;

/**
 * Shared arithmetic for Papyrus combat. Attribute values are in points, while
 * critical damage is a bonus percentage on top of the normal critical hit.
 */
public final class CombatMath {

    private CombatMath() {
    }

    /** Resistance at which a hit deals half of its damage. */
    public static final double RESISTANCE_SCALE = 1000;

    /**
     * Resistance divides damage, so weak and strong hits lose the same share.
     * Penetration subtracts from resistance, but never turns it into a bonus.
     */
    public static double applyResistance(double damage, double resistance, double penetration) {
        if (!Double.isFinite(damage) || damage <= 0) {
            return 0;
        }
        double effectiveResistance = resistance - penetration;
        if (!Double.isFinite(effectiveResistance) || effectiveResistance <= 0) {
            return damage;
        }
        return damage * RESISTANCE_SCALE / (RESISTANCE_SCALE + effectiveResistance);
    }

    /** Normal critical hits deal 150% plus the critical damage attribute. */
    public static double criticalMultiplier(double criticalDamageBonus) {
        double bonus = Double.isFinite(criticalDamageBonus) ? criticalDamageBonus : 0;
        return 1.5 + Math.clamp(bonus, 0, 250) / 100.0;
    }

    /** Most of a cooldown that can be taken away, in percent. */
    public static final double MAX_COOLDOWN_REDUCTION = 50;
    /** Most of a stun, slow or similar effect that can be taken away, in percent. */
    public static final double MAX_TENACITY = 60;

    /** @return the share of a cooldown that is left with this much cooldown reduction in percent */
    public static double cooldownFactor(double reduction) {
        return Double.isFinite(reduction) ? 1 - Math.clamp(reduction, 0, MAX_COOLDOWN_REDUCTION) / 100 : 1;
    }

    /** @return the share of a control effect that is left with this much tenacity in percent */
    public static double controlFactor(double tenacity) {
        return Double.isFinite(tenacity) ? 1 - Math.clamp(tenacity, 0, MAX_TENACITY) / 100 : 1;
    }

    public static double chancePercent(double chance) {
        return Double.isFinite(chance) ? Math.clamp(chance, 0, 100) : 0;
    }
}
