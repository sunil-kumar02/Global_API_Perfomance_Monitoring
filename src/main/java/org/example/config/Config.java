package org.example.config;

/** Settings read from JVM system properties (-Dname=value), with defaults. */
public final class Config {

    private Config() {
    }

    public static final String DB_PATH = System.getProperty("db.path", "data/api_metrics.db");
    public static final String USERS_FILE = System.getProperty("users.file", "users.csv");
    /** Use only the first N users from the file (default: all). */
    public static final int USERS_LIMIT = Integer.getInteger("users.limit", Integer.MAX_VALUE);
    /** Parallel requests during a run. */
    public static final int THREADS = Integer.getInteger("threads", 5);
    /** An API is flagged SLOW when its P95 is above this. */
    public static final long SLOW_MS = Long.getLong("slow.ms", 1000);
    /** How many earlier runs form the baseline. */
    public static final int BASELINE_RUNS = Integer.getInteger("baseline.runs", 5);
    /** An API gets status ALERT when a percentile (P90, P95 or P99) is above the baseline by more than this percent... */
    public static final double ALERT_PCT = Double.parseDouble(System.getProperty("alert.pct", "20"));
    /** ...and by more than this many milliseconds (ignores noise on very fast APIs). */
    public static final long ALERT_MIN_MS = Long.getLong("alert.minms", 50);
}
