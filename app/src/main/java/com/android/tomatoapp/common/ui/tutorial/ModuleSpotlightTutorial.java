package com.android.tomatoapp.common.ui.tutorial;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.IdRes;
import androidx.annotation.Nullable;

import com.android.tomatoapp.R;
import com.android.tomatoapp.common.managers.TutorialManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.util.ArrayList;
import java.util.List;

/**
 * First-visit tip tour for a module screen (Work Programs, Tasks, Scan, Finance, Analytics).
 * Seen is persisted as soon as the tip is eligible, so it does not reappear on later opens.
 */
public final class ModuleSpotlightTutorial {

    public interface OnFinishedListener {
        void onFinished();
    }

    private enum TipAnchor {
        ABOVE, BELOW, BOTTOM
    }

    private final Activity activity;
    private final String userId;
    private final TutorialManager.Module module;
    private final List<Step> steps = new ArrayList<>();
    @Nullable private final OnFinishedListener finishedListener;
    @Nullable private final ViewGroup customHost;

    private ViewGroup overlayHost;
    private View overlayRoot;
    private SpotlightMaskView maskView;
    private MaterialCardView tipCard;
    private ImageView imageView;
    private TextView titleView;
    private TextView contentView;
    private TextView progressText;
    private ProgressBar progressBar;
    private MaterialButton btnPrevious;
    private MaterialButton btnSkip;
    private MaterialButton btnNext;

    private int currentStep;
    private boolean running;

    private static final Handler HANDLER = new Handler(Looper.getMainLooper());
    @Nullable private static Runnable pendingStart;
    @Nullable private static ModuleSpotlightTutorial active;

    private static final class Step {
        final String title;
        final String content;
        @IdRes final int targetViewId;
        @DrawableRes final int imageRes;
        final TipAnchor tipAnchor;
        final int imageHeightDp;

        Step(String title, String content, @IdRes int targetViewId,
             @DrawableRes int imageRes, TipAnchor tipAnchor, int imageHeightDp) {
            this.title = title;
            this.content = content;
            this.targetViewId = targetViewId;
            this.imageRes = imageRes;
            this.tipAnchor = tipAnchor;
            this.imageHeightDp = imageHeightDp;
        }
    }

    private ModuleSpotlightTutorial(Activity activity, String userId,
                                    TutorialManager.Module module,
                                    @Nullable ViewGroup customHost,
                                    @Nullable OnFinishedListener finishedListener) {
        this.activity = activity;
        this.userId = userId;
        this.module = module;
        this.customHost = customHost;
        this.finishedListener = finishedListener;
        buildSteps();
    }

    /** Starts the module tip if it has not been seen yet. */
    public static void maybeStart(Activity activity, TutorialManager.Module module) {
        maybeStart(activity, module, null);
    }

    public static void maybeStart(Activity activity, TutorialManager.Module module,
                                  @Nullable OnFinishedListener finishedListener) {
        maybeStart(activity, null, module, finishedListener);
    }

    /**
     * Starts the module tip on a custom host (e.g. DetectionTypeDialog root)
     * so the tour can appear above an already-visible dialog.
     */
    public static void maybeStart(Activity activity, @Nullable ViewGroup host,
                                  TutorialManager.Module module,
                                  @Nullable OnFinishedListener finishedListener) {
        if (activity == null || activity.isFinishing()) {
            if (finishedListener != null) finishedListener.onFinished();
            return;
        }
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            if (finishedListener != null) finishedListener.onFinished();
            return;
        }
        if (!TutorialManager.shouldShowModuleTip(activity, user.getUid(), module)) {
            if (finishedListener != null) finishedListener.onFinished();
            return;
        }
        // Consume first-visit immediately so leaving mid-delay / mid-tour does not re-show.
        TutorialManager.markModuleTipSeen(activity, user.getUid(), module);
        cancelPendingStart();
        final String uid = user.getUid();
        pendingStart = () -> {
            pendingStart = null;
            if (activity.isFinishing()) {
                if (finishedListener != null) finishedListener.onFinished();
                return;
            }
            ModuleSpotlightTutorial tutorial =
                    new ModuleSpotlightTutorial(activity, uid, module, host, finishedListener);
            active = tutorial;
            tutorial.start();
        };
        HANDLER.postDelayed(pendingStart, 350);
    }

    /** Cancels a pending start and removes any running overlay (seen flag already written). */
    public static void cancelPendingAndDismissOverlay() {
        cancelPendingStart();
        if (active != null) {
            active.finish(false);
        }
    }

    private static void cancelPendingStart() {
        if (pendingStart != null) {
            HANDLER.removeCallbacks(pendingStart);
            pendingStart = null;
        }
    }

    @Nullable
    public static Activity findActivity(@Nullable Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) {
                return (Activity) context;
            }
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }

    private void buildSteps() {
        switch (module) {
            case WORK_PROGRAMS:
                steps.add(new Step(
                        "Work Programs",
                        "All your tomato programs live here. Tap a card to open it, or use + New Program to start another.",
                        R.id.workProgramRecycler,
                        R.drawable.tutorial_workprogram_selection,
                        TipAnchor.BELOW,
                        200));
                steps.add(new Step(
                        "Inside a program",
                        "Each program shows progress, the crop calendar, season summary, and shortcuts to expenses and milestones.",
                        R.id.fabAddProgram,
                        R.drawable.tutorial_workprogram,
                        TipAnchor.ABOVE,
                        220));
                break;
            case DAILY_TASKS:
                steps.add(new Step(
                        "Daily Tasks",
                        "Today’s growth plan lists milestones and main tasks. Tap a guide hint for help, then check items off as you finish.",
                        R.id.taskListCard,
                        R.drawable.tutorial_daily_task,
                        TipAnchor.BELOW,
                        200));
                steps.add(new Step(
                        "Task actions",
                        "Use Skip or Complete All for the day, Log Daily Expenses for costs, and Monitor Plant Scan to capture plant photos.",
                        R.id.btnDailyExpenses,
                        R.drawable.tutorial_daily_task,
                        TipAnchor.ABOVE,
                        160));
                break;
            case SCAN:
                steps.add(new Step(
                        "Choose what to scan",
                        "This dialog picks the detection type. Choose Fruit, Leaves, or Pest so the right model opens next.",
                        R.id.txtTitle,
                        R.drawable.tutorial_scan_type,
                        TipAnchor.ABOVE,
                        140));
                steps.add(new Step(
                        "Fruit",
                        "Fruit scans check quality, ripeness, and fruit disorders or diseases.",
                        R.id.btnFruit,
                        R.drawable.tutorial_scan_type_fruit,
                        TipAnchor.ABOVE,
                        120));
                steps.add(new Step(
                        "Leaves",
                        "Leaf scans look for common tomato leaf diseases and healthy foliage.",
                        R.id.btnLeaves,
                        R.drawable.tutorial_scan_type_leaves,
                        TipAnchor.ABOVE,
                        120));
                steps.add(new Step(
                        "Pest",
                        "Pest scans help identify insects and pests that may be damaging your crop.",
                        R.id.btnPest,
                        R.drawable.tutorial_scan_type_pest,
                        TipAnchor.ABOVE,
                        120));
                steps.add(new Step(
                        "Camera scan",
                        "After you choose a type, fill the frame with one leaf, fruit, or pest, use good light, then tap to scan.",
                        View.NO_ID,
                        R.drawable.tutorial_scan_camera,
                        TipAnchor.BOTTOM,
                        200));
                break;
            case FINANCE:
                steps.add(new Step(
                        "Projected income",
                        "Choose a saved work program to open its cost and income projection.",
                        R.id.costRecycler,
                        R.drawable.tutorial_finance_menu,
                        TipAnchor.BELOW,
                        200));
                steps.add(new Step(
                        "Calculator",
                        "Review projected net income, yield, farm metrics, and logged costs. Save to Analytics when you are ready.",
                        View.NO_ID,
                        R.drawable.tutorial_finance_calculator,
                        TipAnchor.BOTTOM,
                        220));
                break;
            case ANALYTICS:
                steps.add(new Step(
                        "Financial analytics",
                        "Compare profit and completion across programs. Filter by season or cultivar, then export PDF or CSV.",
                        R.id.tabGroup,
                        R.drawable.tutorial_analytics_overview_financial,
                        TipAnchor.BELOW,
                        200));
                steps.add(new Step(
                        "Disease analytics",
                        "Switch to Disease to see scan totals, healthy vs infected rates, and results by work program.",
                        R.id.btnTabDisease,
                        R.drawable.tutorial_analytics_overview_disease,
                        TipAnchor.BELOW,
                        200));
                break;
            default:
                break;
        }
    }

    private void start() {
        if (running || steps.isEmpty()) {
            notifyFinished();
            return;
        }
        ViewGroup host = customHost;
        if (host == null) {
            View content = activity.findViewById(android.R.id.content);
            if (!(content instanceof ViewGroup)) {
                notifyFinished();
                return;
            }
            host = (ViewGroup) content;
        }
        running = true;
        currentStep = 0;
        overlayHost = host;
        overlayRoot = LayoutInflater.from(activity).inflate(R.layout.overlay_tutorial_spotlight, overlayHost, false);
        maskView = overlayRoot.findViewById(R.id.tutorialMask);
        tipCard = overlayRoot.findViewById(R.id.tutorialTipCard);
        imageView = overlayRoot.findViewById(R.id.imgTutorialStep);
        titleView = overlayRoot.findViewById(R.id.txtTutorialTitle);
        contentView = overlayRoot.findViewById(R.id.txtTutorialContent);
        progressText = overlayRoot.findViewById(R.id.txtTutorialProgress);
        progressBar = overlayRoot.findViewById(R.id.progressTutorial);
        btnPrevious = overlayRoot.findViewById(R.id.btnTutorialPrevious);
        btnSkip = overlayRoot.findViewById(R.id.btnTutorialSkip);
        btnNext = overlayRoot.findViewById(R.id.btnTutorialNext);

        btnPrevious.setOnClickListener(v -> goToPrevious());
        btnSkip.setOnClickListener(v -> finish(true));
        btnNext.setOnClickListener(v -> goToNext());

        overlayHost.addView(overlayRoot, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        overlayRoot.post(this::showCurrentStep);
    }

    private void goToPrevious() {
        if (currentStep > 0) {
            currentStep--;
            showCurrentStep();
        }
    }

    private void goToNext() {
        if (currentStep < steps.size() - 1) {
            currentStep++;
            showCurrentStep();
        } else {
            finish(true);
        }
    }

    private void showCurrentStep() {
        if (!running || overlayRoot == null) return;
        Step step = steps.get(currentStep);
        titleView.setText(step.title);
        contentView.setText(step.content);
        progressText.setText(String.format("Step %d of %d", currentStep + 1, steps.size()));
        progressBar.setProgress((int) (((currentStep + 1) / (float) steps.size()) * 100));
        btnPrevious.setVisibility(currentStep > 0 ? View.VISIBLE : View.GONE);
        btnNext.setText(currentStep == steps.size() - 1 ? "Got it" : "Next");

        if (step.imageRes != 0) {
            imageView.setVisibility(View.VISIBLE);
            imageView.setImageResource(step.imageRes);
            imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            ViewGroup.LayoutParams lp = imageView.getLayoutParams();
            lp.height = dp(step.imageHeightDp > 0 ? step.imageHeightDp : 180);
            imageView.setLayoutParams(lp);
        } else {
            imageView.setVisibility(View.GONE);
        }

        overlayRoot.post(() -> applyHighlight(resolveTarget(step.targetViewId), step));
    }

    @Nullable
    private View resolveTarget(@IdRes int viewId) {
        if (viewId == View.NO_ID) return null;
        if (overlayHost != null) {
            View inHost = overlayHost.findViewById(viewId);
            if (inHost != null) return inHost;
        }
        return activity.findViewById(viewId);
    }

    private void applyHighlight(@Nullable View target, Step step) {
        if (maskView == null) return;
        // Restore step image height before measuring tip placement.
        applyImageHeight(step.imageHeightDp);

        if (target == null || target.getVisibility() != View.VISIBLE
                || target.getWidth() <= 0 || target.getHeight() <= 0) {
            maskView.clearHole();
            positionTipCard(null, step.tipAnchor, step.imageHeightDp);
            return;
        }

        int[] loc = new int[2];
        int[] rootLoc = new int[2];
        target.getLocationOnScreen(loc);
        overlayRoot.getLocationOnScreen(rootLoc);
        float pad = dp(8);
        RectF hole = new RectF(
                loc[0] - rootLoc[0] - pad,
                loc[1] - rootLoc[1] - pad,
                loc[0] - rootLoc[0] + target.getWidth() + pad,
                loc[1] - rootLoc[1] + target.getHeight() + pad);

        maskView.setHole(hole, 16f);
        positionTipCard(hole, step.tipAnchor, step.imageHeightDp);
    }

    private void positionTipCard(@Nullable RectF hole, TipAnchor anchor, int preferredImageDp) {
        if (tipCard == null || overlayRoot == null) return;
        int side = dp(12);
        int topSafe = dp(12);
        int bottomSafe = customHost != null ? dp(24) : dp(72);
        int gap = dp(12);
        int rootH = overlayRoot.getHeight();
        int tipWidthSpec = View.MeasureSpec.makeMeasureSpec(
                Math.max(0, overlayRoot.getWidth() - side * 2), View.MeasureSpec.EXACTLY);

        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) tipCard.getLayoutParams();
        params.width = ViewGroup.LayoutParams.MATCH_PARENT;
        params.setMargins(side, topSafe, side, bottomSafe);

        if (hole == null || anchor == TipAnchor.BOTTOM) {
            params.gravity = Gravity.BOTTOM;
            tipCard.setLayoutParams(params);
            tipCard.setTranslationY(0f);
            return;
        }

        int tipHeight = measureTipHeight(tipWidthSpec);
        int spaceAbove = Math.max(0, (int) hole.top - topSafe - gap);
        int spaceBelow = Math.max(0, rootH - bottomSafe - (int) hole.bottom - gap);

        boolean preferAbove;
        if (anchor == TipAnchor.ABOVE) {
            preferAbove = true;
        } else if (anchor == TipAnchor.BELOW) {
            preferAbove = spaceBelow < tipHeight && spaceAbove > spaceBelow;
        } else {
            preferAbove = hole.centerY() > rootH * 0.55f;
        }

        // Shrink screenshot if needed so the tip fits beside the highlight.
        int usable = preferAbove ? spaceAbove : spaceBelow;
        if (usable < tipHeight && imageView != null && imageView.getVisibility() == View.VISIBLE) {
            int chrome = tipHeight - imageView.getMeasuredHeight();
            int maxImage = Math.max(dp(72), usable - chrome - dp(8));
            int desired = preferredImageDp > 0 ? dp(preferredImageDp) : imageView.getLayoutParams().height;
            if (maxImage < desired) {
                applyImageHeightPx(maxImage);
                tipHeight = measureTipHeight(tipWidthSpec);
                spaceAbove = Math.max(0, (int) hole.top - topSafe - gap);
                spaceBelow = Math.max(0, rootH - bottomSafe - (int) hole.bottom - gap);
            }
        }

        float aboveY = hole.top - tipHeight - gap;
        float belowY = hole.bottom + gap;
        boolean canAbove = aboveY >= topSafe;
        boolean canBelow = belowY + tipHeight <= rootH - bottomSafe;

        if (preferAbove && canAbove) {
            placeAt(params, aboveY);
        } else if (!preferAbove && canBelow) {
            placeAt(params, belowY);
        } else if (canAbove) {
            placeAt(params, aboveY);
        } else if (canBelow) {
            placeAt(params, belowY);
        } else if (spaceAbove >= spaceBelow && spaceAbove > dp(48)) {
            // Clamp into the larger free band so the tip still clears the hole.
            placeAt(params, Math.max(topSafe, hole.top - tipHeight - gap));
        } else if (spaceBelow > dp(48)) {
            placeAt(params, Math.min(belowY, rootH - bottomSafe - tipHeight));
        } else {
            // Last resort: bottom dock only when tip would not cover most of the hole.
            float tipTopIfBottom = rootH - bottomSafe - tipHeight;
            if (tipTopIfBottom >= hole.bottom + gap * 0.5f || tipTopIfBottom + tipHeight <= hole.top) {
                params.gravity = Gravity.BOTTOM;
                tipCard.setLayoutParams(params);
                tipCard.setTranslationY(0f);
            } else if (hole.centerY() > rootH * 0.5f) {
                placeAt(params, topSafe);
            } else {
                placeAt(params, Math.max(topSafe, rootH - bottomSafe - tipHeight));
            }
        }
    }

    private int measureTipHeight(int tipWidthSpec) {
        tipCard.measure(tipWidthSpec, View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        return tipCard.getMeasuredHeight();
    }

    private void applyImageHeight(int imageHeightDp) {
        if (imageView == null || imageView.getVisibility() != View.VISIBLE) return;
        applyImageHeightPx(dp(imageHeightDp > 0 ? imageHeightDp : 180));
    }

    private void applyImageHeightPx(int heightPx) {
        if (imageView == null) return;
        ViewGroup.LayoutParams lp = imageView.getLayoutParams();
        lp.height = Math.max(dp(64), heightPx);
        imageView.setLayoutParams(lp);
    }

    private void placeAt(FrameLayout.LayoutParams params, float y) {
        params.gravity = Gravity.TOP;
        tipCard.setLayoutParams(params);
        tipCard.setTranslationY(y);
    }

    private void finish(boolean markSeen) {
        if (!running) return;
        running = false;
        if (active == this) {
            active = null;
        }
        if (overlayHost != null && overlayRoot != null) {
            overlayHost.removeView(overlayRoot);
        }
        overlayRoot = null;
        if (markSeen) {
            TutorialManager.markModuleTipSeen(activity, userId, module);
        }
        notifyFinished();
    }

    private void notifyFinished() {
        if (finishedListener != null) {
            finishedListener.onFinished();
        }
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
