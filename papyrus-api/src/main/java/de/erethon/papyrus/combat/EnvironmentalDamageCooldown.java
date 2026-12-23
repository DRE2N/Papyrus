package de.erethon.papyrus.combat;

/**
 * Hit cooldown for damage without an attacker, such as fire, lava or cacti. Those sources
 * hit every tick, so only one hit per interval may count. It is separate from the cooldown
 * for basic attacks: standing in fire must not protect against being attacked.
 */
public final class EnvironmentalDamageCooldown {

    /** Vanilla ignores repeated damage for the first half of its 20 tick hurt duration. */
    public static final int INTERVAL_TICKS = 10;

    private long blockedUntil = Long.MIN_VALUE;
    private float strongestHit;

    /**
     * Returns the damage to deal at the given game time, or 0 if the hit is ignored. A
     * stronger hit during the cooldown only deals the difference to the previous one.
     */
    public float accept(long gameTime, float damage) {
        if (gameTime < blockedUntil && blockedUntil - gameTime <= INTERVAL_TICKS) {
            if (!(damage > strongestHit)) {
                return 0;
            }
            float difference = damage - strongestHit;
            strongestHit = damage;
            return difference;
        }
        blockedUntil = gameTime + INTERVAL_TICKS;
        strongestHit = damage;
        return Math.max(0, damage);
    }
}
