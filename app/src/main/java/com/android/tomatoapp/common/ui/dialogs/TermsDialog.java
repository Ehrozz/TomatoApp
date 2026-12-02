package com.android.tomatoapp.common.ui.dialogs;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.Html;
import android.view.View;
import android.view.Window;
import android.widget.TextView;
import com.android.tomatoapp.R;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

public class TermsDialog extends Dialog {

    private static final String PREFS_NAME = "TermsPrefs";
    private static final String KEY_TERMS_ACCEPTED = "terms_accepted";
    private static final String KEY_TERMS_VERSION = "terms_version";
    private static final String FIREBASE_TERMS_ACCEPTED = "termsAccepted";
    private static final String FIREBASE_TERMS_VERSION = "termsVersion";
    private static final int CURRENT_TERMS_VERSION = 3;

    private final Context context;
    private final OnTermsAcceptedListener listener;
    private final String userId;
    private final boolean readOnly;

    public interface OnTermsAcceptedListener {
        void onTermsAccepted();
        void onTermsDeclined();
    }

    public interface TermsCheckCallback {
        void onResult(boolean accepted);
    }

    public TermsDialog(@NonNull Context context, OnTermsAcceptedListener listener) {
        this(context, null, false, listener);
    }

    public TermsDialog(@NonNull Context context, String userId, OnTermsAcceptedListener listener) {
        this(context, userId, false, listener);
    }

    private TermsDialog(@NonNull Context context, String userId, boolean readOnly,
                        OnTermsAcceptedListener listener) {
        super(context);
        this.context = context;
        this.userId = userId;
        this.readOnly = readOnly;
        this.listener = listener;
    }

    /** Shows a view-only copy of the terms (Settings). */
    public static void showReadOnly(@NonNull Context context) {
        new TermsDialog(context, null, true, null).show();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.dialog_user_agreement);
        setCancelable(readOnly);

        TextView txtTitle = findViewById(R.id.txtTitle);
        TextView txtAgreement = findViewById(R.id.txtAgreement);
        MaterialCheckBox chkAgree = findViewById(R.id.chkAgree);
        MaterialButton btnAccept = findViewById(R.id.btnAccept);

        if (txtTitle == null || txtAgreement == null || chkAgree == null || btnAccept == null) {
            dismiss();
            if (listener != null) {
                listener.onTermsDeclined();
            }
            return;
        }

        txtTitle.setText(context.getString(R.string.terms_title));

        String termsText = context.getString(R.string.terms_full_text);
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
            txtAgreement.setText(Html.fromHtml(termsText.replace("\n", "<br>"), Html.FROM_HTML_MODE_LEGACY));
        } else {
            txtAgreement.setText(Html.fromHtml(termsText.replace("\n", "<br>")));
        }

        if (readOnly) {
            chkAgree.setVisibility(View.GONE);
            btnAccept.setEnabled(true);
            btnAccept.setText(android.R.string.ok);
            btnAccept.setOnClickListener(v -> dismiss());
            return;
        }

        chkAgree.setOnCheckedChangeListener((buttonView, isChecked) ->
                btnAccept.setEnabled(isChecked));

        btnAccept.setOnClickListener(v -> {
            if (chkAgree.isChecked()) {
                saveTermsAcceptance();
                dismiss();
                if (listener != null) {
                    listener.onTermsAccepted();
                }
            }
        });
    }

    private void saveTermsAcceptance() {
        persistLocalAcceptance(context, userId);

        // Durable account-level flag so logout/login does not re-prompt.
        if (userId != null && !userId.isEmpty()) {
            DatabaseReference userRef = FirebaseDatabase.getInstance()
                    .getReference("users")
                    .child(userId);
            userRef.child(FIREBASE_TERMS_ACCEPTED).setValue(true);
            userRef.child(FIREBASE_TERMS_VERSION).setValue(CURRENT_TERMS_VERSION);
        }
    }

    private static void persistLocalAcceptance(Context context, @Nullable String userId) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();

        if (userId != null && !userId.isEmpty()) {
            editor.putBoolean(KEY_TERMS_ACCEPTED + "_" + userId, true);
            editor.putInt(KEY_TERMS_VERSION + "_" + userId, CURRENT_TERMS_VERSION);
        } else {
            editor.putBoolean(KEY_TERMS_ACCEPTED, true);
            editor.putInt(KEY_TERMS_VERSION, CURRENT_TERMS_VERSION);
        }
        // commit() so acceptance survives immediate navigation / process pressure
        editor.commit();

        SharedPreferences appPrefs = context.getSharedPreferences("AppPrefs", Context.MODE_PRIVATE);
        appPrefs.edit().putBoolean("UserAgreementAccepted", true).commit();
    }

    /**
     * Local-only check. Prefer {@link #checkTermsAccepted} when a network-backed
     * answer is needed (e.g. after logout/login).
     */
    public static boolean areTermsAccepted(Context context, String userId) {
        if (userId == null || userId.isEmpty()) {
            return false;
        }

        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String acceptedKey = KEY_TERMS_ACCEPTED + "_" + userId;
        String versionKey = KEY_TERMS_VERSION + "_" + userId;

        boolean accepted = prefs.getBoolean(acceptedKey, false);
        int version = prefs.getInt(versionKey, 0);

        if (accepted && version >= CURRENT_TERMS_VERSION) {
            return true;
        }

        // Migrate legacy global acceptance onto this user once.
        boolean legacyAccepted = prefs.getBoolean(KEY_TERMS_ACCEPTED, false);
        int legacyVersion = prefs.getInt(KEY_TERMS_VERSION, 0);
        if (legacyAccepted && legacyVersion >= CURRENT_TERMS_VERSION) {
            persistLocalAcceptance(context, userId);
            return true;
        }

        SharedPreferences appPrefs = context.getSharedPreferences("AppPrefs", Context.MODE_PRIVATE);
        if (appPrefs.getBoolean("UserAgreementAccepted", false) && accepted) {
            // Older installs may have accepted without a stored version — treat as accepted
            // and stamp the current version so login does not re-prompt.
            persistLocalAcceptance(context, userId);
            return true;
        }

        return false;
    }

    /**
     * Checks local prefs first, then Firebase user profile, caching a positive
     * result locally so subsequent logins stay offline-friendly.
     */
    public static void checkTermsAccepted(Context context, String userId, TermsCheckCallback callback) {
        if (callback == null) {
            return;
        }
        if (userId == null || userId.isEmpty()) {
            callback.onResult(false);
            return;
        }
        if (areTermsAccepted(context, userId)) {
            callback.onResult(true);
            return;
        }

        DatabaseReference userRef = FirebaseDatabase.getInstance()
                .getReference("users")
                .child(userId);
        userRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Boolean accepted = snapshot.child(FIREBASE_TERMS_ACCEPTED).getValue(Boolean.class);
                Integer version = snapshot.child(FIREBASE_TERMS_VERSION).getValue(Integer.class);
                boolean ok = Boolean.TRUE.equals(accepted)
                        && version != null
                        && version >= CURRENT_TERMS_VERSION;
                if (ok) {
                    persistLocalAcceptance(context, userId);
                }
                callback.onResult(ok);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                callback.onResult(false);
            }
        });
    }

    public static boolean areTermsAccepted(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        boolean accepted = prefs.getBoolean(KEY_TERMS_ACCEPTED, false);
        int version = prefs.getInt(KEY_TERMS_VERSION, 0);
        return accepted && version >= CURRENT_TERMS_VERSION;
    }

    /** Public so Register / Login can stamp acceptance after account creation. */
    public static void markTermsAccepted(Context context, String userId) {
        persistLocalAcceptance(context, userId);
        if (userId != null && !userId.isEmpty()) {
            DatabaseReference userRef = FirebaseDatabase.getInstance()
                    .getReference("users")
                    .child(userId);
            userRef.child(FIREBASE_TERMS_ACCEPTED).setValue(true);
            userRef.child(FIREBASE_TERMS_VERSION).setValue(CURRENT_TERMS_VERSION);
        }
    }

    public static void resetTermsAcceptance(Context context, String userId) {
        if (userId == null || userId.isEmpty()) {
            return;
        }

        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        editor.remove(KEY_TERMS_ACCEPTED + "_" + userId);
        editor.remove(KEY_TERMS_VERSION + "_" + userId);
        editor.commit();
    }

    public static void resetTermsAcceptance(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        editor.remove(KEY_TERMS_ACCEPTED);
        editor.remove(KEY_TERMS_VERSION);
        editor.commit();
    }
}
