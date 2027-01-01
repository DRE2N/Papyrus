package de.erethon.spellbook.api;

import org.bukkit.entity.LivingEntity;

import java.util.Arrays;

/**
 * Answers whether one creature may do something hostile to another: move it, hold it, stop its casts or put a harmful
 * effect on it. Everything is allowed until a plugin that protects players adds a rule. Damage is not asked here, it
 * is decided where it is dealt.
 */
public final class Hostility {

    /** A reason to forbid something. Area skills ask for many targets in every tick, so a rule has to be cheap. */
    @FunctionalInterface
    public interface Rule {
        boolean allows(LivingEntity actor, LivingEntity target);
    }

    /** Replaced as a whole when it changes, so that asking needs no lock and no copy. */
    private static volatile Rule[] rules = new Rule[0];

    private Hostility() {
    }

    public static synchronized void addRule(Rule rule) {
        Rule[] added = Arrays.copyOf(rules, rules.length + 1);
        added[rules.length] = rule;
        rules = added;
    }

    public static synchronized void removeRule(Rule rule) {
        rules = Arrays.stream(rules).filter(other -> other != rule).toArray(Rule[]::new);
    }

    /** @return false if a rule forbids it. Whatever somebody does to themselves, or nobody does, is not hostile. */
    public static boolean allows(LivingEntity actor, LivingEntity target) {
        if (actor == null || actor == target) return true;
        for (Rule rule : rules) {
            if (!rule.allows(actor, target)) return false;
        }
        return true;
    }
}
