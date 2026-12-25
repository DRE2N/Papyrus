package de.erethon.papyrus.telemetry;

import de.erethon.papyrus.combat.CombatContext;
import de.erethon.papyrus.combat.CombatSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TelemetryTest {

    private static final class Published implements TelemetrySink {
        private final List<String> files = new ArrayList<>();

        @Override
        public void onContentPublished(String author, Collection<String> published) {
            files.addAll(published);
        }
    }

    private TelemetrySink installed;

    private <T extends TelemetrySink> T install(T sink) {
        Telemetry.install(sink);
        installed = sink;
        return sink;
    }

    @AfterEach
    void uninstall() {
        if (installed != null) Telemetry.uninstall(installed);
    }

    @Test
    void doesNothingWithoutASink() {
        assertFalse(Telemetry.isActive());
        assertDoesNotThrow(() -> Telemetry.contentPublished("someone", List.of("a.yml")));
    }

    @Test
    void anOldSinkDoesNotRemoveANewerOne() {
        Published old = install(new Published());
        Published current = install(new Published());
        Telemetry.uninstall(old);
        Telemetry.contentPublished("someone", List.of("a.yml"));
        assertTrue(Telemetry.isActive());
        assertEquals(List.of("a.yml"), current.files);
        assertTrue(old.files.isEmpty());
    }

    @Test
    void aFailingSinkDoesNotReachTheCaller() {
        install(new TelemetrySink() {
            @Override
            public void onContentPublished(String author, Collection<String> files) {
                throw new IllegalStateException("broken");
            }
        });
        assertDoesNotThrow(() -> Telemetry.contentPublished("someone", List.of()));
    }

    @Test
    void aCastProblemIsReportedOnce() {
        Telemetry.castProblem(CastOutcome.NO_ENERGY);
        assertEquals(CastOutcome.NO_ENERGY, Telemetry.takeCastProblem());
        assertNull(Telemetry.takeCastProblem());
    }

    @Test
    void anEffectBelongsToTheCastThatAppliedIt() {
        UUID cast = UUID.randomUUID();
        CombatSource spell = new CombatSource(CombatSource.Type.SPELL, "Cleave", "Cleave", null, cast, UUID.randomUUID());
        CombatSource effect = new CombatSource(CombatSource.Type.EFFECT, "Bleeding", "Bleeding", spell);
        assertEquals(cast, effect.causingCast());
        assertNull(CombatSource.basicAttack().causingCast());
        try (CombatContext.Scope ignored = CombatContext.enter(effect)) {
            assertEquals(cast, CombatContext.current().causingCast());
        }
    }
}
