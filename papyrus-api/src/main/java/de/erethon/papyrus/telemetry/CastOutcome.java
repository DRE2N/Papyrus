package de.erethon.papyrus.telemetry;

/** What became of a skill that somebody tried to use. */
public enum CastOutcome {
    CAST,
    /** Pressed again while it was running, which does something else for some skills. */
    RECAST,
    COOLDOWN,
    NO_ENERGY,
    NO_TARGET,
    /** Another condition of the skill was not met. */
    REQUIREMENT,
    /** A plugin cancelled it. */
    CANCELLED,
    /** An effect or a running skill did not allow it, such as a silence. */
    PREVENTED
}
