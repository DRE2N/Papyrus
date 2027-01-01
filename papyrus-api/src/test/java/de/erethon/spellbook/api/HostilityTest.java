package de.erethon.spellbook.api;

import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class HostilityTest {

    @Test
    void everythingIsAllowedUntilARuleForbidsIt() {
        LivingEntity actor = mock(LivingEntity.class);
        LivingEntity target = mock(LivingEntity.class);
        LivingEntity other = mock(LivingEntity.class);
        assertTrue(Hostility.allows(actor, target));

        Hostility.Rule rule = (from, to) -> to != target;
        Hostility.addRule(rule);
        try {
            assertFalse(Hostility.allows(actor, target));
            assertTrue(Hostility.allows(actor, other));
            assertTrue(Hostility.allows(target, target));
        } finally {
            Hostility.removeRule(rule);
        }
        assertTrue(Hostility.allows(actor, target));
    }
}
