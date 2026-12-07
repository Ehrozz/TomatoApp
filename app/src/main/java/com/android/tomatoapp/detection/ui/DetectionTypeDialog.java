package com.android.tomatoapp.detection.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.Animation;
import android.view.animation.ScaleAnimation;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.android.tomatoapp.R;
import com.android.tomatoapp.common.managers.TutorialManager;
import com.android.tomatoapp.common.ui.tutorial.ModuleSpotlightTutorial;
import com.android.tomatoapp.detection.ScanTypeAvailability;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class DetectionTypeDialog extends Dialog {

    public enum DetectionType {
        FRUIT,
        LEAVES,
        PEST
    }

    private OnDetectionTypeSelectedListener listener;
    private ScanTypeAvailability availability;
    private FrameLayout tutorialHost;
    private boolean scanTutorialStarted;

    public interface OnDetectionTypeSelectedListener {
        void onDetectionTypeSelected(DetectionType type);
    }

    public DetectionTypeDialog(@NonNull Context context, OnDetectionTypeSelectedListener listener) {
        this(context, ScanTypeAvailability.all(), listener);
    }

    public DetectionTypeDialog(@NonNull Context context,
                               @NonNull ScanTypeAvailability availability,
                               OnDetectionTypeSelectedListener listener) {
        super(context, R.style.DetectionTypeDialogStyle);
        this.availability = availability != null ? availability : ScanTypeAvailability.all();
        this.listener = listener;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);

        tutorialHost = new FrameLayout(getContext());
        View body = getLayoutInflater().inflate(R.layout.dialog_detection_type, tutorialHost, false);
        FrameLayout.LayoutParams bodyParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER);
        int side = Math.round(20 * getContext().getResources().getDisplayMetrics().density);
        bodyParams.setMargins(side, side, side, side);
        tutorialHost.addView(body, bodyParams);
        setContentView(tutorialHost);
        setCancelable(true);

        Window window = getWindow();
        if (window != null) {
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setDimAmount(0.55f);
        }

        MaterialCardView btnFruit = findViewById(R.id.btnFruit);
        MaterialCardView btnLeaves = findViewById(R.id.btnLeaves);
        MaterialCardView btnPest = findViewById(R.id.btnPest);
        TextView txtTitle = findViewById(R.id.txtTitle);

        if (txtTitle != null) {
            txtTitle.setText("Select Detection Type");
        }

        applyAvailability(btnFruit, availability.fruit);
        applyAvailability(btnLeaves, availability.leaves);
        applyAvailability(btnPest, availability.pest);

        setupCardClickListener(btnFruit, DetectionType.FRUIT);
        setupCardClickListener(btnLeaves, DetectionType.LEAVES);
        setupCardClickListener(btnPest, DetectionType.PEST);

        animateCardsOnShow(btnFruit, btnLeaves, btnPest);
    }

    private void applyAvailability(MaterialCardView card, boolean enabled) {
        if (card == null) return;
        card.setVisibility(enabled ? View.VISIBLE : View.GONE);
    }

    @Override
    protected void onStart() {
        super.onStart();
        maybeShowScanTutorial();
    }

    private void maybeShowScanTutorial() {
        if (scanTutorialStarted || tutorialHost == null) {
            return;
        }
        Activity activity = ModuleSpotlightTutorial.findActivity(getContext());
        if (activity == null) {
            return;
        }
        scanTutorialStarted = true;
        // Dialog is already visible; tip tour overlays this dialog host.
        ModuleSpotlightTutorial.maybeStart(
                activity,
                tutorialHost,
                TutorialManager.Module.SCAN,
                null);
    }

    @Override
    public void dismiss() {
        // Picking a type or canceling used to tear down the overlay without
        // persisting "seen", so the Scan tip reappeared every open.
        if (scanTutorialStarted) {
            markScanTipSeen();
            ModuleSpotlightTutorial.cancelPendingAndDismissOverlay();
        }
        super.dismiss();
    }

    private void markScanTipSeen() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        Activity activity = ModuleSpotlightTutorial.findActivity(getContext());
        if (user == null || activity == null) {
            return;
        }
        TutorialManager.markModuleTipSeen(activity, user.getUid(), TutorialManager.Module.SCAN);
    }

    private void setupCardClickListener(MaterialCardView card, DetectionType type) {
        if (card != null) {
            card.setOnClickListener(v -> {
                ScaleAnimation scaleAnimation = new ScaleAnimation(
                    1.0f, 0.95f, 1.0f, 0.95f,
                    Animation.RELATIVE_TO_SELF, 0.5f,
                    Animation.RELATIVE_TO_SELF, 0.5f
                );
                scaleAnimation.setDuration(100);
                scaleAnimation.setAnimationListener(new Animation.AnimationListener() {
                    @Override
                    public void onAnimationStart(Animation animation) {}

                    @Override
                    public void onAnimationEnd(Animation animation) {
                        if (listener != null) {
                            listener.onDetectionTypeSelected(type);
                        }
                        dismiss();
                    }

                    @Override
                    public void onAnimationRepeat(Animation animation) {}
                });
                card.startAnimation(scaleAnimation);
            });
        }
    }

    private void animateCardsOnShow(MaterialCardView... cards) {
        int visibleIndex = 0;
        for (MaterialCardView card : cards) {
            if (card == null || card.getVisibility() != View.VISIBLE) {
                continue;
            }
            card.setAlpha(0f);
            card.setScaleX(0.8f);
            card.setScaleY(0.8f);

            card.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(300)
                .setStartDelay(visibleIndex * 100L)
                .start();
            visibleIndex++;
        }
    }
}
