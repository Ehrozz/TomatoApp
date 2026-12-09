package com.android.tomatoapp.core.ui;

import android.annotation.SuppressLint;
import android.Manifest;
import android.content.pm.PackageManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import com.android.tomatoapp.common.models.UserLocation;
import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.cardview.widget.CardView;
import androidx.core.graphics.Insets;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.GravityCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.ValueEventListener;

import com.android.tomatoapp.R;
import com.android.tomatoapp.auth.ui.ProfileActivity;
import com.android.tomatoapp.common.managers.TutorialManager;
import com.android.tomatoapp.common.ui.tutorial.HomeSpotlightTutorial;
import com.android.tomatoapp.common.models.IPM;
import com.android.tomatoapp.common.utils.PhilippineLocations;
import com.android.tomatoapp.common.utils.QuezonBarangays;
import com.android.tomatoapp.core.network.LocalDataManager;
import com.android.tomatoapp.financial.ui.CostSelection;
import com.android.tomatoapp.notifications.GeneralUpdateScheduler;
import com.android.tomatoapp.notifications.NotificationChannels;
import com.android.tomatoapp.notifications.NotificationListActivity;
import com.android.tomatoapp.notifications.NotificationPermissionHelper;
import com.android.tomatoapp.settings.data.SettingsPreferences;
import com.android.tomatoapp.settings.ui.SettingsActivity;
import com.android.tomatoapp.weather.data.WeatherDataCollector;
import com.android.tomatoapp.weather.ui.ForecastActivity;
import com.android.tomatoapp.weather.data.OpenMeteoClient;
import com.android.tomatoapp.workprogram.data.WorkProgramDataHelper;
import com.android.tomatoapp.workprogram.data.WorkProgramEntity;
import com.android.tomatoapp.workprogram.ui.WorkProgramSelection;
import com.android.tomatoapp.workprogram.ui.Workprogram;
import com.android.tomatoapp.common.utils.AppClock;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;
import android.widget.AutoCompleteTextView;
import android.widget.PopupMenu;
import android.location.Location;
import android.location.Geocoder;
import android.location.Address;
import android.os.Handler;
import android.os.Looper;
import java.util.Locale;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.net.HttpURLConnection;
import java.net.URL;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import org.json.JSONObject;
import org.json.JSONArray;
import com.android.tomatoapp.weather.ui.CityManagementActivity;
import com.github.mikephil.charting.charts.HorizontalBarChart;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.animation.Easing;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.github.mikephil.charting.formatter.ValueFormatter;

public class MainActivity extends BaseBottomNavActivity {

    private static final String TAG = "MainActivity";

    FirebaseAuth mAuth;
    FirebaseUser user;
    View workprogramselectionCard;
    View IPMCard;
    View projectedIncomeCard;
    com.google.android.material.button.MaterialButton btnViewWorkprogram;
    private ImageView userAvatarImage;
    private TextView userInitials;
    private TextView greetingText;
    private boolean tutorialRequested;

    // Weather UI
    private TextView weatherCondition;
    private TextView weatherTemp;
    private TextView weatherLocation;
    private ImageView weatherIcon;
    private View weatherCard;

    // Charts
    private com.github.mikephil.charting.charts.HorizontalBarChart expensesBarChart;
    private TextView expensesOverviewExpand;
    private TextView expensesOverviewHint;
    private TextView expensesOverviewSelected;
    private boolean expensesOverviewExpanded;
    private int expensesOverviewBarCount;
    private List<String> expensesOverviewLabels = new ArrayList<>();
    private static final int EXPENSES_VISIBLE_BARS_COLLAPSED = 5;
    private static final int EXPENSES_VISIBLE_BARS_EXPANDED = 9;
    private static final int EXPENSES_CHART_HEIGHT_COLLAPSED_DP = 270;
    private static final int EXPENSES_CHART_HEIGHT_EXPANDED_DP = 380;
    /** Per-bar row height when fewer programs than the visible slot count. */
    private static final int EXPENSES_ROW_HEIGHT_DP = 52;
    /** Extra vertical space for ₱ axis labels + chart padding when few bars. */
    private static final int EXPENSES_CHART_VERTICAL_PAD_DP = 72;

    private FusedLocationProviderClient fusedLocationClient;
    private static final int REQ_LOCATION = 2001;
    private static final String WEATHER_PREF = "WeatherPref";
    private static final String KEY_LAT = "lat";
    private static final String KEY_LON = "lon";
    private static final String KEY_NAME = "name";

    private TextView activeCultivarName, activeStageName, activeDayCount;
    private android.widget.ProgressBar stageProgress;
    private List<com.android.tomatoapp.workprogram.data.WorkProgramEntity> workProgramList = new ArrayList<>();
    private String activeProgramId;
    private Map<String, Integer> currentPhases = new HashMap<>();

    @SuppressLint("SetTextI18n")
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        PhilippineLocations.debugCheckRegionSizes();

        NotificationChannels.ensureCreated(this);
        NotificationPermissionHelper.ensurePermission(this);
        com.android.tomatoapp.notifications.NotificationScheduleManager.rescheduleAll(this);

        mAuth = FirebaseAuth.getInstance();
        user = mAuth.getCurrentUser();
        
        // Setup Bottom Navigation
        setupBottomNavigation();

        workprogramselectionCard = findViewById(R.id.monitorCard);
        IPMCard = findViewById(R.id.ipmCard);
        projectedIncomeCard = findViewById(R.id.projectedIncomeCard);
        btnViewWorkprogram = findViewById(R.id.btnViewWorkprogram);

        // Weather views
        weatherCondition = findViewById(R.id.weatherCondition);
        weatherTemp = findViewById(R.id.weatherTemp);
        weatherLocation = findViewById(R.id.weatherLocation);
        weatherIcon = findViewById(R.id.weatherIcon);
        weatherCard = findViewById(R.id.weatherCard);

        // Active Program Monitoring
        activeCultivarName = findViewById(R.id.activeCultivarName);
        activeStageName = findViewById(R.id.activeStageName);
        activeDayCount = findViewById(R.id.activeDayCount);
        stageProgress = findViewById(R.id.stageProgress);
        View programSelector = findViewById(R.id.programSelector);
        if (programSelector != null) {
            programSelector.setOnClickListener(v -> showProgramSelectionDialog());
        }
        setupActiveProgramMonitoring();
        
        // Add a manage locations button/icon in code if not in layout, 
        // but for now we'll use long-press on weather card to offer choice

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
        
        // Setup bell icon click listener
        View bell = findViewById(R.id.notificationBellIcon);
        if (bell != null) {
            bell.setOnClickListener(v -> {
                try {
                    startActivity(new Intent(MainActivity.this, com.android.tomatoapp.notifications.NotificationListActivity.class));
                } catch (Exception e) {
                    Log.e(TAG, "Failed to open notifications", e);
                    Toast.makeText(MainActivity.this, "Unable to open notifications", Toast.LENGTH_SHORT).show();
                }
            });
        }
        
        // Setup profile click listener
        View profileCard = findViewById(R.id.profileCard);
        if (profileCard != null) profileCard.setOnClickListener(v -> startActivity(new Intent(MainActivity.this, ProfileActivity.class)));

        if (user != null) {
            // Update UI with user info
            TextView userNameText = findViewById(R.id.userName);
            greetingText = findViewById(R.id.greetingText);
            userInitials = findViewById(R.id.userInitials);
            userAvatarImage = findViewById(R.id.userAvatarImage);
            
            String name = user.getDisplayName();
            if (name != null && !name.isEmpty()) {
                userNameText.setText(name);
                userInitials.setText(getInitials(name));
                updateGreeting(name, null);
            } else {
                // Fetch from Database if DisplayName is not set
                DatabaseReference ref = FirebaseDatabase.getInstance().getReference("users").child(user.getUid());
                ref.addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (snapshot.exists()) {
                            String dbName = snapshot.child("fullName").getValue(String.class);
                            String photoUri = snapshot.child("photoUri").getValue(String.class);
                            if (dbName != null) {
                                userNameText.setText(dbName);
                                userInitials.setText(getInitials(dbName));
                                updateGreeting(dbName, null);
                            }
                            loadProfilePhoto(photoUri);
                        }
                    }
                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {}
                });
            }
            
            // Load profile photo if stored
            DatabaseReference userRef = FirebaseDatabase.getInstance().getReference("users").child(user.getUid());
            userRef.child("photoUri").addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    String photoUri = snapshot.getValue(String.class);
                    loadProfilePhoto(photoUri);
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) { }
            });

            LocalDataManager manager = LocalDataManager.getInstance(this);
            manager.syncWorkProgramsFromFirebase(user.getUid());
            manager.syncCalculationsFromFirebase(user.getUid());
            manager.syncDailyExpensesFromFirebase(user.getUid());
            manager.syncDetectionActionsFromFirebase(user.getUid());
            manager.syncDetectionHistoryFromFirebase(this, user.getUid());
            manager.syncSettingsToLocal(this, user.getUid());
            WeatherDataCollector.updateWeatherForAllActivePrograms(this);
            maybeStartTutorial();
            
            expensesBarChart = findViewById(R.id.expensesBarChart);
            expensesOverviewExpand = findViewById(R.id.expensesOverviewExpand);
            expensesOverviewHint = findViewById(R.id.expensesOverviewHint);
            expensesOverviewSelected = findViewById(R.id.expensesOverviewSelected);
            if (expensesOverviewExpand != null) {
                expensesOverviewExpand.setOnClickListener(v -> {
                    expensesOverviewExpanded = !expensesOverviewExpanded;
                    applyExpensesOverviewViewport();
                });
            }
            setupExpensesOverviewChart();
        }

        if (weatherCard != null) {
            weatherCard.setOnClickListener(v -> startActivity(new Intent(MainActivity.this, ForecastActivity.class)));
            weatherCard.setOnLongClickListener(v -> {
                PopupMenu popup = new PopupMenu(MainActivity.this, v);
                popup.getMenu().add("Manage Cities");
                popup.getMenu().add("Change Location");
                popup.setOnMenuItemClickListener(item -> {
                    if (item.getTitle().equals("Manage Cities")) {
                        startActivity(new Intent(MainActivity.this, CityManagementActivity.class));
                    } else {
                        openPhilippinesLocationPicker();
                    }
                    return true;
                });
                popup.show();
                return true;
            });
        }

        if (workprogramselectionCard != null) workprogramselectionCard.setOnClickListener(v -> navigateToWorkProgram());

        if (btnViewWorkprogram != null) btnViewWorkprogram.setOnClickListener(v -> navigateToWorkProgram());

        if (IPMCard != null) {
            IPMCard.setOnClickListener(v -> {
                Intent intent = new Intent(MainActivity.this, IPM.class);
                startActivity(intent);
            });
        }

        if (projectedIncomeCard != null) {
            projectedIncomeCard.setOnClickListener(v -> {
                Intent intent = new Intent(MainActivity.this, CostSelection.class);
                startActivity(intent);
            });
        }

        if (user == null) {
            NavigationHelper.openLoginClearingTask(this);
            return;
        }

        View mainView = findViewById(R.id.main);
        if (mainView != null) {
            ViewCompat.setOnApplyWindowInsetsListener(mainView, (v, insets) -> {
                Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
                return insets;
            });
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (fusedLocationClient != null) {
            requestWeather();
        }
        updateMonitoringUI();
    }

    private void requestWeather() {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser != null) {
            FirebaseDatabase.getInstance().getReference("users")
                    .child(currentUser.getUid())
                    .child("locations")
                    .addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot snapshot) {
                            UserLocation defaultLocation = null;
                            for (DataSnapshot child : snapshot.getChildren()) {
                                UserLocation location = child.getValue(UserLocation.class);
                                if (location != null && location.isDefault) {
                                    // If this is an auto-detected emulator location (Mountain View, CA or emulator coordinates), clean it up
                                    if ((location.city != null && location.city.contains("Mountain View"))
                                            || (Math.abs(location.lat - 37.422) < 0.1 && Math.abs(location.lon - (-122.084)) < 0.1)) {
                                        child.getRef().removeValue();
                                        continue;
                                    }
                                    location.id = child.getKey();
                                    defaultLocation = location;
                                    break;
                                }
                            }

                            if (defaultLocation != null) {
                                applyWeatherLocation(
                                        defaultLocation.lat,
                                        defaultLocation.lon,
                                        defaultLocation.getFullLabel()
                                );
                            } else {
                                checkAndApplyUserAddress(currentUser.getUid());
                            }
                        }

                        @Override
                        public void onCancelled(@NonNull DatabaseError error) {
                            requestDeviceLocation(false);
                        }
                    });
            return;
        }

        requestDeviceLocation(false);
    }

    private void checkAndApplyUserAddress(String uid) {
        DatabaseReference userRef = FirebaseDatabase.getInstance().getReference("users").child(uid);
        userRef.child("address").addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                String address = snapshot.getValue(String.class);
                if (address != null && !address.trim().isEmpty()) {
                    String[] parts = address.split(", ");
                    String brgy = parts.length >= 3 ? parts[0].trim() : "";
                    String city = parts.length >= 2 ? parts[1].trim() : (parts.length == 1 ? parts[0].trim() : "");
                    String province = parts.length >= 3 ? parts[2].trim() : (parts.length == 2 ? parts[1].trim() : "");

                    double[] coords = PhilippineLocations.getCoordinatesForCity(city, province);
                    double lat = coords[0];
                    double lon = coords[1];

                    String locId = userRef.child("locations").push().getKey();
                    if (locId != null) {
                        UserLocation newLoc = new UserLocation(locId, province, city, brgy, lat, lon, true);
                        userRef.child("locations").child(locId).setValue(newLoc);
                    }

                    applyWeatherLocation(lat, lon, address);
                } else {
                    requestDeviceLocation(false);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                requestDeviceLocation(false);
            }
        });
    }

    private void requestDeviceLocation(boolean saveAsDefault) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOCATION);
            return;
        }

        fusedLocationClient.getLastLocation().addOnSuccessListener(location -> {
            if (location != null) {
                resolveAndApplyDeviceLocation(location, false);
            } else {
                requestCurrentDeviceLocation(false);
            }
        }).addOnFailureListener(e -> {
            requestCurrentDeviceLocation(false);
        });
    }

    private void requestCurrentDeviceLocation(boolean saveAsDefault) {
        try {
            fusedLocationClient.getCurrentLocation(
                    Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                    new CancellationTokenSource().getToken()
            ).addOnSuccessListener(location -> {
                if (location != null) {
                    resolveAndApplyDeviceLocation(location, false);
                } else {
                    showFallbackWeather();
                }
            }).addOnFailureListener(e -> showFallbackWeather());
        } catch (SecurityException e) {
            Log.e(TAG, "Unable to request current device location", e);
            showFallbackWeather();
        }
    }

    private void resolveAndApplyDeviceLocation(Location location, boolean saveAsDefault) {
        new Thread(() -> {
            String locality = "";
            try {
                Geocoder geocoder = new Geocoder(MainActivity.this, Locale.getDefault());
                List<Address> addresses = geocoder.getFromLocation(
                        location.getLatitude(), location.getLongitude(), 1
                );
                if (addresses != null && !addresses.isEmpty()) {
                    Address address = addresses.get(0);
                    String city = address.getLocality();
                    String admin = address.getAdminArea();
                    String country = address.getCountryName();
                    StringBuilder label = new StringBuilder();
                    if (city != null && !city.isEmpty()) label.append(city);
                    if (admin != null && !admin.isEmpty()) {
                        label.append(label.length() > 0 ? ", " : "").append(admin);
                    }
                    if (country != null && !country.isEmpty()) {
                        label.append(label.length() > 0 ? ", " : "").append(country);
                    }
                    locality = label.toString();
                }
            } catch (Exception e) {
                Log.w(TAG, "Unable to resolve device location name", e);
            }

            String finalLocality = locality.isEmpty()
                    ? String.format(Locale.getDefault(), "%.3f, %.3f",
                    location.getLatitude(), location.getLongitude())
                    : locality;

            // Never automatically save device GPS as the default farm location in database
            applyWeatherLocation(location.getLatitude(), location.getLongitude(), finalLocality);
        }).start();
    }

    private void applyWeatherLocation(double lat, double lon, String name) {
        SharedPreferences wp = getSharedPreferences(WEATHER_PREF, MODE_PRIVATE);
        wp.edit()
                .putLong(KEY_LAT, Double.doubleToLongBits(lat))
                .putLong(KEY_LON, Double.doubleToLongBits(lon))
                .putString(KEY_NAME, name)
                .apply();

        Location location = new Location("weather");
        location.setLatitude(lat);
        location.setLongitude(lon);
        if (weatherLocation != null && name != null && !name.isEmpty()) {
            weatherLocation.setText(name);
        }
        fetchAndDisplayWeather(location, name);
    }

    private void showFallbackWeather() {
        SharedPreferences wp = getSharedPreferences(WEATHER_PREF, MODE_PRIVATE);
        if (wp.contains(KEY_LAT) && wp.contains(KEY_LON)) {
            double lat = Double.longBitsToDouble(wp.getLong(KEY_LAT, Double.doubleToLongBits(0)));
            double lon = Double.longBitsToDouble(wp.getLong(KEY_LON, Double.doubleToLongBits(0)));
            applyWeatherLocation(lat, lon, wp.getString(KEY_NAME, ""));
            return;
        }

        Location fallback = new Location("fallback");
        fallback.setLatitude(14.5995);
        fallback.setLongitude(120.9842);
        fetchAndDisplayWeather(fallback, "Manila, Philippines");
    }

    private void fetchAndDisplayWeather(Location location, String savedName) {
        final double lat = location.getLatitude();
        final double lon = location.getLongitude();

        if (savedName != null && !savedName.isEmpty()) {
            new Thread(() -> {
                fetchWeatherFromOpenMeteo(lat, lon, savedName);
            }).start();
            return;
        }

        new Thread(() -> {
            String locality = "";
            try {
                Geocoder geocoder = new Geocoder(MainActivity.this, Locale.getDefault());
                List<Address> addresses = geocoder.getFromLocation(lat, lon, 1);
                if (addresses != null && !addresses.isEmpty()) {
                    Address a = addresses.get(0);
                    String city = a.getLocality();
                    String admin = a.getAdminArea();
                    String country = a.getCountryName();
                    StringBuilder sb = new StringBuilder();
                    if (city != null && !city.isEmpty()) sb.append(city);
                    if (admin != null && !admin.isEmpty()) sb.append(sb.length() > 0 ? ", " : "").append(admin);
                    if (country != null && !country.isEmpty()) sb.append(sb.length() > 0 ? ", " : "").append(country);
                    locality = sb.toString();
                }
            } catch (Exception ignored) {}

            String finalLocality = locality;
            fetchWeatherFromOpenMeteo(lat, lon, finalLocality);
        }).start();
    }

    private void fetchWeatherFromOpenMeteo(double lat, double lon, String locality) {
        Log.d("WeatherDebug", "Fetching lat=" + lat + " lon=" + lon + " name=" + locality);
        try {
            OpenMeteoClient.Result w = OpenMeteoClient.fetch(lat, lon);
            OpenMeteoClient.Day today = w.days.get(0);

            boolean useF = SettingsPreferences.getWeatherUnit(MainActivity.this)
                    .equals(SettingsPreferences.WEATHER_UNIT_FAHRENHEIT);
            String unit = useF ? "°F" : "°C";

            double now = useF ? w.nowTemp * 9.0 / 5.0 + 32.0 : w.nowTemp;
            int mx = (int) Math.round(useF ? today.tMax * 9.0 / 5.0 + 32.0 : today.tMax);
            int mn = (int) Math.round(useF ? today.tMin * 9.0 / 5.0 + 32.0 : today.tMin);

            String tempText = Double.isNaN(now) ? "--" : Math.round(now) + unit;
            String subText = w.nowCondition + " (" + mn + "°/" + mx + "°) · Rain " + today.rainProbMax + "%";
            int icon = selectIconForCode(w.nowIconCode);

            runOnUiThread(() -> {
                if (weatherCondition != null) weatherCondition.setText(subText);
                if (weatherTemp != null) weatherTemp.setText(tempText);
                if (weatherLocation != null) {
                    weatherLocation.setText(locality == null || locality.isEmpty() ? (lat + ", " + lon) : locality);
                    weatherLocation.setSelected(true);
                }
                if (weatherIcon != null) weatherIcon.setImageResource(icon);
                updateGreeting(null, w.nowCondition);
            });
        } catch (Exception e) {
            Log.e(TAG, "Weather fetch failed", e);
            runOnUiThread(() -> {
                if (weatherCondition != null) weatherCondition.setText("Weather unavailable");
                if (weatherTemp != null) weatherTemp.setText("--");
                updateGreeting(null, null);
            });
        }
    }

    private void updateGreeting(String nameOverride, String weatherConditionText) {
        if (greetingText == null) {
            return;
        }

        String name = nameOverride;
        if (name == null || name.isEmpty()) {
            TextView userNameView = findViewById(R.id.userName);
            if (userNameView != null) {
                CharSequence current = userNameView.getText();
                if (current != null) {
                    name = current.toString();
                }
            }
        }
        if (name == null || name.isEmpty()) {
            name = "farmer";
        }

        int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        String timePart;
        if (hour < 12) {
            timePart = "Good morning,";
        } else if (hour < 18) {
            timePart = "Good afternoon,";
        } else {
            timePart = "Good evening,";
        }

        greetingText.setText(timePart + " " + name);
    }

    private void openPhilippinesLocationPicker() {
        showStructuredLocationDialog();
    }

    private void showStructuredLocationDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this, R.style.CustomAlertDialog);
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_location_picker, null);
        AlertDialog dialog = builder.setView(dialogView).create();

        AutoCompleteTextView provinceSpinner = dialogView.findViewById(R.id.provinceAutoComplete);
        AutoCompleteTextView citySpinner = dialogView.findViewById(R.id.cityAutoComplete);
        AutoCompleteTextView brgySpinner = dialogView.findViewById(R.id.brgyAutoComplete);
        
        com.google.android.material.textfield.TextInputLayout cityLayout = dialogView.findViewById(R.id.cityLayout);
        com.google.android.material.textfield.TextInputLayout brgyLayout = dialogView.findViewById(R.id.brgyLayout);
        
        android.widget.Button btnApply = dialogView.findViewById(R.id.btnApply);
        android.widget.Button btnCancel = dialogView.findViewById(R.id.btnCancel);

        // State variables
        final String[] provinceSelected = {""};
        final String[] citySelected = {""};
        final String[] brgySelected = {""};
        final int[] finalRegionIndex = {-1};

        // Populate Provinces
        List<String> allProvincesList = new ArrayList<>();
        for (int i = 0; i <= 17; i++) {
            String[] labels = getLabelsForRegion(i);
            for (String label : labels) {
                String[] parts = label.split(", ");
                if (parts.length > 1) {
                    if (!allProvincesList.contains(parts[1])) {
                        allProvincesList.add(parts[1]);
                    }
                }
            }
        }
        Collections.sort(allProvincesList);
        android.widget.ArrayAdapter<String> provinceAdapter = createThemedAdapter(allProvincesList);
        provinceSpinner.setAdapter(provinceAdapter);

        // Province Listener
        provinceSpinner.setOnItemClickListener((parent, view, position, id) -> {
            provinceSelected[0] = (String) parent.getItemAtPosition(position);
            citySelected[0] = "";
            brgySelected[0] = "";
            
            citySpinner.setText("");
            brgySpinner.setText("");
            cityLayout.setEnabled(true);
            brgyLayout.setEnabled(false);
            btnApply.setEnabled(false);

            // Find cities for this province
            List<String> citiesInProvince = new ArrayList<>();
            for (int i = 0; i <= 17; i++) {
                String[] labels = getLabelsForRegion(i);
                for (String label : labels) {
                    if (label.endsWith(", " + provinceSelected[0])) {
                        citiesInProvince.add(label.substring(0, label.lastIndexOf(", ")));
                        finalRegionIndex[0] = i; // Store region for coordinate lookup
                    }
                }
            }
            Collections.sort(citiesInProvince);
            android.widget.ArrayAdapter<String> cityAdapter = createThemedAdapter(citiesInProvince);
            citySpinner.setAdapter(cityAdapter);
        });

        // City Listener
        citySpinner.setOnItemClickListener((parent, view, position, id) -> {
            citySelected[0] = (String) parent.getItemAtPosition(position);
            brgySelected[0] = "";
            brgySpinner.setText("");
            brgyLayout.setEnabled(true);
            btnApply.setEnabled(false);

            // Populate mock Barangays
            String[] barangays = getBarangays(citySelected[0]);
            android.widget.ArrayAdapter<String> brgyAdapter = createThemedAdapter(java.util.Arrays.asList(barangays));
            brgySpinner.setAdapter(brgyAdapter);
        });

        // Barangay Listener
        brgySpinner.setOnItemClickListener((parent, view, position, id) -> {
            brgySelected[0] = (String) parent.getItemAtPosition(position);
            btnApply.setEnabled(true);
        });

        btnApply.setOnClickListener(v -> {
            String fullLocation = brgySelected[0] + ", " + citySelected[0] + ", " + provinceSelected[0];
            
            // Calculate coordinates
            double[] coords = PhilippineLocations.getCoordinatesForCity(citySelected[0], provinceSelected[0]);
            double lat = coords[0];
            double lon = coords[1];

            // Save to Firebase for persistence
            if (user != null) {
                FirebaseDatabase.getInstance().getReference("users").child(user.getUid()).child("address").setValue(fullLocation);
                String locId = FirebaseDatabase.getInstance().getReference().push().getKey();
                if (locId != null) {
                    UserLocation newLoc = new UserLocation(locId, provinceSelected[0], citySelected[0], brgySelected[0], lat, lon, true);
                    FirebaseDatabase.getInstance().getReference("users").child(user.getUid()).child("locations").child(locId).setValue(newLoc);
                    // Set others to not default
                    FirebaseDatabase.getInstance().getReference("users").child(user.getUid()).child("locations").addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot snapshot) {
                            for (DataSnapshot ds : snapshot.getChildren()) {
                                String key = ds.getKey();
                                if (key != null && !key.equals(locId)) {
                                    ds.getRef().child("isDefault").setValue(false);
                                }
                            }
                        }
                        @Override public void onCancelled(@NonNull DatabaseError error) {}
                    });
                }
            }

            saveAndApplyLocation(lat, lon, fullLocation);
            dialog.dismiss();
        });

        btnCancel.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private android.widget.ArrayAdapter<String> createThemedAdapter(List<String> options) {
        return new android.widget.ArrayAdapter<String>(this, android.R.layout.simple_dropdown_item_1line, options) {
            @Override
            public View getView(int position, View convertView, android.view.ViewGroup parent) {
                View view = super.getView(position, convertView, parent);
                TextView textView = view.findViewById(android.R.id.text1);
                if (textView != null) textView.setTextColor(ContextCompat.getColor(getContext(), R.color.text));
                view.setBackgroundColor(ContextCompat.getColor(getContext(), R.color.surface));
                return view;
            }

            @Override
            public View getDropDownView(int position, View convertView, android.view.ViewGroup parent) {
                View view = super.getDropDownView(position, convertView, parent);
                TextView textView = view.findViewById(android.R.id.text1);
                if (textView != null) textView.setTextColor(ContextCompat.getColor(getContext(), R.color.text));
                view.setBackgroundColor(ContextCompat.getColor(getContext(), R.color.surface));
                return view;
            }
        };
    }

    private String[] getMockBarangays(String city) {
        return new String[]{"Poblacion", "San Jose", "Santa Maria", "San Pedro", "Santo Niño", "San Juan", "Santa Cruz", "San Roque", "Maligaya", "Bagong Pag-asa"};
    }

    private String[] getBarangays(String city) {
        String[] barangays = QuezonBarangays.getBarangays(city);
        return barangays != null ? barangays : getMockBarangays(city);
    }

    private String[] getLabelsForRegion(int index) {
        switch (index) {
            case 0: return PhilippineLocations.getRegion1Labels();
            case 1: return PhilippineLocations.getRegion2Labels();
            case 2: return PhilippineLocations.getRegion3Labels();
            case 3: return PhilippineLocations.getRegion4Labels();
            case 4: return PhilippineLocations.getRegion4BLabels();
            case 5: return PhilippineLocations.getRegion5Labels();
            case 6: return PhilippineLocations.getRegion6Labels();
            case 7: return PhilippineLocations.getRegion7Labels();
            case 8: return PhilippineLocations.getRegion8Labels();
            case 9: return PhilippineLocations.getRegion9Labels();
            case 10: return PhilippineLocations.getRegion10Labels();
            case 11: return PhilippineLocations.getRegion11Labels();
            case 12: return PhilippineLocations.getRegion12Labels();
            case 13: return PhilippineLocations.getRegion13Labels();
            case 14: return PhilippineLocations.getRegion14Labels();
            case 15: return PhilippineLocations.getRegion15Labels();
            case 16: return PhilippineLocations.getRegion16Labels();
            default: return PhilippineLocations.getRegion17Labels();
        }
    }

    private void saveAndApplyLocation(double lat, double lon, String fullLabel) {
        SharedPreferences wp = getSharedPreferences(WEATHER_PREF, MODE_PRIVATE);
        wp.edit()
                .putLong(KEY_LAT, Double.doubleToLongBits(lat))
                .putLong(KEY_LON, Double.doubleToLongBits(lon))
                .putString(KEY_NAME, fullLabel)
                .apply();
        if (weatherLocation != null) weatherLocation.setText(fullLabel);
        Location loc = new Location("");
        loc.setLatitude(lat);
        loc.setLongitude(lon);
        fetchAndDisplayWeather(loc, fullLabel);
    }

    private void loadProfilePhoto(String photoUri) {
        if (userAvatarImage == null || userInitials == null) {
            return;
        }

        if (photoUri == null || photoUri.trim().isEmpty()) {
            userAvatarImage.setImageResource(R.drawable.ic_person);
            userAvatarImage.setVisibility(View.VISIBLE);
            userInitials.setVisibility(View.VISIBLE);
            return;
        }

        try {
            android.net.Uri uri = android.net.Uri.parse(photoUri);
            try (java.io.InputStream inputStream = getContentResolver().openInputStream(uri)) {
                if (inputStream != null) {
                    userAvatarImage.setImageBitmap(android.graphics.BitmapFactory.decodeStream(inputStream));
                    userInitials.setVisibility(View.GONE);
                    userAvatarImage.setVisibility(View.VISIBLE);
                    return;
                }
            }
        } catch (Exception ignored) {
        }

        userAvatarImage.setImageResource(R.drawable.ic_person);
        userAvatarImage.setVisibility(View.VISIBLE);
        userInitials.setVisibility(View.VISIBLE);
    }

    private void maybeStartTutorial() {
        if (user == null) {
            return;
        }

        boolean forceStart = getIntent() != null
                && getIntent().getBooleanExtra(HomeSpotlightTutorial.EXTRA_START_TUTORIAL, false);
        if (forceStart && getIntent() != null) {
            getIntent().removeExtra(HomeSpotlightTutorial.EXTRA_START_TUTORIAL);
            tutorialRequested = false;
        }

        if (tutorialRequested) {
            return;
        }

        boolean shouldShow = forceStart || TutorialManager.shouldShowTutorial(this, user.getUid());
        if (!shouldShow) {
            return;
        }

        tutorialRequested = true;
        // Consume first-open eligibility before the delay so leaving Home early
        // does not cause the tour to reappear on every later open.
        if (!forceStart) {
            TutorialManager.markTutorialCompleted(this, user.getUid());
        }
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (!isFinishing() && !isDestroyed()) {
                TutorialManager.startTutorial(this, user.getUid());
            }
        }, forceStart ? 400 : 900);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.getBooleanExtra(HomeSpotlightTutorial.EXTRA_START_TUTORIAL, false)) {
            tutorialRequested = false;
            maybeStartTutorial();
        }
    }

    private double[] getLatsForRegion(int index) {
        switch (index) {
            case 0: return PhilippineLocations.getRegion1Lats();
            case 1: return PhilippineLocations.getRegion2Lats();
            case 2: return PhilippineLocations.getRegion3Lats();
            case 3: return PhilippineLocations.getRegion4Lats();
            case 4: return PhilippineLocations.getRegion4BLats();
            case 5: return PhilippineLocations.getRegion5Lats();
            case 6: return PhilippineLocations.getRegion6Lats();
            case 7: return PhilippineLocations.getRegion7Lats();
            case 8: return PhilippineLocations.getRegion8Lats();
            case 9: return PhilippineLocations.getRegion9Lats();
            case 10: return PhilippineLocations.getRegion10Lats();
            case 11: return PhilippineLocations.getRegion11Lats();
            case 12: return PhilippineLocations.getRegion12Lats();
            case 13: return PhilippineLocations.getRegion13Lats();
            case 14: return PhilippineLocations.getRegion14Lats();
            case 15: return PhilippineLocations.getRegion15Lats();
            case 16: return PhilippineLocations.getRegion16Lats();
            default: return PhilippineLocations.getRegion17Lats();
        }
    }

    private double[] getLonsForRegion(int index) {
        switch (index) {
            case 0: return PhilippineLocations.getRegion1Lons();
            case 1: return PhilippineLocations.getRegion2Lons();
            case 2: return PhilippineLocations.getRegion3Lons();
            case 3: return PhilippineLocations.getRegion4Lons();
            case 4: return PhilippineLocations.getRegion4BLons();
            case 5: return PhilippineLocations.getRegion5Lons();
            case 6: return PhilippineLocations.getRegion6Lons();
            case 7: return PhilippineLocations.getRegion7Lons();
            case 8: return PhilippineLocations.getRegion8Lons();
            case 9: return PhilippineLocations.getRegion9Lons();
            case 10: return PhilippineLocations.getRegion10Lons();
            case 11: return PhilippineLocations.getRegion11Lons();
            case 12: return PhilippineLocations.getRegion12Lons();
            case 13: return PhilippineLocations.getRegion13Lons();
            case 14: return PhilippineLocations.getRegion14Lons();
            case 15: return PhilippineLocations.getRegion15Lons();
            case 16: return PhilippineLocations.getRegion16Lons();
            default: return PhilippineLocations.getRegion17Lons();
        }
    }

    private int selectIconForCode(int code) {
        if (code == 0) return R.drawable.ic_weather_clear;
        if (code == 1 || code == 2) return R.drawable.ic_weather_partly_cloudy;
        if (code == 3) return R.drawable.ic_weather_overcast;
        if (code >= 45 && code <= 48) return R.drawable.ic_weather_fog;
        if (code >= 51 && code <= 57) return R.drawable.ic_weather_drizzle;
        if (code >= 61 && code <= 67) return R.drawable.ic_weather_rain;
        if (code >= 71 && code <= 77) return R.drawable.ic_weather_overcast;
        if (code >= 80 && code <= 82) return R.drawable.ic_weather_rain_showers;
        if (code >= 85 && code <= 86) return R.drawable.ic_weather_overcast;
        if (code >= 95) return R.drawable.ic_weather_thunderstorm;
        return R.drawable.ic_weather_clear;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LOCATION) {
            boolean granted = false;
            if (grantResults.length > 0) {
                for (int r : grantResults) { if (r == PackageManager.PERMISSION_GRANTED) { granted = true; break; } }
            }
            if (granted) {
                requestWeather();
            } else {
                Location fallback = new Location("");
                fallback.setLatitude(14.5995);
                fallback.setLongitude(120.9842);
                fetchAndDisplayWeather(fallback, "Manila, Philippines");
            }
        }
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser != null) {
            LocalDataManager manager = LocalDataManager.getInstance(this);
            manager.syncSettingsToLocal(this, currentUser.getUid());
        }
    }

    private void setupExpensesOverviewChart() {
        if (expensesBarChart == null || user == null) return;

        expensesBarChart.setNoDataText("Loading expense data...");
        expensesBarChart.setNoDataTextColor(ContextCompat.getColor(this, R.color.muted));

        DatabaseReference programsRef = FirebaseDatabase.getInstance()
                .getReference("users")
                .child(user.getUid())
                .child("workPrograms");

        programsRef.addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                // Collect every work program first so WP # matches list order.
                List<ProgramExpenseRow> allPrograms = new ArrayList<>();

                for (DataSnapshot programSnapshot : snapshot.getChildren()) {
                    String programId = programSnapshot.getKey();
                    if (programId == null || programId.isEmpty()) continue;

                    String cultivar = programSnapshot.child("cultivarName").getValue(String.class);
                    if (cultivar == null) cultivar = programSnapshot.child("cultivar").getValue(String.class);
                    if (cultivar == null || cultivar.trim().isEmpty()) cultivar = "Unknown";

                    String startingDate = programSnapshot.child("startingDate").getValue(String.class);
                    if (startingDate == null) startingDate = "";

                    double programDailyTotal = 0;
                    DataSnapshot dailyExpensesSnapshot = programSnapshot.child("dailyExpenses");
                    if (dailyExpensesSnapshot.exists()) {
                        for (DataSnapshot dateSnapshot : dailyExpensesSnapshot.getChildren()) {
                            programDailyTotal += sumCategoryCosts(dateSnapshot.child("labor"));
                            programDailyTotal += sumCategoryCosts(dateSnapshot.child("material"));
                            programDailyTotal += sumCategoryCosts(dateSnapshot.child("equipment"));
                            programDailyTotal += sumCategoryCosts(dateSnapshot.child("miscellaneous"));
                        }
                    }

                    allPrograms.add(new ProgramExpenseRow(
                            programId, cultivar.trim(), startingDate, programDailyTotal, 0));
                }

                // Stable work-program numbering: oldest start date first, then id.
                java.util.Collections.sort(allPrograms, (a, b) -> {
                    int byDate = a.startingDate.compareTo(b.startingDate);
                    if (byDate != 0) return byDate;
                    return a.programId.compareTo(b.programId);
                });

                // Only work programs with saved daily expenses appear in the overview.
                List<ProgramExpenseRow> programRows = new ArrayList<>();
                for (int i = 0; i < allPrograms.size(); i++) {
                    ProgramExpenseRow row = allPrograms.get(i);
                    if (row.total <= 0d) continue;
                    programRows.add(new ProgramExpenseRow(
                            row.programId, row.cultivar, row.startingDate, row.total, i + 1));
                }

                if (programRows.isEmpty()) {
                    expensesOverviewBarCount = 0;
                    expensesOverviewExpanded = false;
                    expensesOverviewLabels = new ArrayList<>();
                    if (expensesOverviewExpand != null) expensesOverviewExpand.setVisibility(View.GONE);
                    if (expensesOverviewHint != null) expensesOverviewHint.setVisibility(View.GONE);
                    if (expensesOverviewSelected != null) {
                        expensesOverviewSelected.setText("No daily expenses logged yet");
                    }
                    expensesBarChart.clear();
                    expensesBarChart.setData(null);
                    expensesBarChart.setNoDataText("No daily expenses logged yet");
                    expensesBarChart.invalidate();
                    applyExpensesOverviewViewport();
                    return;
                }

                renderExpensesBarChart(programRows);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    private double sumCategoryCosts(DataSnapshot snapshot) {
        double total = 0;
        for (DataSnapshot item : snapshot.getChildren()) {
            Double cost = item.child("totalCost").getValue(Double.class);
            if (cost == null) cost = item.child("cost").getValue(Double.class);
            if (cost != null) total += cost;
        }
        return total;
    }

    private void renderExpensesBarChart(List<ProgramExpenseRow> programRows) {
        if (expensesBarChart == null) return;

        List<String> labels = new ArrayList<>();
        List<Float> values = new ArrayList<>();
        float maxValue = 0f;
        for (ProgramExpenseRow row : programRows) {
            float value = (float) row.total;
            // Category label: Workprogram # (cultivar)
            labels.add("WP " + row.number + " (" + row.cultivar + ")");
            values.add(value);
            if (value > maxValue) maxValue = value;
        }

        if (labels.isEmpty()) {
            expensesOverviewBarCount = 0;
            expensesOverviewExpanded = false;
            expensesOverviewLabels = new ArrayList<>();
            if (expensesOverviewExpand != null) expensesOverviewExpand.setVisibility(View.GONE);
            if (expensesOverviewHint != null) expensesOverviewHint.setVisibility(View.GONE);
            if (expensesOverviewSelected != null) {
                expensesOverviewSelected.setText("No daily expenses logged yet");
            }
            expensesBarChart.clear();
            expensesBarChart.setData(null);
            expensesBarChart.setNoDataText("No daily expenses logged yet");
            expensesBarChart.invalidate();
            applyExpensesOverviewViewport();
            return;
        }

        // HorizontalBarChart places x=0 at the bottom; reverse so WP 1 is on top.
        java.util.Collections.reverse(labels);
        java.util.Collections.reverse(values);
        expensesOverviewLabels = new ArrayList<>(labels);

        List<com.github.mikephil.charting.data.BarEntry> entries = new ArrayList<>();
        for (int i = 0; i < values.size(); i++) {
            entries.add(new com.github.mikephil.charting.data.BarEntry(i, values.get(i)));
        }

        com.github.mikephil.charting.data.BarDataSet dataSet =
                new com.github.mikephil.charting.data.BarDataSet(entries, "Total Expenses (₱)");
        dataSet.setColor(ContextCompat.getColor(this, R.color.sidebar_dark_green));
        dataSet.setHighLightColor(ContextCompat.getColor(this, R.color.tomato_red));
        dataSet.setHighLightAlpha(180);
        dataSet.setDrawValues(false);

        com.github.mikephil.charting.data.BarData barData =
                new com.github.mikephil.charting.data.BarData(dataSet);
        // Compact bars so WP rows stay tight and labels stay readable.
        barData.setBarWidth(0.32f);
        expensesBarChart.setData(barData);

        expensesBarChart.getDescription().setEnabled(false);
        expensesBarChart.getLegend().setEnabled(false);
        expensesBarChart.setDrawGridBackground(false);
        expensesBarChart.setFitBars(true);
        expensesBarChart.setTouchEnabled(true);
        expensesBarChart.setScaleEnabled(false);
        expensesBarChart.setPinchZoom(false);
        expensesBarChart.setDoubleTapToZoomEnabled(false);
        expensesBarChart.setHighlightPerTapEnabled(true);
        // Let users drag bars vertically inside the chart without the Home ScrollView stealing the gesture.
        expensesBarChart.setOnTouchListener((v, event) -> {
            v.getParent().requestDisallowInterceptTouchEvent(true);
            int action = event.getActionMasked();
            if (action == android.view.MotionEvent.ACTION_UP
                    || action == android.view.MotionEvent.ACTION_CANCEL) {
                v.getParent().requestDisallowInterceptTouchEvent(false);
            }
            return false;
        });
        expensesBarChart.setOnChartValueSelectedListener(
                new com.github.mikephil.charting.listener.OnChartValueSelectedListener() {
                    @Override
                    public void onValueSelected(com.github.mikephil.charting.data.Entry e,
                                                com.github.mikephil.charting.highlight.Highlight h) {
                        if (e == null || expensesOverviewSelected == null) return;
                        int index = Math.round(e.getX());
                        String label = (index >= 0 && index < expensesOverviewLabels.size())
                                ? expensesOverviewLabels.get(index)
                                : "Work program";
                        expensesOverviewSelected.setText(
                                label + ": " + formatExactPeso(e.getY()));
                    }

                    @Override
                    public void onNothingSelected() {
                        if (expensesOverviewSelected != null) {
                            expensesOverviewSelected.setText("Tap a bar to see the exact amount");
                        }
                    }
                });
        if (expensesOverviewSelected != null) {
            expensesOverviewSelected.setText("Tap a bar to see the exact amount");
        }
        // Stretch plot area; reserve space for WP labels (left) and ₱ scale (top).
        expensesBarChart.setMinOffset(0f);
        final float density = getResources().getDisplayMetrics().density;
        final float leftPad = Math.max(104f, longestLabelWidthDp(labels) + 18f) * density;
        final float topPad = 40f * density;
        final float sidePad = 8f * density;
        expensesBarChart.setViewPortOffsets(leftPad, topPad, sidePad, 10f * density);

        expensesOverviewBarCount = labels.size();
        applyExpensesOverviewViewport();

        XAxis xAxis = expensesBarChart.getXAxis();
        xAxis.setEnabled(true);
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM); // left side on HorizontalBarChart
        xAxis.setDrawGridLines(false);
        xAxis.setDrawAxisLine(false);
        xAxis.setGranularity(1f);
        xAxis.setGranularityEnabled(true);
        xAxis.setLabelCount(labels.size(), false);
        xAxis.setAxisMinimum(-0.5f);
        xAxis.setAxisMaximum(labels.size() - 0.5f);
        xAxis.setValueFormatter(new IndexAxisValueFormatter(labels));
        xAxis.setTextColor(ContextCompat.getColor(this, R.color.text));
        xAxis.setTextSize(10f);
        xAxis.setXOffset(2f);
        xAxis.setCenterAxisLabels(false);

        // On HorizontalBarChart: axisLeft = TOP value scale (always visible while bars scroll).
        expensesBarChart.getAxisRight().setEnabled(false);

        YAxis valueAxis = expensesBarChart.getAxisLeft();
        valueAxis.setEnabled(true);
        valueAxis.setDrawGridLines(true);
        valueAxis.setGridColor(ContextCompat.getColor(this, R.color.border));
        valueAxis.setTextColor(ContextCompat.getColor(this, R.color.muted));
        valueAxis.setTextSize(10f);
        valueAxis.setAxisMinimum(0f);
        float axisMax = nicePesoAxisMax(Math.max(maxValue * 1.05f, maxValue + 1f));
        valueAxis.setAxisMaximum(axisMax);
        valueAxis.setLabelCount(4, true);
        valueAxis.setPosition(YAxis.YAxisLabelPosition.OUTSIDE_CHART);
        valueAxis.setXOffset(2f);
        // Pull ₱ labels slightly into the top pad so they are not clipped.
        valueAxis.setYOffset(4f);
        valueAxis.setValueFormatter(new com.github.mikephil.charting.formatter.ValueFormatter() {
            @Override
            public String getFormattedValue(float value) {
                if (value >= 1000f) {
                    float thousands = value / 1000f;
                    if (Math.abs(thousands - Math.round(thousands)) < 0.05f) {
                        return "₱" + Math.round(thousands) + "k";
                    }
                    return String.format(Locale.getDefault(), "₱%.1fk", thousands);
                }
                return "₱" + Math.round(value);
            }
        });

        // Re-apply offsets + visible range after layout height changes.
        expensesBarChart.post(() -> {
            expensesBarChart.setMinOffset(0f);
            expensesBarChart.setViewPortOffsets(leftPad, topPad, sidePad, 8f * density);
            applyExpensesOverviewScrollWindow();
            expensesBarChart.invalidate();
        });

        expensesBarChart.animateY(800, Easing.EaseOutQuart);
        expensesBarChart.notifyDataSetChanged();
        expensesBarChart.invalidate();
    }

    /** Approximate dp width for the longest WP label so left gutter stays readable. */
    private static float longestLabelWidthDp(List<String> labels) {
        int longest = 0;
        for (String label : labels) {
            if (label != null && label.length() > longest) longest = label.length();
        }
        // ~6.6dp per character at 10sp + cushion so labels are not clipped.
        return Math.min(160f, Math.max(88f, longest * 6.6f));
    }

    private static String formatExactPeso(float amount) {
        if (Math.abs(amount - Math.round(amount)) < 0.005f) {
            return String.format(Locale.getDefault(), "₱%,d", Math.round(amount));
        }
        return String.format(Locale.getDefault(), "₱%,.2f", amount);
    }

    /** Round the value axis up to a readable peso scale (1 / 2 / 5 × 10^n). */
    private static float nicePesoAxisMax(float rawMax) {
        if (rawMax <= 0f) return 100f;
        double exp = Math.floor(Math.log10(rawMax));
        double base = Math.pow(10, exp);
        double fraction = rawMax / base;
        double nice;
        if (fraction <= 1d) nice = 1d;
        else if (fraction <= 2d) nice = 2d;
        else if (fraction <= 5d) nice = 5d;
        else nice = 10d;
        return (float) (nice * base);
    }

    /**
     * Sets chart card height (collapsed/expanded) and configures drag-scroll
     * so the ₱ axis stays pinned while bars move.
     */
    private void applyExpensesOverviewViewport() {
        if (expensesBarChart == null) return;

        int dataBars = Math.max(0, expensesOverviewBarCount);
        float density = getResources().getDisplayMetrics().density;
        int visibleBars = expensesOverviewExpanded
                ? EXPENSES_VISIBLE_BARS_EXPANDED
                : EXPENSES_VISIBLE_BARS_COLLAPSED;
        int heightDp;
        if (expensesOverviewExpanded) {
            heightDp = EXPENSES_CHART_HEIGHT_EXPANDED_DP;
        } else if (dataBars > 0 && dataBars < EXPENSES_VISIBLE_BARS_COLLAPSED) {
            // Fewer programs: shrink chart so rows don't stretch across the full card.
            heightDp = Math.min(
                    EXPENSES_CHART_HEIGHT_COLLAPSED_DP,
                    EXPENSES_CHART_VERTICAL_PAD_DP + dataBars * EXPENSES_ROW_HEIGHT_DP);
        } else {
            heightDp = EXPENSES_CHART_HEIGHT_COLLAPSED_DP;
        }
        int heightPx = Math.round(heightDp * density);

        ViewGroup.LayoutParams chartLp = expensesBarChart.getLayoutParams();
        if (chartLp != null && chartLp.height != heightPx) {
            chartLp.height = heightPx;
            expensesBarChart.setLayoutParams(chartLp);
        }

        boolean needsScroll = dataBars > visibleBars;
        boolean canExpand = dataBars > EXPENSES_VISIBLE_BARS_COLLAPSED;
        if (expensesOverviewHint != null) {
            expensesOverviewHint.setVisibility(needsScroll || canExpand ? View.VISIBLE : View.GONE);
            if (needsScroll || canExpand) {
                expensesOverviewHint.setText(needsScroll
                        ? "Drag the chart up/down to see more work programs"
                        : "Expand to show more work programs at once");
            }
        }
        if (expensesOverviewExpand != null) {
            expensesOverviewExpand.setVisibility(canExpand ? View.VISIBLE : View.GONE);
            expensesOverviewExpand.setText(expensesOverviewExpanded ? "Collapse" : "Expand");
        }

        expensesBarChart.requestLayout();
        applyExpensesOverviewScrollWindow();
    }

    /** Limits how many bars fit on screen; extra bars are reachable by dragging. */
    private void applyExpensesOverviewScrollWindow() {
        if (expensesBarChart == null) return;
        int dataBars = Math.max(0, expensesOverviewBarCount);
        if (dataBars <= 0 || expensesBarChart.getData() == null) {
            expensesBarChart.setDragEnabled(false);
            return;
        }

        int visibleBars = expensesOverviewExpanded
                ? EXPENSES_VISIBLE_BARS_EXPANDED
                : EXPENSES_VISIBLE_BARS_COLLAPSED;
        if (dataBars > visibleBars) {
            expensesBarChart.setDragEnabled(true);
            expensesBarChart.setVisibleXRangeMaximum(visibleBars);
            expensesBarChart.setVisibleXRangeMinimum(Math.min(3, dataBars));
            // After reverse, highest index is at the top — start there.
            expensesBarChart.moveViewToX(Math.max(0, dataBars - visibleBars));
        } else {
            // Fit viewport to actual bars so 1 WP is not stuck in the bottom of 5 empty slots.
            expensesBarChart.setDragEnabled(false);
            float range = Math.max(1f, dataBars);
            expensesBarChart.setVisibleXRangeMaximum(range);
            expensesBarChart.setVisibleXRangeMinimum(range);
            expensesBarChart.moveViewToX(0f);
        }
    }

    /** One expenses-overview bar = one work program. */
    private static final class ProgramExpenseRow {
        final String programId;
        final String cultivar;
        final String startingDate;
        final double total;
        final int number;

        ProgramExpenseRow(String programId, String cultivar, String startingDate, double total, int number) {
            this.programId = programId;
            this.cultivar = cultivar;
            this.startingDate = startingDate != null ? startingDate : "";
            this.total = total;
            this.number = number;
        }
    }

    private String getInitials(String name) {
        if (name == null || name.isEmpty()) return "U";
        String[] parts = name.trim().split("\\s+");
        if (parts.length > 1) {
            return (Character.toUpperCase(parts[0].charAt(0)) + "" + Character.toUpperCase(parts[parts.length - 1].charAt(0)));
        }
        return String.valueOf(Character.toUpperCase(parts[0].charAt(0)));
    }

    private void navigateToWorkProgram() {
        if (user == null) return;

        // Prefer the currently selected "active program" from the Current Stage card.
        if (activeProgramId != null && !activeProgramId.isEmpty() && workProgramList != null && !workProgramList.isEmpty()) {
            WorkProgramEntity active = null;
            for (WorkProgramEntity wp : workProgramList) {
                if (wp != null && activeProgramId.equals(wp.id)) {
                    active = wp;
                    break;
                }
            }
            if (active != null) {
                Intent intent = new Intent(MainActivity.this, Workprogram.class);
                intent.putExtra("programId", active.id);
                intent.putExtra("cultivar", active.cultivarName);
                intent.putExtra("startDate", active.startingDate);
                startActivity(intent);
                return;
            }
        }

        // Fallback: open selection/creation.
        Intent intent = new Intent(MainActivity.this, WorkProgramSelection.class);
        startActivity(intent);
    }
    private void setupActiveProgramMonitoring() {
        if (user == null) return;
        DatabaseReference wpRef = FirebaseDatabase.getInstance().getReference("users").child(user.getUid()).child("workPrograms");
        wpRef.addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                workProgramList.clear();
                for (DataSnapshot ds : snapshot.getChildren()) {
                    com.android.tomatoapp.workprogram.data.WorkProgramEntity wp = ds.getValue(com.android.tomatoapp.workprogram.data.WorkProgramEntity.class);
                    if (wp != null) {
                        wp.id = ds.getKey();
                        Object completionRate = ds.child("completionRate").getValue();
                        if (completionRate instanceof Number) {
                            wp.completionRate = ((Number) completionRate).doubleValue();
                        }
                        // Ensure stopDate is present for dynamic Day X of Y (ended programs).
                        if ((wp.stopDate == null || wp.stopDate.isEmpty())
                                && ds.child("stopDate").getValue() != null) {
                            wp.stopDate = String.valueOf(ds.child("stopDate").getValue());
                        }
                        for (int i = 1; i <= 5; i++) {
                            Object phaseCompletion = ds.child("phase" + i + "Completion").getValue();
                            if (!(phaseCompletion instanceof Number)) continue;
                            double value = ((Number) phaseCompletion).doubleValue();
                            if (i == 1) wp.phase1Completion = value;
                            else if (i == 2) wp.phase2Completion = value;
                            else if (i == 3) wp.phase3Completion = value;
                            else if (i == 4) wp.phase4Completion = value;
                            else wp.phase5Completion = value;
                        }
                        Object currentPhase = ds.child("currentPhase").getValue();
                        if (currentPhase instanceof Number) {
                            currentPhases.put(wp.id, ((Number) currentPhase).intValue());
                        }
                        workProgramList.add(wp);
                    }
                }
                
                if (activeProgramId == null && !workProgramList.isEmpty()) {
                    activeProgramId = workProgramList.get(0).id;
                }
                updateMonitoringUI();
            }
            @Override public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    private void updateMonitoringUI() {
        if (activeProgramId == null || workProgramList.isEmpty()) {
            if (activeCultivarName != null) activeCultivarName.setText("No Active Program");
            if (activeStageName != null) activeStageName.setText("Start a work program to monitor progress");
            if (activeDayCount != null) activeDayCount.setText("Day -- of --");
            if (stageProgress != null) stageProgress.setProgress(0);
            return;
        }

        com.android.tomatoapp.workprogram.data.WorkProgramEntity activeWP = null;
        for (com.android.tomatoapp.workprogram.data.WorkProgramEntity wp : workProgramList) {
            if (wp.id.equals(activeProgramId)) {
                activeWP = wp;
                break;
            }
        }

        if (activeWP != null) {
            if (activeCultivarName != null) activeCultivarName.setText(activeWP.cultivarName);

            final com.android.tomatoapp.workprogram.data.WorkProgramEntity finalWP = activeWP;
            try {
                if (finalWP.startingDate != null && !finalWP.startingDate.isEmpty()) {
                    java.time.LocalDate today = AppClock.today(this);
                    // Display-only: actual start→stop when ended; cultivar maturity while ongoing.
                    int[] dayProgress = WorkProgramDataHelper.getDisplayDayProgress(finalWP, today);
                    if (activeDayCount != null) {
                        if (dayProgress[0] > 0 && dayProgress[1] > 0) {
                            activeDayCount.setText(String.format(Locale.getDefault(),
                                    "Day %d of %d", dayProgress[0], dayProgress[1]));
                        } else {
                            activeDayCount.setText("Day -- of --");
                        }
                    }
                    if (stageProgress != null) {
                        stageProgress.setProgress((int) Math.round(activeWP.completionRate));
                    }
                    if (activeStageName != null) {
                        int phase = Math.max(1, Math.min(5,
                                currentPhases.containsKey(finalWP.id)
                                        ? currentPhases.get(finalWP.id) : 1));
                        switch (phase) {
                            case 1:
                                activeStageName.setText("Land & Seed Preparation");
                                break;
                            case 2:
                                activeStageName.setText("Vegetative Stage");
                                break;
                            case 3:
                                activeStageName.setText("Flowering Stage");
                                break;
                            case 4:
                                activeStageName.setText("Fruiting Stage");
                                break;
                            case 5:
                            default:
                                activeStageName.setText("Maturity & Harvesting");
                                break;
                        }
                    }
                }
            } catch (Exception e) {
                if (activeStageName != null) activeStageName.setText("Stage tracking unavailable");
            }
        }
    }

    private void showProgramSelectionDialog() {
        if (workProgramList.isEmpty()) {
            Toast.makeText(this, "No work programs found", Toast.LENGTH_SHORT).show();
            return;
        }

        String[] programNames = new String[workProgramList.size()];
        for (int i = 0; i < workProgramList.size(); i++) {
            programNames[i] = workProgramList.get(i).cultivarName + " (" + workProgramList.get(i).startingDate + ")";
        }

        new AlertDialog.Builder(this)
                .setTitle("Switch Active Program")
                .setItems(programNames, (dialog, which) -> {
                    activeProgramId = workProgramList.get(which).id;
                    updateMonitoringUI();
                    Toast.makeText(this, "Switched to " + workProgramList.get(which).cultivarName, Toast.LENGTH_SHORT).show();
                })
                .show();
    }
}
