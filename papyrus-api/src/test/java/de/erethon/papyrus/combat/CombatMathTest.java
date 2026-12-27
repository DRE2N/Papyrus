package de.erethon.papyrus.combat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CombatMathTest {

    @Test
    void resistanceTakesTheSameShareOfWeakAndStrongHits() {
        assertEquals(10, CombatMath.applyResistance(10, 0, 0), 0.0001);
        assertEquals(5, CombatMath.applyResistance(10, 1000, 0), 0.0001);
        assertEquals(500, CombatMath.applyResistance(1000, 1000, 0), 0.0001);
        assertEquals(800, CombatMath.applyResistance(1000, 250, 0), 0.0001);
        assertEquals(0, CombatMath.applyResistance(0, 25, 0), 0.0001);
    }

    @Test
    void penetrationOnlyRemovesResistance() {
        assertEquals(800, CombatMath.applyResistance(1000, 500, 250), 0.0001);
        assertEquals(1000, CombatMath.applyResistance(1000, 250, 250), 0.0001);
        assertEquals(1000, CombatMath.applyResistance(1000, 250, 900), 0.0001);
    }

    @Test
    void lowLevelCritDamageIsABonusNotAMultiplierBelowOne() {
        assertEquals(1.5, CombatMath.criticalMultiplier(0), 0.0001);
        assertEquals(1.6055, CombatMath.criticalMultiplier(10.55), 0.0001);
        assertEquals(4.0, CombatMath.criticalMultiplier(1000), 0.0001);
    }

    @Test
    void invalidAndOutOfRangeInputsAreContained() {
        assertEquals(10, CombatMath.applyResistance(10, Double.NaN, 0), 0.0001);
        assertEquals(0, CombatMath.applyResistance(Double.NaN, 0, 0), 0.0001);
        assertEquals(0, CombatMath.chancePercent(-5), 0.0001);
        assertEquals(100, CombatMath.chancePercent(500), 0.0001);
    }

    @Test
    void cooldownsAndControlGetShorter() {
        assertEquals(1, CombatMath.cooldownFactor(0), 0.0001);
        assertEquals(0.8, CombatMath.cooldownFactor(20), 0.0001);
        assertEquals(0.5, CombatMath.cooldownFactor(300), 0.0001);
        assertEquals(0.7, CombatMath.controlFactor(30), 0.0001);
        assertEquals(0.4, CombatMath.controlFactor(300), 0.0001);
        assertEquals(1, CombatMath.controlFactor(-5), 0.0001);
    }
}
