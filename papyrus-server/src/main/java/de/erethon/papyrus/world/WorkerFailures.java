package de.erethon.papyrus.world;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * Failures of background workers whose results the tick thread may drop silently.
 * Each kind of exception is logged once per task with its stack trace and counted afterwards.
 */
public final class WorkerFailures {
    private static final Map<String, LongAdder> COUNTS = new ConcurrentHashMap<>();

    private WorkerFailures() {
    }

    public static void report(final String task, final Throwable failure) {
        String key = task + ": " + failure.getClass().getName();
        LongAdder count = COUNTS.get(key);
        if (count == null) {
            LongAdder created = new LongAdder();
            count = COUNTS.putIfAbsent(key, created);
            if (count == null) {
                count = created;
                com.mojang.logging.LogUtils.getLogger().error(
                    "{} failed. Further failures of this kind are only counted, see WorkerFailures.summary()", task, failure);
            }
        }
        count.increment();
    }

    public static long count(final String task) {
        long total = 0;
        for (Map.Entry<String, LongAdder> entry : COUNTS.entrySet()) {
            if (entry.getKey().startsWith(task + ": ")) {
                total += entry.getValue().sum();
            }
        }
        return total;
    }

    /** One entry per task and exception type, empty when nothing failed. */
    public static String summary() {
        StringBuilder out = new StringBuilder();
        COUNTS.forEach((key, count) -> out.append(out.isEmpty() ? "" : ", ").append(key).append(" x").append(count.sum()));
        return out.toString();
    }
}
