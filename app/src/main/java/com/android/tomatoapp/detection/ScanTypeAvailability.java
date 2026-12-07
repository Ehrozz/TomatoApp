package com.android.tomatoapp.detection;

import android.text.TextUtils;

import androidx.annotation.Nullable;

/**
 * Which detection-type cards to show when scanning from a linked work program.
 * Standalone / bottom-nav scan should use {@link #all()} (no milestone gating).
 *
 * <ul>
 *   <li>Pest — always available</li>
 *   <li>Leaves — after sowing milestone is confirmed ({@code sowingDate} set)</li>
 *   <li>Fruit — from Phase 3 (Flowering) onward</li>
 * </ul>
 */
public final class ScanTypeAvailability {

    /** Scheduler / TaskKnowledgeBase: Phase 3 = Flowering. */
    public static final int FRUIT_UNLOCK_PHASE = 3;

    public final boolean fruit;
    public final boolean leaves;
    public final boolean pest;

    private ScanTypeAvailability(boolean fruit, boolean leaves, boolean pest) {
        this.fruit = fruit;
        this.leaves = leaves;
        this.pest = pest;
    }

    /** Unrestricted — bottom-nav Scan, IPM, or no work-program context. */
    public static ScanTypeAvailability all() {
        return new ScanTypeAvailability(true, true, true);
    }

    /**
     * Milestone-gated options for an in-progress work program.
     *
     * @param sowingDate confirmed sowing date (yyyy-MM-dd), or null/empty if not sown yet
     * @param phase      current program phase (1–5)
     */
    public static ScanTypeAvailability forWorkProgram(@Nullable String sowingDate, int phase) {
        boolean sowingConfirmed = !TextUtils.isEmpty(sowingDate);
        boolean leaves = sowingConfirmed;
        boolean fruit = sowingConfirmed && phase >= FRUIT_UNLOCK_PHASE;
        return new ScanTypeAvailability(fruit, leaves, true);
    }
}
