package de.erethon.spellbook.api;

/**
 * Marks control effects that leave their target unable to act or to move as it wants, such as stuns and fears.
 * Players get a moment without them after one ended, so that nobody can be held for good.
 */
public interface HardControlEffect extends ControlEffect {
}
