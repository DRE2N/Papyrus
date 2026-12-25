package de.erethon.papyrus.telemetry;

import de.erethon.spellbook.api.SpellData;
import org.bukkit.entity.LivingEntity;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.UUID;

/** Receives everything that plugins and the server record. All methods must return quickly and are called on the main thread. */
public interface TelemetrySink {

    default void onHit(@NotNull CombatHit hit) {
    }

    default void onRejectedHit(@NotNull RejectedHit hit) {
    }

    default void onHeal(@NotNull CombatHeal heal) {
    }

    /**
     * Called after the skill ran, so its first hits come earlier.
     *
     * @param castId the id that hits of this cast carry, null if the skill never started
     */
    default void onCast(@NotNull LivingEntity caster, @NotNull SpellData spell, @Nullable UUID castId, @NotNull CastOutcome outcome) {
    }

    /** Content that can change the balance went live. This can come from any thread. */
    default void onContentPublished(@NotNull String author, @NotNull Collection<String> files) {
    }
}
