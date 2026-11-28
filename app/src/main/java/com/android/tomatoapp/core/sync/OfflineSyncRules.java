package com.android.tomatoapp.core.sync;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure decisions for the offline sync queue and for dropping a Room row the server no longer has.
 */
public final class OfflineSyncRules {

    /** A missing remote row can be deleted locally only after it has been gone this long. */
    public static final long MISSING_ROW_MIN_AGE_MS = 24L * 60L * 60L * 1000L;

    private OfflineSyncRules() {}

    public static boolean mayDeleteMissingLocalRow(boolean online, long ageMillis, boolean hasPending) {
        return online && !hasPending && ageMillis > MISSING_ROW_MIN_AGE_MS;
    }

    public static final class ActionOutcome {
        public final String id;
        public final boolean success;

        public ActionOutcome(String id, boolean success) {
            this.id = id;
            this.success = success;
        }
    }

    /**
     * Ids that finished, in the same order they were attempted.
     * The first failure and everything after it stay queued.
     */
    public static List<String> completedBeforeFailure(List<ActionOutcome> ordered) {
        List<String> completed = new ArrayList<>();
        if (ordered == null) return completed;
        for (ActionOutcome action : ordered) {
            if (action == null || !action.success) break;
            completed.add(action.id);
        }
        return completed;
    }
}
