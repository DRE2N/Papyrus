package de.erethon.papyrus.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EnvironmentalDamageCooldownTest {

    @Test
    void contactEveryTickDealsDamageTwicePerSecond() {
        EnvironmentalDamageCooldown cooldown = new EnvironmentalDamageCooldown();
        float total = 0;
        for (int tick = 0; tick < 20; tick++) {
            total += cooldown.accept(1000 + tick, 1);
        }
        assertEquals(2, total);
    }

    @Test
    void strongerHitOnlyAddsTheDifference() {
        EnvironmentalDamageCooldown cooldown = new EnvironmentalDamageCooldown();
        assertEquals(1, cooldown.accept(0, 1));
        assertEquals(3, cooldown.accept(1, 4));
        assertEquals(0, cooldown.accept(2, 4));
        assertEquals(0, cooldown.accept(9, 1));
        assertEquals(1, cooldown.accept(10, 1));
    }

    @Test
    void gameTimeSetBackDoesNotKeepTheEntityImmune() {
        EnvironmentalDamageCooldown cooldown = new EnvironmentalDamageCooldown();
        cooldown.accept(100_000, 1);
        assertEquals(1, cooldown.accept(5, 1));
    }
}
