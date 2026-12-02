package com.android.tomatoapp;

import android.app.Application;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.util.Log;

import androidx.annotation.NonNull;

import com.android.tomatoapp.core.database.AppDatabase;
import com.android.tomatoapp.settings.data.SettingsPreferences;
import com.android.tomatoapp.core.network.LocalDataManager;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.FirebaseDatabase;

public class TomatoAppApplication extends Application {
    private static final String TAG = "TomatoAppApplication";
    private ConnectivityManager.NetworkCallback networkCallback;

    @Override
    public void onCreate() {
        super.onCreate();
        SettingsPreferences.applyNightMode(this);
        Log.d(TAG, "Application onCreate");

        // Enable Firebase Realtime Database offline persistence.
        // Must execute before other Realtime Database operations.
        FirebaseDatabase.getInstance().setPersistenceEnabled(true);

        // Initialize local Room database
        AppDatabase.getInstance(this);

        FirebaseAuth.getInstance().addAuthStateListener(auth -> {
            FirebaseUser user = auth.getCurrentUser();
            if (user == null) return;
            Log.d(TAG, "Auth ready, draining sync queue");
            LocalDataManager.getInstance(this).processSyncQueue(this, user.getUid());
            LocalDataManager.getInstance(this).flushPendingWeather(this);
        });
        registerNetworkCallback();
    }

    private void registerNetworkCallback() {
        ConnectivityManager manager = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        if (manager == null || networkCallback != null) return;
        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onCapabilitiesChanged(@NonNull Network network,
                                               @NonNull NetworkCapabilities capabilities) {
                boolean validated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                        && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                if (!validated) return;
                Log.d(TAG, "Validated network available");
                FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
                if (user != null) {
                    LocalDataManager.getInstance(TomatoAppApplication.this)
                            .processSyncQueue(TomatoAppApplication.this, user.getUid());
                }
                LocalDataManager.getInstance(TomatoAppApplication.this)
                        .flushPendingWeather(TomatoAppApplication.this);
            }
        };
        manager.registerDefaultNetworkCallback(networkCallback);
    }

    @Override
    public void onTerminate() {
        super.onTerminate();
        Log.d(TAG, "Application onTerminate - saving data");
        
        // Save all data before app closes
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser != null) {
            LocalDataManager manager = LocalDataManager.getInstance(this);
            // Sync settings
            manager.syncSettingsToLocal(this, currentUser.getUid());
        }
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        Log.w(TAG, "Low memory warning");
    }
}
