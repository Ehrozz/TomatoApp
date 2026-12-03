package com.android.tomatoapp.common.ui.tutorial;

import android.app.Activity;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.IdRes;
import androidx.annotation.Nullable;

import com.android.tomatoapp.R;
import com.android.tomatoapp.common.managers.TutorialManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.List;

/**
 * Medium onboarding: highlights real Home controls with short tips and screenshots.
 */
public final class HomeSpotlightTutorial {

    public static final String EXTRA_START_TUTORIAL = "extra_start_home_tutorial";

    private enum TipAnchor {
        /** Prefer below the highlight, then above, then bottom. */
        AUTO,
        /** Prefer above the highlight (Disease Scan / Finance). */
        ABOVE,
        /** Prefer below the highlight (Weather / Work program). */
        BELOW,
        /** Pin near the bottom (Welcome / Bottom nav). */
        BOTTOM
    }

    private final Activity activity;
    private final String userId;
    private final List<Step> steps = new ArrayList<>();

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

    private static final class Step {
        final String title;
        final String content;
        @IdRes final int targetViewId;
        @DrawableRes final int imageRes;
        final boolean scrollToTarget;
        final TipAnchor tipAnchor;
        final boolean showImage;
        /** Image area height in dp; 0 keeps the layout default. */
        final int imageHeightDp;

        Step(String title, String content, @IdRes int targetViewId,
             @DrawableRes int imageRes, boolean scrollToTarget,
             TipAnchor tipAnchor, boolean showImage, int imageHeightDp) {
            this.title = title;
            this.content = content;
            this.targetViewId = targetViewId;
            this.imageRes = imageRes;
            this.scrollToTarget = scrollToTarget;
            this.tipAnchor = tipAnchor;
            this.showImage = showImage;
            this.imageHeightDp = imageHeightDp;
        }
    }

    public HomeSpotlightTutorial(Activity activity, String userId) {
        this.activity = activity;
        this.userId = userId;
        buildSteps();
    }

    private void buildSteps() {
        // Welcome: spotlight the live Home content (no overlapping screenshot).
        steps.add(new Step(
                "Welcome to TomatoApp",
                "This is your Home screen. Next we’ll point out each main tool. You can skip anytime and replay from Settings.",
                R.id.contentScrollView,
                0,
                false,
                TipAnchor.BOTTOM,
                false,
                0));
        steps.add(new Step(
                "Weather",
                "Check today’s conditions at a glance. Tap for the fuller forecast, or long-press to change location.",
                R.id.weatherCard,
                R.drawable.tutorial_weather,
                true,
                TipAnchor.BELOW,
                true,
                160));
        steps.add(new Step(
                "Current work program",
                "See your active cultivar and growth stage here. Tap View to open the full work program, calendar, and tasks.",
                R.id.monitorCard,
                R.drawable.tutorial_workprogram,
                true,
                TipAnchor.BOTTOM,
                true,
                280));
        steps.add(new Step(
                "Disease Scan",
                "Scan tomato leaves or fruit with the camera to identify diseases, disorders, or healthy plants.",
                R.id.ipmCard,
                R.drawable.tutorial_disease_scan,
                true,
                TipAnchor.ABOVE,
                true,
                160));
        steps.add(new Step(
                "Finance",
                "Track costs and projected income for your programs so you can plan harvests with clearer numbers.",
                R.id.projectedIncomeCard,
                R.drawable.tutorial_finance,
                true,
                TipAnchor.ABOVE,
                true,
                160));
        steps.add(new Step(
                "Bottom navigation",
                "Jump between Home, Scan, Analytics, Work Programs, and Settings from any main screen.",
                R.id.bottom_navigation,
                R.drawable.tutorial_bottom_navigation,
                false,
                TipAnchor.ABOVE,
                true,
                140));
    }

    public void start() {
        if (running || activity.isFinishing()) {
            return;
        }
        View content = activity.findViewById(android.R.id.content);
        if (!(content instanceof ViewGroup)) {
            return;
        }
        running = true;
        currentStep = 0;

        overlayHost = (ViewGroup) content;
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

        // First-open only: mark completed as soon as the tour is shown so leaving
        // mid-tour (back / nav away) does not re-show on the next Home open.
        TutorialManager.markTutorialCompleted(activity, userId);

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
        if (!running || overlayRoot == null) {
            return;
        }
        Step step = steps.get(currentStep);
        titleView.setText(step.title);
        contentView.setText(step.content);
        progressText.setText(String.format("Step %d of %d", currentStep + 1, steps.size()));
        progressBar.setProgress((int) (((currentStep + 1) / (float) steps.size()) * 100));
        btnPrevious.setVisibility(currentStep > 0 ? View.VISIBLE : View.GONE);
        btnNext.setText(currentStep == steps.size() - 1 ? "Finish" : "Next");

        if (step.showImage && step.imageRes != 0) {
            imageView.setVisibility(View.VISIBLE);
            imageView.setImageResource(step.imageRes);
            imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            ViewGroup.LayoutParams imageParams = imageView.getLayoutParams();
            imageParams.height = dp(step.imageHeightDp > 0 ? step.imageHeightDp : 160);
            imageView.setLayoutParams(imageParams);
        } else {
            imageView.setVisibility(View.GONE);
        }

        View target = resolveTarget(step.targetViewId);
        if (target != null && step.scrollToTarget) {
            ensureVisible(target, step.tipAnchor);
        }

        // Wait for scroll/layout, then highlight + place tip.
        overlayRoot.post(() -> overlayRoot.post(() -> {
            View resolved = resolveTarget(step.targetViewId);
            applyHighlight(resolved, step);
        }));
    }

    @Nullable
    private View resolveTarget(@IdRes int viewId) {
        if (viewId == View.NO_ID) {
            return null;
        }
        return activity.findViewById(viewId);
    }

    private void ensureVisible(View target, TipAnchor anchor) {
        ScrollView scrollView = activity.findViewById(R.id.contentScrollView);
        if (scrollView == null) {
            target.requestRectangleOnScreen(new Rect(0, 0, target.getWidth(), target.getHeight()), false);
            return;
        }
        scrollView.post(() -> {
            int[] scrollLoc = new int[2];
            int[] targetLoc = new int[2];
            scrollView.getLocationOnScreen(scrollLoc);
            target.getLocationOnScreen(targetLoc);
            int targetTopInContent = targetLoc[1] - scrollLoc[1] + scrollView.getScrollY();
            // ABOVE tips need the target lower on screen; BELOW tips need it near the top.
            int desiredOffsetFromViewportTop = anchor == TipAnchor.ABOVE
                    ? Math.round(scrollView.getHeight() * 0.55f)
                    : dp(24);
            int y = Math.max(0, targetTopInContent - desiredOffsetFromViewportTop);
            scrollView.smoothScrollTo(0, y);
        });
    }

    private void applyHighlight(@Nullable View target, Step step) {
        if (maskView == null) {
            return;
        }
        if (target == null || target.getVisibility() != View.VISIBLE) {
            maskView.clearHole();
            positionTipCard(null, step.tipAnchor);
            return;
        }

        int[] loc = new int[2];
        target.getLocationOnScreen(loc);
        int[] rootLoc = new int[2];
        overlayRoot.getLocationOnScreen(rootLoc);

        float pad = dp(8);
        RectF hole = new RectF(
                loc[0] - rootLoc[0] - pad,
                loc[1] - rootLoc[1] - pad,
                loc[0] - rootLoc[0] + target.getWidth() + pad,
                loc[1] - rootLoc[1] + target.getHeight() + pad);

        // Bottom-anchored tips: keep the spotlight clear of the tip card area.
        if (step.tipAnchor == TipAnchor.BOTTOM) {
            int reservedForTip = step.showImage
                    ? dp(Math.max(220, step.imageHeightDp + 140))
                    : dp(200);
            hole.bottom = Math.min(hole.bottom, overlayRoot.getHeight() - reservedForTip);
        }

        // Bottom nav: keep tip above the bar.
        if (target.getId() == R.id.bottom_navigation) {
            hole.top = Math.max(0, hole.top);
        }

        maskView.setHole(hole, target.getId() == R.id.contentScrollView ? 12f : 18f);
        positionTipCard(hole, step.tipAnchor);
    }

    private void positionTipCard(@Nullable RectF hole, TipAnchor anchor) {
        if (tipCard == null || overlayRoot == null) {
            return;
        }

        int sideMargin = dp(12);
        int topSafe = dp(12);
        int bottomSafe = dp(72);
        int gap = dp(14);

        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) tipCard.getLayoutParams();
        params.width = ViewGroup.LayoutParams.MATCH_PARENT;
        params.setMargins(sideMargin, topSafe, sideMargin, bottomSafe);

        tipCard.measure(
                View.MeasureSpec.makeMeasureSpec(overlayRoot.getWidth() - sideMargin * 2, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int tipHeight = tipCard.getMeasuredHeight();

        if (hole == null || anchor == TipAnchor.BOTTOM) {
            params.gravity = Gravity.BOTTOM;
            tipCard.setLayoutParams(params);
            tipCard.setTranslationY(0f);
            tipCard.setTranslationX(0f);
            return;
        }

        boolean preferAbove = anchor == TipAnchor.ABOVE
                || (anchor == TipAnchor.AUTO && hole.centerY() > overlayRoot.getHeight() * 0.42f);

        float aboveY = hole.top - tipHeight - gap;
        float belowY = hole.bottom + gap;
        boolean canAbove = aboveY >= topSafe;
        boolean canBelow = belowY + tipHeight <= overlayRoot.getHeight() - bottomSafe;

        if (preferAbove && canAbove) {
            placeTipAt(params, aboveY);
            return;
        }
        if (!preferAbove && canBelow) {
            placeTipAt(params, belowY);
            return;
        }
        if (canAbove) {
            placeTipAt(params, aboveY);
            return;
        }
        if (canBelow) {
            placeTipAt(params, belowY);
            return;
        }

        // Last resort: bottom, still try not to fully cover the hole.
        params.gravity = Gravity.BOTTOM;
        tipCard.setLayoutParams(params);
        tipCard.setTranslationY(0f);
    }

    private void placeTipAt(FrameLayout.LayoutParams params, float translationY) {
        params.gravity = Gravity.TOP;
        tipCard.setLayoutParams(params);
        tipCard.setTranslationY(translationY);
        tipCard.setTranslationX(0f);
    }

    private void finish(boolean markCompleted) {
        if (!running) {
            return;
        }
        running = false;
        if (overlayHost != null && overlayRoot != null) {
            overlayHost.removeView(overlayRoot);
        }
        overlayRoot = null;
        if (markCompleted) {
            TutorialManager.markTutorialCompleted(activity, userId);
        }
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
