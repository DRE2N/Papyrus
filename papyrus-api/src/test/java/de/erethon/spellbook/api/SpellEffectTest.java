package de.erethon.spellbook.api;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SpellEffectTest {

    @Test
    void aProlongedEffectStopsAtItsCap() {
        assertEquals(50, SpellEffect.prolong(30, 20, 100));
        assertEquals(100, SpellEffect.prolong(90, 20, 100));
        assertEquals(100, SpellEffect.prolong(100, 20, 100));
    }

    @Test
    void anEffectThatIsAlreadyLongerIsNotShortened() {
        assertEquals(150, SpellEffect.prolong(150, 20, 100));
    }
}
