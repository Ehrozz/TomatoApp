package com.android.tomatoapp.financial.ui;



import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.android.tomatoapp.R;
import com.android.tomatoapp.core.network.LocalDataManager;
import com.android.tomatoapp.core.ui.BaseBottomNavActivity;
import com.android.tomatoapp.financial.data.DailyExpenseEntity;
import com.android.tomatoapp.financial.data.DailyExpenseMath;
import com.android.tomatoapp.settings.data.SettingsPreferences;
import com.android.tomatoapp.workprogram.ui.Workprogram;
import androidx.core.content.ContextCompat;

import org.json.JSONObject;

// Data Model Classes
class LaborItem {
    int numWorkers;
    double dailyWage;
    double totalCost;
    String notes;
    
    LaborItem() {
        numWorkers = 0;
        dailyWage = 0.0;
        totalCost = 0.0;
        notes = "";
    }
}

class MaterialItem {
    String materialName;
    double quantity;
    String quantityUnit;
    double unitCost;       // now means "Price" as typed by the user
    String priceUnit;      // "Total paid", "kg", "grams", "liters", "mL", "pieces", "pack", "sack", "bottle"
    double totalCost;
    boolean invalid;       // true when units can't be converted

    MaterialItem() {
        materialName = "";
        quantity = 0.0;
        quantityUnit = "";
        unitCost = 0.0;
        priceUnit = "Total paid";
        totalCost = 0.0;
        invalid = false;
    }
}

class EquipmentItem {
    String equipmentName;
    double usageValue; // Usage amount (number)
    String usageUnit; // Usage unit (minutes, hours)
    boolean isOwned; // Whether user owns the equipment
    double cost; // Rental cost per hour
    double totalCost; // Calculated: (usageValue converted to hours) × cost
    boolean isCostLocked; // Whether cost field should remain uneditable (if saved from Firebase)
    
    EquipmentItem() {
        equipmentName = "";
        usageValue = 0.0;
        usageUnit = "hours";
        isOwned = false;
        cost = 0.0;
        totalCost = 0.0;
        isCostLocked = false;
    }
}

class MiscellaneousItem {
    String expenseName;
    double cost;
    
    MiscellaneousItem() {
        expenseName = "";
        cost = 0.0;
    }
}

public class DailyExpensesActivity extends BaseBottomNavActivity {

    // Header views
    private TextView dateHeader;
    private TextView cultivarHeader;
    private TextView tvTotalExpenses;
    private TextView tvLaborTotal;
    private TextView tvMaterialTotal;
    private TextView tvEquipmentTotal;
    private TextView tvMiscTotal;

    // Buttons
    private MaterialButton btnEdit;
    private MaterialButton btnSave;
    private MaterialButton btnAddLaborItem;
    private MaterialButton btnAddMaterialItem;
    private MaterialButton btnAddEquipmentItem;
    private MaterialButton btnAddMiscItem;

    // Containers
    private LinearLayout laborItemsContainer;
    private LinearLayout materialItemsContainer;
    private LinearLayout equipmentItemsContainer;
    private LinearLayout miscItemsContainer;

    // Data lists
    private List<LaborItem> laborItems;
    private List<MaterialItem> materialItems;
    private List<EquipmentItem> equipmentItems;
    private List<MiscellaneousItem> miscItems;

    // View holders for dynamic items
    private List<View> laborItemViews;
    private List<View> materialItemViews;
    private List<View> equipmentItemViews;
    private List<View> miscItemViews;

    // State
    private boolean isEditMode = false;

    // Firebase / local
    private String programId;
    private String cultivar;
    private String date;
    private String startDate;
    private String logKey;
    private DatabaseReference expensesRef;
    private FirebaseUser currentUser;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_daily_expenses);

        setupBottomNavigation();
        setupKeyboardLayout();

        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("Daily Expenses");
        }

        // Get intent data
        programId = getIntent().getStringExtra("programId");
        cultivar = getIntent().getStringExtra("cultivar");
        date = getIntent().getStringExtra("date");
        startDate = getIntent().getStringExtra("programStartDate");
        int catchUpPhase = getIntent().getIntExtra("catchUpPhase", 0);

        // Check if user is logged in
        currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            showSingleToast("Please log in to continue", Toast.LENGTH_SHORT);
            com.android.tomatoapp.core.ui.NavigationHelper.openLoginClearingTask(this);
            return;
        }

        // Initialize views
        dateHeader = findViewById(R.id.dateHeader);
        cultivarHeader = findViewById(R.id.cultivarHeader);
        tvTotalExpenses = findViewById(R.id.tvTotalExpenses);
        tvLaborTotal = findViewById(R.id.tvLaborTotal);
        tvMaterialTotal = findViewById(R.id.tvMaterialTotal);
        tvEquipmentTotal = findViewById(R.id.tvEquipmentTotal);
        tvMiscTotal = findViewById(R.id.tvMiscTotal);

        btnEdit = findViewById(R.id.btnEdit);
        btnSave = findViewById(R.id.btnSave);
        btnAddLaborItem = findViewById(R.id.btnAddLaborItem);
        btnAddMaterialItem = findViewById(R.id.btnAddMaterialItem);
        btnAddEquipmentItem = findViewById(R.id.btnAddEquipmentItem);
        btnAddMiscItem = findViewById(R.id.btnAddMiscItem);

        laborItemsContainer = findViewById(R.id.laborItemsContainer);
        materialItemsContainer = findViewById(R.id.materialItemsContainer);
        equipmentItemsContainer = findViewById(R.id.equipmentItemsContainer);
        miscItemsContainer = findViewById(R.id.miscItemsContainer);

        // Initialize data lists
        laborItems = new ArrayList<>();
        materialItems = new ArrayList<>();
        equipmentItems = new ArrayList<>();
        miscItems = new ArrayList<>();

        laborItemViews = new ArrayList<>();
        materialItemViews = new ArrayList<>();
        equipmentItemViews = new ArrayList<>();
        miscItemViews = new ArrayList<>();

        // Set headers
        if (date != null) {
            try {
                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
                Date dateObj = sdf.parse(date);
                SimpleDateFormat displayFormat = SettingsPreferences.getDateFormatInstance(this);
                String formattedDate = displayFormat.format(dateObj);
                dateHeader.setText("Date: " + formattedDate);
            } catch (Exception e) {
                dateHeader.setText("Date: " + date);
            }
        }
        if (cultivar != null) {
            String header = "Cultivar: " + cultivar;
            if (catchUpPhase > 0) {
                header += "  ·  Catch-up log for skipped Phase " + catchUpPhase;
            }
            cultivarHeader.setText(header);
        }

        // Initialize Firebase reference
        if (programId == null || date == null || date.trim().isEmpty()) {
            showSingleToast("Missing work program or date for daily expenses", Toast.LENGTH_SHORT);
            finish();
            return;
        }

        // Catch-up logs for different phases share one calendar date, so each phase gets its own node.
        logKey = catchUpPhase > 0 ? date + "_catchup_p" + catchUpPhase : date;
        expensesRef = FirebaseDatabase.getInstance()
                .getReference("users")
                .child(currentUser.getUid())
                .child("workPrograms")
                .child(programId)
                .child("dailyExpenses")
                .child(logKey);

        // Set up button listeners
        btnEdit.setOnClickListener(v -> enterEditMode());
        btnSave.setOnClickListener(v -> saveExpenses());
        btnAddLaborItem.setOnClickListener(v -> addLaborItem());
        btnAddMaterialItem.setOnClickListener(v -> addMaterialItem());
        btnAddEquipmentItem.setOnClickListener(v -> addEquipmentItem());
        btnAddMiscItem.setOnClickListener(v -> addMiscItem());

        // Load existing expenses if available
        // Initial state: start in edit mode (will be disabled if data exists)
        setEditMode(true);
        loadExistingExpenses();
    }

    private static final String[] MISC_OPTIONS = {
        "Fuel", "Electricity", "Land Permit", "Contingency", "Irrigation Water", "Transportation",
        "Packaging Materials", "Marketing Expenses", "Insurance", "Loan Interest", "Taxes",
        "Storage Fees", "Utilities", "Repair/Maintenance", "Foods for Labor",
        "Miscellaneous Supplies", "Others"
    };

    private void setupKeyboardLayout() {
        View root = findViewById(R.id.main_layout);
        View bottomNavigation = findViewById(R.id.bottom_navigation);
        if (root == null || bottomNavigation == null) {
            return;
        }

        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            boolean keyboardVisible = insets.isVisible(WindowInsetsCompat.Type.ime());
            bottomNavigation.setVisibility(keyboardVisible ? View.GONE : View.VISIBLE);
            return insets;
        });
        ViewCompat.requestApplyInsets(root);
    }

    // Edit/Save Mode Methods
    private void enterEditMode() {
        setEditMode(true);
    }

    private void setEditMode(boolean editMode) {
        isEditMode = editMode;
        btnEdit.setEnabled(!editMode);
        btnSave.setEnabled(editMode);
        btnAddLaborItem.setEnabled(editMode);
        btnAddMaterialItem.setEnabled(editMode);
        btnAddEquipmentItem.setEnabled(editMode);
        btnAddMiscItem.setEnabled(editMode);

        // Enable/disable all input fields
        enableInputs(editMode);
    }

    private void enableInputs(boolean enabled) {
        // Enable/disable all input fields in containers
        for (View view : laborItemViews) {
            setViewGroupEnabled((ViewGroup) view, enabled);
        }
        for (View view : materialItemViews) {
            setViewGroupEnabled((ViewGroup) view, enabled);
        }
        for (View view : equipmentItemViews) {
            setViewGroupEnabled((ViewGroup) view, enabled);
        }
        for (View view : miscItemViews) {
            setViewGroupEnabled((ViewGroup) view, enabled);
        }
    }

    private void setViewGroupEnabled(ViewGroup group, boolean enabled) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof EditText) {
                // Check if this is a locked cost field - if so, keep it disabled
                Object tag = child.getTag();
                if (tag != null && tag.toString().startsWith("cost_")) {
                    String tagStr = tag.toString();
                    try {
                        int itemIndex = Integer.parseInt(tagStr.substring("cost_".length()));
                        // Check if this equipment item has locked cost
                        if (itemIndex >= 0 && itemIndex < equipmentItems.size()) {
                            EquipmentItem item = equipmentItems.get(itemIndex);
                            if (item.isCostLocked) {
                                // Keep cost field disabled even if we're enabling other fields
                                child.setEnabled(false);
                                child.setFocusable(false);
                                child.setClickable(false);
                            } else {
                                child.setEnabled(enabled);
                            }
                        } else {
                            child.setEnabled(enabled);
                        }
                    } catch (NumberFormatException e) {
                        child.setEnabled(enabled);
                    }
                } else {
                    child.setEnabled(enabled);
                }
            } else if (child instanceof Spinner) {
                child.setEnabled(enabled);
            } else if (child instanceof ViewGroup) {
                setViewGroupEnabled((ViewGroup) child, enabled);
            }
        }
    }

    // Add Item Methods
    private void addLaborItem() {
        LaborItem item = new LaborItem();
        laborItems.add(item);
        View itemView = createLaborItemView(item, laborItems.size() - 1);
        laborItemViews.add(itemView);
        laborItemsContainer.addView(itemView);
        calculateLaborTotal();
    }

    private void addMaterialItem() {
        MaterialItem item = new MaterialItem();
        materialItems.add(item);
        View itemView = createMaterialItemView(item, materialItems.size() - 1);
        materialItemViews.add(itemView);
        materialItemsContainer.addView(itemView);
        calculateMaterialTotal();
    }

    private void addEquipmentItem() {
        EquipmentItem item = new EquipmentItem();
        equipmentItems.add(item);
        View itemView = createEquipmentItemView(item, equipmentItems.size() - 1);
        equipmentItemViews.add(itemView);
        equipmentItemsContainer.addView(itemView);
        calculateEquipmentTotal();
    }

    private void addMiscItem() {
        MiscellaneousItem item = new MiscellaneousItem();
        miscItems.add(item);
        View itemView = createMiscItemView(item, miscItems.size() - 1);
        miscItemViews.add(itemView);
        miscItemsContainer.addView(itemView);
        calculateMiscTotal();
    }

    // Helper method to convert dp to px
    private int dpToPx(int dp) {
        float density = getResources().getDisplayMetrics().density;
        return Math.round(dp * density);
    }

    private ArrayAdapter<String> createBlackSpinnerAdapter(String[] options) {
        return new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, options) {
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
    
    // Helper method to convert usage to hours
    private double convertToHours(double value, String unit) {
        if (unit == null) return value;
        
        switch (unit.toLowerCase()) {
            case "minutes":
                return value / 60.0;
            case "hours":
                return value;
            default:
                return value; // Default to hours if unknown
        }
    }
    
    // View Creation Methods
    private View createLaborItemView(LaborItem item, int index) {
        // Main container card
        com.google.android.material.card.MaterialCardView cardView = new com.google.android.material.card.MaterialCardView(this);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardParams.setMargins(0, 0, 0, dpToPx(12));
        cardView.setLayoutParams(cardParams);
        cardView.setCardBackgroundColor(ContextCompat.getColor(this, R.color.surface));
        cardView.setCardElevation(4);
        cardView.setRadius(dpToPx(12));
        cardView.setTag("laborCard_" + index);
        
        LinearLayout mainLayout = new LinearLayout(this);
        mainLayout.setOrientation(LinearLayout.VERTICAL);
        mainLayout.setPadding(dpToPx(16), dpToPx(16), dpToPx(16), dpToPx(16));
        
        // Header with title, expand/collapse, and delete
        LinearLayout headerLayout = new LinearLayout(this);
        headerLayout.setOrientation(LinearLayout.HORIZONTAL);
        headerLayout.setPadding(0, 0, 0, dpToPx(8));
        
        TextView title = new TextView(this);
        title.setText("Labor Item #" + (index + 1));
        title.setTextSize(16);
        title.setTextColor(ContextCompat.getColor(this, R.color.text));
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        title.setLayoutParams(titleParams);
        
        ImageView expandIcon = new ImageView(this);
        expandIcon.setImageResource(android.R.drawable.arrow_down_float);
        expandIcon.setTag("expandIcon_" + index);
        expandIcon.setPadding(dpToPx(8), 0, dpToPx(8), 0);
        expandIcon.setLayoutParams(new LinearLayout.LayoutParams(
            dpToPx(32), dpToPx(32)));
        
        ImageView deleteIcon = new ImageView(this);
        deleteIcon.setImageResource(android.R.drawable.ic_menu_delete);
        deleteIcon.setTag("deleteIcon_" + index);
        deleteIcon.setPadding(dpToPx(8), 0, 0, 0);
        deleteIcon.setLayoutParams(new LinearLayout.LayoutParams(
            dpToPx(32), dpToPx(32)));
        
        headerLayout.addView(title);
        headerLayout.addView(expandIcon);
        headerLayout.addView(deleteIcon);
        
        // Collapsible content container
        LinearLayout contentLayout = new LinearLayout(this);
        contentLayout.setOrientation(LinearLayout.VERTICAL);
        contentLayout.setTag("contentLayout_" + index);
        contentLayout.setVisibility(View.VISIBLE);
        
        // Number of Workers
        TextInputLayout numWorkersLayout = new TextInputLayout(this);
        numWorkersLayout.setHint("Number of Workers");
        numWorkersLayout.setPadding(0, 0, 0, dpToPx(8));
        EditText etNumWorkers = new EditText(this);
        etNumWorkers.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        etNumWorkers.setTag("numWorkers_" + index);
        if (item.numWorkers > 0) {
            etNumWorkers.setText(String.valueOf(item.numWorkers));
        }
        numWorkersLayout.addView(etNumWorkers);
        
        // Daily Wage
        TextInputLayout dailyWageLayout = new TextInputLayout(this);
        dailyWageLayout.setHint("Daily Wage (₱)");
        dailyWageLayout.setPadding(0, 0, 0, dpToPx(8));
        EditText etDailyWage = new EditText(this);
        etDailyWage.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etDailyWage.setTag("dailyWage_" + index);
        if (item.dailyWage > 0) {
            etDailyWage.setText(String.valueOf(item.dailyWage));
        }
        dailyWageLayout.addView(etDailyWage);
        
        // Notes section - Spinner picker with "Activity" label
        TextView activityLabel = new TextView(this);
        activityLabel.setText("Activity:");
        activityLabel.setTextSize(14);
        activityLabel.setTextColor(ContextCompat.getColor(this, R.color.text));
        activityLabel.setPadding(0, dpToPx(4), 0, dpToPx(4));
        
        Spinner notesSpinner = new Spinner(this);
        notesSpinner.setTag("notes_" + index);
        notesSpinner.setPadding(0, 0, 0, dpToPx(8));
        String[] notesOptions = {"Plowing", "Harrowing", "Pruning", "Others"};
        ArrayAdapter<String> notesAdapter = createBlackSpinnerAdapter(notesOptions);
        notesSpinner.setAdapter(notesAdapter);
        
        // Custom activity input field (initially hidden)
        TextInputLayout customActivityLayout = new TextInputLayout(this);
        customActivityLayout.setHint("Specify Activity");
        customActivityLayout.setPadding(0, 0, 0, dpToPx(8));
        customActivityLayout.setTag("customActivityLayout_" + index);
        customActivityLayout.setVisibility(View.GONE);
        EditText etCustomActivity = new EditText(this);
        etCustomActivity.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        etCustomActivity.setTag("customActivity_" + index);
        customActivityLayout.addView(etCustomActivity);
        
        // Check if notes is a custom value (not in the options)
        boolean isCustomActivity = false;
        if (item.notes != null && !item.notes.isEmpty()) {
            boolean found = false;
            for (int i = 0; i < notesOptions.length - 1; i++) { // Exclude "Others"
                if (notesOptions[i].equals(item.notes)) {
                    notesSpinner.setSelection(i);
                    found = true;
                    break;
                }
            }
            if (!found) {
                // It's a custom value
                notesSpinner.setSelection(notesOptions.length - 1); // Select "Others"
                etCustomActivity.setText(item.notes);
                customActivityLayout.setVisibility(View.VISIBLE);
                isCustomActivity = true;
            }
        }
        
        notesSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (index < laborItems.size()) {
                    if (position == notesOptions.length - 1) {
                        // "Others" selected - show custom input
                        customActivityLayout.setVisibility(View.VISIBLE);
                        String customText = etCustomActivity.getText().toString().trim();
                        laborItems.get(index).notes = customText.isEmpty() ? "Others" : customText;
                    } else {
                        // Regular option selected - hide custom input
                        customActivityLayout.setVisibility(View.GONE);
                        laborItems.get(index).notes = notesOptions[position];
                    }
                }
            }
            
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        
        // Text watcher for custom activity input
        etCustomActivity.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (index < laborItems.size() && notesSpinner.getSelectedItemPosition() == notesOptions.length - 1) {
                    String customText = s.toString().trim();
                    laborItems.get(index).notes = customText.isEmpty() ? "Others" : customText;
                }
            }
            
            @Override
            public void afterTextChanged(android.text.Editable s) {}
        });
        
        contentLayout.addView(numWorkersLayout);
        contentLayout.addView(dailyWageLayout);
        contentLayout.addView(activityLabel);
        contentLayout.addView(notesSpinner);
        contentLayout.addView(customActivityLayout);
        
        mainLayout.addView(headerLayout);
        mainLayout.addView(contentLayout);
        cardView.addView(mainLayout);
        
        // Set up listeners
        expandIcon.setOnClickListener(v -> {
            boolean isVisible = contentLayout.getVisibility() == View.VISIBLE;
            contentLayout.setVisibility(isVisible ? View.GONE : View.VISIBLE);
            expandIcon.setImageResource(isVisible ? android.R.drawable.arrow_up_float : android.R.drawable.arrow_down_float);
        });
        
        deleteIcon.setOnClickListener(v -> {
            laborItems.remove(item);
            rebuildLaborViews();
        });
        
        // Text watchers for auto-calculation
        android.text.TextWatcher laborWatcher = new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                updateLaborItemFromView(index);
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {}
        };

        etNumWorkers.addTextChangedListener(laborWatcher);
        etDailyWage.addTextChangedListener(laborWatcher);
        
        // Initial calculation
        updateLaborItemFromView(index);
        
        return cardView;
    }

    private View createMaterialItemView(MaterialItem item, int index) {
        // Main container card
        com.google.android.material.card.MaterialCardView cardView = new com.google.android.material.card.MaterialCardView(this);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardParams.setMargins(0, 0, 0, dpToPx(12));
        cardView.setLayoutParams(cardParams);
        cardView.setCardBackgroundColor(ContextCompat.getColor(this, R.color.surface));
        cardView.setCardElevation(4);
        cardView.setRadius(dpToPx(12));
        cardView.setTag("materialCard_" + index);
        
        LinearLayout mainLayout = new LinearLayout(this);
        mainLayout.setOrientation(LinearLayout.VERTICAL);
        mainLayout.setPadding(dpToPx(16), dpToPx(16), dpToPx(16), dpToPx(16));
        
        // Header with title, expand/collapse, and delete
        LinearLayout headerLayout = new LinearLayout(this);
        headerLayout.setOrientation(LinearLayout.HORIZONTAL);
        headerLayout.setPadding(0, 0, 0, dpToPx(8));
        
        TextView title = new TextView(this);
        title.setText("Material Item #" + (index + 1));
        title.setTextSize(16);
        title.setTextColor(ContextCompat.getColor(this, R.color.text));
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        title.setLayoutParams(titleParams);
        
        ImageView expandIcon = new ImageView(this);
        expandIcon.setImageResource(android.R.drawable.arrow_down_float);
        expandIcon.setTag("expandIcon_" + index);
        expandIcon.setPadding(dpToPx(8), 0, dpToPx(8), 0);
        expandIcon.setLayoutParams(new LinearLayout.LayoutParams(
            dpToPx(32), dpToPx(32)));
        
        ImageView deleteIcon = new ImageView(this);
        deleteIcon.setImageResource(android.R.drawable.ic_menu_delete);
        deleteIcon.setTag("deleteIcon_" + index);
        deleteIcon.setPadding(dpToPx(8), 0, 0, 0);
        deleteIcon.setLayoutParams(new LinearLayout.LayoutParams(
            dpToPx(32), dpToPx(32)));
        
        headerLayout.addView(title);
        headerLayout.addView(expandIcon);
        headerLayout.addView(deleteIcon);
        
        // Collapsible content container
        LinearLayout contentLayout = new LinearLayout(this);
        contentLayout.setOrientation(LinearLayout.VERTICAL);
        contentLayout.setTag("contentLayout_" + index);
        contentLayout.setVisibility(View.VISIBLE);
        
        // Material Name - Spinner picker
        TextInputLayout materialNameLayout = new TextInputLayout(this);
        materialNameLayout.setHint("Material Name");
        materialNameLayout.setPadding(0, 0, 0, dpToPx(8));
        Spinner materialNameSpinner = new Spinner(this);
        materialNameSpinner.setTag("materialName_" + index);
        String[] materialOptions = {"seeds", "fertilizer", "pesticide", "compost", "Others"};
        ArrayAdapter<String> materialAdapter = createBlackSpinnerAdapter(materialOptions);
        materialNameSpinner.setAdapter(materialAdapter);
        
        // Custom material input field (initially hidden)
        TextInputLayout customMaterialLayout = new TextInputLayout(this);
        customMaterialLayout.setHint("Specify Material");
        customMaterialLayout.setPadding(0, 0, 0, dpToPx(8));
        customMaterialLayout.setTag("customMaterialLayout_" + index);
        customMaterialLayout.setVisibility(View.GONE);
        EditText etCustomMaterial = new EditText(this);
        etCustomMaterial.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        etCustomMaterial.setTag("customMaterial_" + index);
        customMaterialLayout.addView(etCustomMaterial);
        
        // Check if materialName is a custom value (not in the options)
        if (item.materialName != null && !item.materialName.isEmpty()) {
            boolean found = false;
            for (int i = 0; i < materialOptions.length - 1; i++) { // Exclude "Others"
                if (materialOptions[i].equals(item.materialName)) {
                    materialNameSpinner.setSelection(i);
                    found = true;
                    break;
                }
            }
            if (!found) {
                // It's a custom value
                materialNameSpinner.setSelection(materialOptions.length - 1); // Select "Others"
                etCustomMaterial.setText(item.materialName);
                customMaterialLayout.setVisibility(View.VISIBLE);
            }
        }
        
        materialNameSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (index < materialItems.size()) {
                    if (position == materialOptions.length - 1) {
                        // "Others" selected - show custom input
                        customMaterialLayout.setVisibility(View.VISIBLE);
                        String customText = etCustomMaterial.getText().toString().trim();
                        materialItems.get(index).materialName = customText.isEmpty() ? "Others" : customText;
                    } else {
                        // Regular option selected - hide custom input
                        customMaterialLayout.setVisibility(View.GONE);
                        materialItems.get(index).materialName = materialOptions[position];
                    }
                    updateMaterialItemFromView(index);
                }
            }
            
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        
        // Text watcher for custom material input
        etCustomMaterial.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (index < materialItems.size() && materialNameSpinner.getSelectedItemPosition() == materialOptions.length - 1) {
                    String customText = s.toString().trim();
                    materialItems.get(index).materialName = customText.isEmpty() ? "Others" : customText;
                    updateMaterialItemFromView(index);
                }
            }
            
            @Override
            public void afterTextChanged(android.text.Editable s) {}
        });
        
        materialNameLayout.addView(materialNameSpinner);
        
        // Quantity Used - Number input with Unit Spinner
        LinearLayout quantityRow = new LinearLayout(this);
        quantityRow.setOrientation(LinearLayout.HORIZONTAL);
        quantityRow.setPadding(0, 0, 0, dpToPx(8));
        
        TextInputLayout quantityValueLayout = new TextInputLayout(this);
        quantityValueLayout.setHint("Quantity");
        quantityValueLayout.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        EditText etQuantity = new EditText(this);
        etQuantity.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etQuantity.setTag("quantity_" + index);
        if (item.quantity > 0) {
            etQuantity.setText(String.valueOf(item.quantity));
        }
        quantityValueLayout.addView(etQuantity);
        
        TextInputLayout quantityUnitLayout = new TextInputLayout(this);
        quantityUnitLayout.setHint("Unit");
        quantityUnitLayout.setLayoutParams(new LinearLayout.LayoutParams(dpToPx(120), LinearLayout.LayoutParams.WRAP_CONTENT));
        quantityUnitLayout.setPadding(dpToPx(8), 0, 0, 0);
        Spinner quantityUnitSpinner = new Spinner(this);
        quantityUnitSpinner.setTag("quantityUnit_" + index);
        String[] unitOptions = {"kg", "grams", "liters", "mL", "pieces", "pack", "sack", "bottle"};        ArrayAdapter<String> unitAdapter = createBlackSpinnerAdapter(unitOptions);
        quantityUnitSpinner.setAdapter(unitAdapter);
        if (item.quantityUnit != null && !item.quantityUnit.isEmpty()) {
            for (int i = 0; i < unitOptions.length; i++) {
                if (unitOptions[i].equals(item.quantityUnit)) {
                    quantityUnitSpinner.setSelection(i);
                    break;
                }
            }
        }
        quantityUnitSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (index < materialItems.size()) {
                    materialItems.get(index).quantityUnit = unitOptions[position];
                    updateMaterialItemFromView(index);
                }
            }
            
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        quantityUnitLayout.addView(quantityUnitSpinner);
        
        quantityRow.addView(quantityValueLayout);
        quantityRow.addView(quantityUnitLayout);
        
        // Unit Cost
        TextInputLayout unitCostLayout = new TextInputLayout(this);
        unitCostLayout.setHint("Price (₱)");
        unitCostLayout.setPadding(0, 0, 0, dpToPx(8));
        EditText etUnitCost = new EditText(this);
        etUnitCost.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etUnitCost.setTag("unitCost_" + index);
        if (item.unitCost > 0) {
            etUnitCost.setText(String.valueOf(item.unitCost));
        }
        unitCostLayout.addView(etUnitCost);
        // Price per (unit the price refers to)
        String[] priceUnitOptions = {"Total paid", "kg", "grams", "liters", "mL", "pieces", "pack", "sack", "bottle"};
        TextInputLayout priceUnitLayout = new TextInputLayout(this);
        priceUnitLayout.setHint("Price per");
        priceUnitLayout.setPadding(0, 0, 0, dpToPx(8));
        Spinner priceUnitSpinner = new Spinner(this);
        priceUnitSpinner.setTag("priceUnit_" + index);
        priceUnitSpinner.setAdapter(createBlackSpinnerAdapter(priceUnitOptions));
        String savedPriceUnit = item.priceUnit == null || item.priceUnit.isEmpty() ? "Total paid" : item.priceUnit;
        for (int i = 0; i < priceUnitOptions.length; i++) {
            if (priceUnitOptions[i].equals(savedPriceUnit)) {
                priceUnitSpinner.setSelection(i);
                break;
            }
        }
        priceUnitSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (index < materialItems.size()) {
                    materialItems.get(index).priceUnit = priceUnitOptions[position];
                    updateMaterialItemFromView(index);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        priceUnitLayout.addView(priceUnitSpinner);

        TextView tvItemSubtotal = new TextView(this);
        tvItemSubtotal.setTag("materialSubtotal_" + index);
        tvItemSubtotal.setTextSize(14);
        tvItemSubtotal.setTypeface(null, android.graphics.Typeface.BOLD);
        tvItemSubtotal.setTextColor(ContextCompat.getColor(this, R.color.text));
        tvItemSubtotal.setPadding(0, dpToPx(4), 0, dpToPx(4));
                
        contentLayout.addView(materialNameLayout);
        contentLayout.addView(customMaterialLayout);
        contentLayout.addView(quantityRow);
        contentLayout.addView(unitCostLayout);
        contentLayout.addView(priceUnitLayout);
        contentLayout.addView(tvItemSubtotal);
        
        mainLayout.addView(headerLayout);
        mainLayout.addView(contentLayout);
        cardView.addView(mainLayout);
        
        // Set up listeners
        expandIcon.setOnClickListener(v -> {
            boolean isVisible = contentLayout.getVisibility() == View.VISIBLE;
            contentLayout.setVisibility(isVisible ? View.GONE : View.VISIBLE);
            expandIcon.setImageResource(isVisible ? android.R.drawable.arrow_up_float : android.R.drawable.arrow_down_float);
        });
        
        deleteIcon.setOnClickListener(v -> {
            materialItems.remove(item);
            rebuildMaterialViews();
        });
        
        // Text watchers for auto-calculation (quantity and unit cost only)
        android.text.TextWatcher materialWatcher = new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                updateMaterialItemFromView(index);
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {}
        };
        
        etQuantity.addTextChangedListener(materialWatcher);
        etUnitCost.addTextChangedListener(materialWatcher);
        
        // Initial calculation
        updateMaterialItemFromView(index);
        
        return cardView;
    }

    private View createEquipmentItemView(EquipmentItem item, int index) {
        // Main container card
        com.google.android.material.card.MaterialCardView cardView = new com.google.android.material.card.MaterialCardView(this);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardParams.setMargins(0, 0, 0, dpToPx(12));
        cardView.setLayoutParams(cardParams);
        cardView.setCardBackgroundColor(ContextCompat.getColor(this, R.color.surface));
        cardView.setCardElevation(4);
        cardView.setRadius(dpToPx(12));
        cardView.setTag("equipmentCard_" + index);
        
        LinearLayout mainLayout = new LinearLayout(this);
        mainLayout.setOrientation(LinearLayout.VERTICAL);
        mainLayout.setPadding(dpToPx(16), dpToPx(16), dpToPx(16), dpToPx(16));
        
        // Header with title, expand/collapse, and delete
        LinearLayout headerLayout = new LinearLayout(this);
        headerLayout.setOrientation(LinearLayout.HORIZONTAL);
        headerLayout.setPadding(0, 0, 0, dpToPx(8));
        
        TextView title = new TextView(this);
        title.setText("Equipment/Tools Item #" + (index + 1));
        title.setTextSize(16);
        title.setTextColor(ContextCompat.getColor(this, R.color.text));
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        title.setLayoutParams(titleParams);
        
        ImageView expandIcon = new ImageView(this);
        expandIcon.setImageResource(android.R.drawable.arrow_down_float);
        expandIcon.setTag("expandIcon_" + index);
        expandIcon.setPadding(dpToPx(8), 0, dpToPx(8), 0);
        expandIcon.setLayoutParams(new LinearLayout.LayoutParams(
            dpToPx(32), dpToPx(32)));
        
        ImageView deleteIcon = new ImageView(this);
        deleteIcon.setImageResource(android.R.drawable.ic_menu_delete);
        deleteIcon.setTag("deleteIcon_" + index);
        deleteIcon.setPadding(dpToPx(8), 0, 0, 0);
        deleteIcon.setLayoutParams(new LinearLayout.LayoutParams(
            dpToPx(32), dpToPx(32)));
        
        headerLayout.addView(title);
        headerLayout.addView(expandIcon);
        headerLayout.addView(deleteIcon);
        
        // Collapsible content container
        LinearLayout contentLayout = new LinearLayout(this);
        contentLayout.setOrientation(LinearLayout.VERTICAL);
        contentLayout.setTag("contentLayout_" + index);
        contentLayout.setVisibility(View.VISIBLE);
        
        // Equipment Name
        TextInputLayout equipmentNameLayout = new TextInputLayout(this);
        equipmentNameLayout.setHint("Equipment Name (e.g., sprayer, pump, hoe)");
        equipmentNameLayout.setPadding(0, 0, 0, dpToPx(8));
        EditText etEquipmentName = new EditText(this);
        etEquipmentName.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        etEquipmentName.setTag("equipmentName_" + index);
        if (item.equipmentName != null && !item.equipmentName.isEmpty()) {
            etEquipmentName.setText(item.equipmentName);
        }
        equipmentNameLayout.addView(etEquipmentName);
        
        // Usage - Value input with Unit Spinner
        LinearLayout usageRow = new LinearLayout(this);
        usageRow.setOrientation(LinearLayout.HORIZONTAL);
        usageRow.setPadding(0, 0, 0, dpToPx(8));
        
        TextInputLayout usageValueLayout = new TextInputLayout(this);
        usageValueLayout.setHint("Usage");
        usageValueLayout.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        EditText etUsageValue = new EditText(this);
        etUsageValue.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etUsageValue.setTag("usageValue_" + index);
        if (item.usageValue > 0) {
            etUsageValue.setText(String.valueOf(item.usageValue));
        }
        usageValueLayout.addView(etUsageValue);
        
        TextInputLayout usageUnitLayout = new TextInputLayout(this);
        usageUnitLayout.setHint("Unit");
        usageUnitLayout.setLayoutParams(new LinearLayout.LayoutParams(dpToPx(140), LinearLayout.LayoutParams.WRAP_CONTENT));
        usageUnitLayout.setPadding(dpToPx(8), 0, 0, 0);
        Spinner usageUnitSpinner = new Spinner(this);
        usageUnitSpinner.setTag("usageUnit_" + index);
        String[] unitOptions = {"minutes", "hours"};
        ArrayAdapter<String> unitAdapter = createBlackSpinnerAdapter(unitOptions);
        usageUnitSpinner.setAdapter(unitAdapter);
        if (item.usageUnit != null && !item.usageUnit.isEmpty()) {
            for (int i = 0; i < unitOptions.length; i++) {
                if (unitOptions[i].equals(item.usageUnit)) {
                    usageUnitSpinner.setSelection(i);
                    break;
                }
            }
        }
        usageUnitSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (index < equipmentItems.size()) {
                    equipmentItems.get(index).usageUnit = unitOptions[position];
                    updateEquipmentItemFromView(index);
                }
            }
            
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        usageUnitLayout.addView(usageUnitSpinner);
        
        usageRow.addView(usageValueLayout);
        usageRow.addView(usageUnitLayout);
        
        // Ownership Question - CheckBox
        LinearLayout ownershipLayout = new LinearLayout(this);
        ownershipLayout.setOrientation(LinearLayout.HORIZONTAL);
        ownershipLayout.setPadding(0, dpToPx(4), 0, dpToPx(8));
        
        android.widget.CheckBox cbOwned = new android.widget.CheckBox(this);
        cbOwned.setText("I own this equipment/tool");
        cbOwned.setTextSize(14);
        cbOwned.setTag("owned_" + index);
        cbOwned.setChecked(item.isOwned);
        ownershipLayout.addView(cbOwned);
        
        // Cost - Rental cost per hour (shown only if NOT owned)
        TextInputLayout costLayout = new TextInputLayout(this);
        costLayout.setHint("Rental cost per hour (₱)");
        costLayout.setPadding(0, 0, 0, dpToPx(8));
        costLayout.setTag("costLayout_" + index);
        EditText etCost = new EditText(this);
        etCost.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etCost.setTag("cost_" + index);
        if (item.cost > 0 && !item.isOwned) {
            etCost.setText(String.valueOf(item.cost));
        }
        // Make cost field uneditable if it was saved (locked)
        if (item.isCostLocked) {
            etCost.setEnabled(false);
            etCost.setFocusable(false);
            etCost.setClickable(false);
            // Change appearance to indicate it's locked
            etCost.setAlpha(0.6f);
        }
        costLayout.addView(etCost);
        costLayout.setVisibility(item.isOwned ? View.GONE : View.VISIBLE);
        
        contentLayout.addView(equipmentNameLayout);
        contentLayout.addView(usageRow);
        contentLayout.addView(ownershipLayout);
        contentLayout.addView(costLayout);
        
        mainLayout.addView(headerLayout);
        mainLayout.addView(contentLayout);
        cardView.addView(mainLayout);
        
        // Set up listeners
        expandIcon.setOnClickListener(v -> {
            boolean isVisible = contentLayout.getVisibility() == View.VISIBLE;
            contentLayout.setVisibility(isVisible ? View.GONE : View.VISIBLE);
            expandIcon.setImageResource(isVisible ? android.R.drawable.arrow_up_float : android.R.drawable.arrow_down_float);
        });
        
        deleteIcon.setOnClickListener(v -> {
            equipmentItems.remove(item);
            rebuildEquipmentViews();
        });
        
        // Ownership checkbox listener - show/hide cost field
        cbOwned.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (index < equipmentItems.size()) {
                equipmentItems.get(index).isOwned = isChecked;
                costLayout.setVisibility(isChecked ? View.GONE : View.VISIBLE);
                if (isChecked) {
                    // Clear cost if owned
                    etCost.setText("");
                    equipmentItems.get(index).cost = 0.0;
                    equipmentItems.get(index).totalCost = 0.0;
                }
                // Recalculate total cost
                updateEquipmentItemFromView(index);
            }
        });
        
        // Text watchers for updates
        android.text.TextWatcher equipmentWatcher = new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                updateEquipmentItemFromView(index);
            }
            
            @Override
            public void afterTextChanged(android.text.Editable s) {}
        };
        
        etEquipmentName.addTextChangedListener(equipmentWatcher);
        etUsageValue.addTextChangedListener(equipmentWatcher);
        etCost.addTextChangedListener(equipmentWatcher);
        
        // Initial update
        updateEquipmentItemFromView(index);
        
        return cardView;
    }

    private View createMiscItemView(MiscellaneousItem item, int index) {
        // Main container card
        com.google.android.material.card.MaterialCardView cardView = new com.google.android.material.card.MaterialCardView(this);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardParams.setMargins(0, 0, 0, dpToPx(12));
        cardView.setLayoutParams(cardParams);
        cardView.setCardBackgroundColor(ContextCompat.getColor(this, R.color.surface));
        cardView.setCardElevation(4);
        cardView.setRadius(dpToPx(12));
        cardView.setTag("miscCard_" + index);
        
        LinearLayout mainLayout = new LinearLayout(this);
        mainLayout.setOrientation(LinearLayout.VERTICAL);
        mainLayout.setPadding(dpToPx(16), dpToPx(16), dpToPx(16), dpToPx(16));
        
        // Header with title, expand/collapse, and delete
        LinearLayout headerLayout = new LinearLayout(this);
        headerLayout.setOrientation(LinearLayout.HORIZONTAL);
        headerLayout.setPadding(0, 0, 0, dpToPx(8));
        
        TextView title = new TextView(this);
        title.setText("Miscellaneous Item #" + (index + 1));
        title.setTextSize(16);
        title.setTextColor(ContextCompat.getColor(this, R.color.text));
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        title.setLayoutParams(titleParams);
        
        ImageView expandIcon = new ImageView(this);
        expandIcon.setImageResource(android.R.drawable.arrow_down_float);
        expandIcon.setTag("expandIcon_" + index);
        expandIcon.setPadding(dpToPx(8), 0, dpToPx(8), 0);
        expandIcon.setLayoutParams(new LinearLayout.LayoutParams(
            dpToPx(32), dpToPx(32)));
        
        ImageView deleteIcon = new ImageView(this);
        deleteIcon.setImageResource(android.R.drawable.ic_menu_delete);
        deleteIcon.setTag("deleteIcon_" + index);
        deleteIcon.setPadding(dpToPx(8), 0, 0, 0);
        deleteIcon.setLayoutParams(new LinearLayout.LayoutParams(
            dpToPx(32), dpToPx(32)));
        
        headerLayout.addView(title);
        headerLayout.addView(expandIcon);
        headerLayout.addView(deleteIcon);
        
        // Collapsible content container
        LinearLayout contentLayout = new LinearLayout(this);
        contentLayout.setOrientation(LinearLayout.VERTICAL);
        contentLayout.setTag("contentLayout_" + index);
        contentLayout.setVisibility(View.VISIBLE);
        
        // Expense Name - Spinner picker
        TextInputLayout expenseNameLayout = new TextInputLayout(this);
        expenseNameLayout.setHint("Expense Name");
        expenseNameLayout.setPadding(0, 0, 0, dpToPx(8));
        Spinner expenseNameSpinner = new Spinner(this);
        expenseNameSpinner.setTag("expenseName_" + index);
        String[] expenseOptions = MISC_OPTIONS;
        ArrayAdapter<String> expenseAdapter = createBlackSpinnerAdapter(expenseOptions);
        expenseNameSpinner.setAdapter(expenseAdapter);
        
        // Custom expense input field (initially hidden)
        TextInputLayout customExpenseLayout = new TextInputLayout(this);
        customExpenseLayout.setHint("Specify Expense");
        customExpenseLayout.setPadding(0, 0, 0, dpToPx(8));
        customExpenseLayout.setTag("customExpenseLayout_" + index);
        customExpenseLayout.setVisibility(View.GONE);
        EditText etCustomExpense = new EditText(this);
        etCustomExpense.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        etCustomExpense.setTag("customExpense_" + index);
        customExpenseLayout.addView(etCustomExpense);
        
        // Check if expenseName is a custom value (not in the options)
        if (item.expenseName != null && !item.expenseName.isEmpty()) {
            boolean found = false;
            for (int i = 0; i < expenseOptions.length - 1; i++) { // Exclude "Others"
                if (expenseOptions[i].equals(item.expenseName)) {
                    expenseNameSpinner.setSelection(i);
                    found = true;
                    break;
                }
            }
            if (!found) {
                // It's a custom value
                expenseNameSpinner.setSelection(expenseOptions.length - 1); // Select "Others"
                etCustomExpense.setText(item.expenseName);
                customExpenseLayout.setVisibility(View.VISIBLE);
            }
        }
        
        expenseNameSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (index < miscItems.size()) {
                    if (position == expenseOptions.length - 1) {
                        // "Others" selected - show custom input
                        customExpenseLayout.setVisibility(View.VISIBLE);
                        String customText = etCustomExpense.getText().toString().trim();
                        miscItems.get(index).expenseName = customText.isEmpty() ? "Others" : customText;
                    } else {
                        // Regular option selected - hide custom input
                        customExpenseLayout.setVisibility(View.GONE);
                        miscItems.get(index).expenseName = expenseOptions[position];
                    }
                    updateMiscItemFromView(index);
                }
            }
            
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
        
        // Text watcher for custom expense input
        etCustomExpense.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (index < miscItems.size() && expenseNameSpinner.getSelectedItemPosition() == expenseOptions.length - 1) {
                    String customText = s.toString().trim();
                    miscItems.get(index).expenseName = customText.isEmpty() ? "Others" : customText;
                    updateMiscItemFromView(index);
                }
            }
            
            @Override
            public void afterTextChanged(android.text.Editable s) {}
        });
        
        expenseNameLayout.addView(expenseNameSpinner);
        
        // Cost
        TextInputLayout costLayout = new TextInputLayout(this);
        costLayout.setHint("Cost (₱)");
        costLayout.setPadding(0, 0, 0, dpToPx(8));
        EditText etCost = new EditText(this);
        etCost.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etCost.setTag("miscCost_" + index);
        if (item.cost > 0) {
            etCost.setText(String.valueOf(item.cost));
        }
        costLayout.addView(etCost);
        
        contentLayout.addView(expenseNameLayout);
        contentLayout.addView(customExpenseLayout);
        contentLayout.addView(costLayout);
        
        mainLayout.addView(headerLayout);
        mainLayout.addView(contentLayout);
        cardView.addView(mainLayout);
        
        // Set up listeners
        expandIcon.setOnClickListener(v -> {
            boolean isVisible = contentLayout.getVisibility() == View.VISIBLE;
            contentLayout.setVisibility(isVisible ? View.GONE : View.VISIBLE);
            expandIcon.setImageResource(isVisible ? android.R.drawable.arrow_up_float : android.R.drawable.arrow_down_float);
        });
        
        deleteIcon.setOnClickListener(v -> {
            miscItems.remove(item);
            rebuildMiscViews();
        });
        
        // Text watcher for cost updates only
        android.text.TextWatcher miscWatcher = new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                updateMiscItemFromView(index);
            }
            
            @Override
            public void afterTextChanged(android.text.Editable s) {}
        };
        
        etCost.addTextChangedListener(miscWatcher);
        
        // Initial update
        updateMiscItemFromView(index);
        
        return cardView;
    }

    // Calculation Methods
    private void calculateLaborTotal() {
        double total = 0;
        for (LaborItem item : laborItems) {
            total += item.totalCost;
        }
        tvLaborTotal.setText("Labor Sub-total: ₱" + String.format("%,.2f", total));
        calculateGrandTotal();
    }

    private void calculateMaterialTotal() {
        double total = 0;
        for (MaterialItem item : materialItems) {
            total += item.totalCost;
        }
        tvMaterialTotal.setText("Material Sub-total: ₱" + String.format("%,.2f", total));
        calculateGrandTotal();
    }

    private void calculateEquipmentTotal() {
        double total = 0;
        for (EquipmentItem item : equipmentItems) {
            total += item.totalCost;
        }
        tvEquipmentTotal.setText("Equipment Sub-total: ₱" + String.format("%,.2f", total));
        calculateGrandTotal();
    }

    private void calculateMiscTotal() {
        double total = 0;
        for (MiscellaneousItem item : miscItems) {
            total += item.cost;
        }
        tvMiscTotal.setText("Miscellaneous Sub-total: ₱" + String.format("%,.2f", total));
        calculateGrandTotal();
    }

    private void calculateGrandTotal() {
        double total = 0;
        for (LaborItem item : laborItems) {
            total += item.totalCost;
        }
        for (MaterialItem item : materialItems) {
            total += item.totalCost;
        }
        for (EquipmentItem item : equipmentItems) {
            total += item.totalCost;
        }
        for (MiscellaneousItem item : miscItems) {
            total += item.cost;
        }
        tvTotalExpenses.setText("Total: ₱" + String.format("%,.2f", total));
    }

    private void rebuildLaborViews() {
        laborItemsContainer.removeAllViews();
        laborItemViews.clear();
        for (int i = 0; i < laborItems.size(); i++) {
            View itemView = createLaborItemView(laborItems.get(i), i);
            laborItemViews.add(itemView);
            laborItemsContainer.addView(itemView);
        }
        calculateLaborTotal();
        setEditMode(isEditMode);
    }

    private void rebuildMaterialViews() {
        materialItemsContainer.removeAllViews();
        materialItemViews.clear();
        for (int i = 0; i < materialItems.size(); i++) {
            View itemView = createMaterialItemView(materialItems.get(i), i);
            materialItemViews.add(itemView);
            materialItemsContainer.addView(itemView);
        }
        calculateMaterialTotal();
        setEditMode(isEditMode);
    }

    private void rebuildEquipmentViews() {
        equipmentItemsContainer.removeAllViews();
        equipmentItemViews.clear();
        for (int i = 0; i < equipmentItems.size(); i++) {
            View itemView = createEquipmentItemView(equipmentItems.get(i), i);
            equipmentItemViews.add(itemView);
            equipmentItemsContainer.addView(itemView);
        }
        calculateEquipmentTotal();
        setEditMode(isEditMode);
    }

    private void rebuildMiscViews() {
        miscItemsContainer.removeAllViews();
        miscItemViews.clear();
        for (int i = 0; i < miscItems.size(); i++) {
            View itemView = createMiscItemView(miscItems.get(i), i);
            miscItemViews.add(itemView);
            miscItemsContainer.addView(itemView);
        }
        calculateMiscTotal();
        setEditMode(isEditMode);
    }

    // Save and Load Methods
    private void saveExpenses() {
        btnSave.setEnabled(false);
        if (currentUser == null || programId == null || logKey == null) {
            btnSave.setEnabled(true);
            Toast.makeText(this, "Error: Program ID not found", Toast.LENGTH_SHORT).show();
            return;
        }

        // Collect data from views
        collectDataFromViews();

        for (MaterialItem m : materialItems) {
            if (m.invalid) {
                btnSave.setEnabled(true);
                Toast.makeText(this, "Fix the material \"Price per\" unit before saving", Toast.LENGTH_LONG).show();
                return;
            }
        }

        Map<String, Object> expenses = new HashMap<>();
            expenses.put("date", date);
            expenses.put("timestamp", System.currentTimeMillis());
            int catchUpPhase = getIntent().getIntExtra("catchUpPhase", 0);
            if (catchUpPhase > 0) {
                expenses.put("source", "onboarding");
                expenses.put("entryType", "CATCH_UP");
                expenses.put("phase", catchUpPhase);
                expenses.put("category", "Phase " + catchUpPhase + " catch-up");
            } else {
                expenses.put("source", "daily_task");
                expenses.put("entryType", "DAILY");
            }

        // Save labor items
        List<Map<String, Object>> laborList = new ArrayList<>();
        for (LaborItem item : laborItems) {
            Map<String, Object> laborMap = new HashMap<>();
            laborMap.put("numWorkers", item.numWorkers);
            laborMap.put("dailyWage", item.dailyWage);
            laborMap.put("totalCost", item.totalCost);
            laborMap.put("notes", item.notes);
            laborList.add(laborMap);
        }
        expenses.put("labor", laborList);

        // Save material items
        List<Map<String, Object>> materialList = new ArrayList<>();
        for (MaterialItem item : materialItems) {
            Map<String, Object> materialMap = new HashMap<>();
            materialMap.put("materialName", item.materialName);
            materialMap.put("quantity", item.quantity);
            materialMap.put("quantityUnit", item.quantityUnit);
            materialMap.put("unitCost", item.unitCost);
            materialMap.put("priceUnit", item.priceUnit);
            materialMap.put("totalCost", item.totalCost);
            materialList.add(materialMap);
        }
        expenses.put("material", materialList);

        // Save equipment items
        List<Map<String, Object>> equipmentList = new ArrayList<>();
        for (EquipmentItem item : equipmentItems) {
            Map<String, Object> equipmentMap = new HashMap<>();
            equipmentMap.put("equipmentName", item.equipmentName);
            equipmentMap.put("usageValue", item.usageValue);
            equipmentMap.put("usageUnit", item.usageUnit);
            equipmentMap.put("isOwned", item.isOwned);
            equipmentMap.put("cost", item.cost);
            equipmentMap.put("totalCost", item.totalCost);
            equipmentList.add(equipmentMap);
        }
        expenses.put("equipment", equipmentList);

        // Save miscellaneous items
        List<Map<String, Object>> miscList = new ArrayList<>();
        for (MiscellaneousItem item : miscItems) {
            Map<String, Object> miscMap = new HashMap<>();
            miscMap.put("expenseName", item.expenseName);
            miscMap.put("cost", item.cost);
            miscList.add(miscMap);
        }
        expenses.put("miscellaneous", miscList);

        LocalDataManager.getInstance(this).saveDailyExpense(
                currentUser.getUid(),
                programId,
                logKey,
                expenses,
                new LocalDataManager.LocalWriteCallback() {
                    @Override
                    public void onSuccess() {
                        if (LocalDataManager.isOnline(DailyExpensesActivity.this)) {
                            Toast.makeText(DailyExpensesActivity.this,
                                    "Daily expenses saved successfully!", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(DailyExpensesActivity.this,
                                    "Saved. Will sync when online", Toast.LENGTH_SHORT).show();
                        }
                        for (int i = 0; i < equipmentItems.size() && i < equipmentItemViews.size(); i++) {
                            EquipmentItem item = equipmentItems.get(i);
                            if (!item.isOwned && item.cost > 0) {
                                item.isCostLocked = true;
                                View itemView = equipmentItemViews.get(i);
                                EditText etCost = itemView.findViewWithTag("cost_" + i);
                                if (etCost != null) {
                                    etCost.setEnabled(false);
                                    etCost.setFocusable(false);
                                    etCost.setClickable(false);
                                    etCost.setAlpha(0.6f);
                                }
                            }
                        }
                        setEditMode(false);
                        btnSave.setEnabled(true);
                        checkAndPromptNextCatchUpPhase();
                    }

                    @Override
                    public void onFailure(Exception error) {
                        btnSave.setEnabled(true);
                        Toast.makeText(DailyExpensesActivity.this,
                                "Could not save daily expenses", Toast.LENGTH_SHORT).show();
                        Log.e("DailyExpenses", "Local save failed " + logKey, error);
                    }
                });
    }

    private void checkAndPromptNextCatchUpPhase() {
        ArrayList<Integer> queue = getIntent().getIntegerArrayListExtra("catchUpQueue");
        int currentPhase = getIntent().getIntExtra("catchUpPhase", 0);
        if (queue == null || queue.isEmpty() || currentPhase <= 0) return;

        int currentIndex = queue.indexOf(currentPhase);
        if (currentIndex >= 0 && currentIndex + 1 < queue.size()) {
            int nextPhase = queue.get(currentIndex + 1);
            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("Next Catch-Up Phase")
                    .setMessage("You have saved expenses for Phase " + currentPhase + ". Would you like to log expenses for "
                            + com.android.tomatoapp.common.utils.PhaseHelper.getPhaseNameWithDescription(nextPhase) + " now?")
                    .setPositiveButton("Yes, log Phase " + nextPhase, (d, which) -> {
                        Intent nextIntent = new Intent(this, DailyExpensesActivity.class);
                        nextIntent.putExtra("programId", programId);
                        nextIntent.putExtra("cultivar", cultivar);
                        nextIntent.putExtra("date", date);
                        nextIntent.putExtra("programStartDate", startDate);
                        nextIntent.putExtra("catchUpPhase", nextPhase);
                        nextIntent.putIntegerArrayListExtra("catchUpQueue", queue);
                        startActivity(nextIntent);
                        finish();
                    })
                    .setNegativeButton("Done for now", (d, which) -> redirectToWorkprogramAfterCatchUp())
                    .setCancelable(false)
                    .show();
        } else {
            // No more catch-up phases - redirect to workprogram
            redirectToWorkprogramAfterCatchUp();
        }
    }

    private void redirectToWorkprogramAfterCatchUp() {
        Intent intent = new Intent(this, com.android.tomatoapp.workprogram.ui.Workprogram.class);
        intent.putExtra("programId", programId);
        intent.putExtra("programStartDate", startDate);
        intent.putExtra("cultivar", cultivar);
        // Clear the activity stack to avoid returning to DailyExpensesActivity
        intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
        finish();
    }

    private void loadExistingExpenses() {
        if (currentUser == null || programId == null || logKey == null) return;

        new Thread(() -> {
            DailyExpenseEntity local = LocalDataManager.getInstance(this)
                    .getDailyExpenseFromLocal(currentUser.getUid(), programId, logKey);
            if (local != null && local.expensesJson != null && !local.expensesJson.isEmpty()) {
                runOnUiThread(() -> applyExpensesJson(local.expensesJson));
            }
            if (!LocalDataManager.isOnline(this) || expensesRef == null) {
                if (local == null) {
                    runOnUiThread(() -> setEditMode(true));
                }
                return;
            }
            LocalDataManager manager = LocalDataManager.getInstance(this);
            boolean pendingLocal = manager.hasPendingDailyExpenseSync(programId, logKey);
            expensesRef.addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                @Override
                public void onDataChange(@NonNull com.google.firebase.database.DataSnapshot snapshot) {
                    if (!snapshot.exists()) {
                        if (local == null) setEditMode(true);
                        return;
                    }
                    manager.syncDailyExpensesFromFirebase(currentUser.getUid());
                    // Keep the offline draft on screen until the queue uploads it.
                    if (!pendingLocal) {
                        applyExpenseSnapshot(snapshot);
                    }
                }

                @Override
                public void onCancelled(@NonNull com.google.firebase.database.DatabaseError error) {
                    if (local == null) setEditMode(true);
                }
            });
        }).start();
    }

    private void applyExpensesJson(String expensesJson) {
        try {
            JSONObject root = new JSONObject(expensesJson);
            clearExpenseViews();

            DailyExpenseMath.forEachItem(root.opt("labor"), laborObj -> {
                LaborItem item = new LaborItem();
                item.numWorkers = DailyExpenseMath.asInt(laborObj.opt("numWorkers"));
                item.dailyWage = DailyExpenseMath.asDouble(laborObj.opt("dailyWage"));
                item.totalCost = DailyExpenseMath.asDouble(laborObj.opt("totalCost"));
                item.notes = DailyExpenseMath.asString(laborObj.opt("notes"));
                laborItems.add(item);
                View itemView = createLaborItemView(item, laborItems.size() - 1);
                laborItemViews.add(itemView);
                laborItemsContainer.addView(itemView);
            });

            DailyExpenseMath.forEachItem(root.opt("material"), materialObj -> {
                MaterialItem item = new MaterialItem();
                item.materialName = DailyExpenseMath.asString(materialObj.opt("materialName"));
                item.quantity = DailyExpenseMath.asDouble(materialObj.opt("quantity"));
                item.quantityUnit = DailyExpenseMath.asString(materialObj.opt("quantityUnit"));
                item.unitCost = DailyExpenseMath.asDouble(materialObj.opt("unitCost"));
                String savedPriceUnit = DailyExpenseMath.asString(materialObj.opt("priceUnit"));
                item.priceUnit = savedPriceUnit.isEmpty() ? item.quantityUnit : savedPriceUnit;
                item.totalCost = DailyExpenseMath.asDouble(materialObj.opt("totalCost"));
                materialItems.add(item);
                View itemView = createMaterialItemView(item, materialItems.size() - 1);
                materialItemViews.add(itemView);
                materialItemsContainer.addView(itemView);
            });

            DailyExpenseMath.forEachItem(root.opt("equipment"), equipmentObj -> {
                EquipmentItem item = new EquipmentItem();
                item.equipmentName = DailyExpenseMath.asString(equipmentObj.opt("equipmentName"));
                if (equipmentObj.has("usageValue")) {
                    item.usageValue = DailyExpenseMath.asDouble(equipmentObj.opt("usageValue"));
                    String unit = DailyExpenseMath.asString(equipmentObj.opt("usageUnit"));
                    item.usageUnit = unit.isEmpty() ? "hours" : unit;
                } else if (equipmentObj.has("usage")) {
                    item.usageValue = DailyExpenseMath.asDouble(equipmentObj.opt("usage"));
                    item.usageUnit = "hours";
                }
                item.isOwned = DailyExpenseMath.asBoolean(equipmentObj.opt("isOwned"), false);
                item.cost = DailyExpenseMath.asDouble(equipmentObj.opt("cost"));
                if (item.cost > 0 && !item.isOwned) {
                    item.isCostLocked = true;
                }
                if (equipmentObj.has("totalCost")) {
                    item.totalCost = DailyExpenseMath.asDouble(equipmentObj.opt("totalCost"));
                } else if (!item.isOwned && item.cost > 0 && item.usageValue > 0) {
                    item.totalCost = convertToHours(item.usageValue, item.usageUnit) * item.cost;
                }
                equipmentItems.add(item);
                View itemView = createEquipmentItemView(item, equipmentItems.size() - 1);
                equipmentItemViews.add(itemView);
                equipmentItemsContainer.addView(itemView);
            });

            DailyExpenseMath.forEachItem(root.opt("miscellaneous"), miscObj -> {
                MiscellaneousItem item = new MiscellaneousItem();
                item.expenseName = DailyExpenseMath.asString(miscObj.opt("expenseName"));
                item.cost = DailyExpenseMath.asDouble(miscObj.opt("cost"));
                miscItems.add(item);
                View itemView = createMiscItemView(item, miscItems.size() - 1);
                miscItemViews.add(itemView);
                miscItemsContainer.addView(itemView);
            });

            calculateGrandTotal();
            setEditMode(false);
        } catch (Exception e) {
            Log.e("DailyExpenses", "Failed applying expensesJson", e);
            setEditMode(true);
        }
    }

    private void applyExpenseSnapshot(com.google.firebase.database.DataSnapshot snapshot) {
        clearExpenseViews();

        if (snapshot.hasChild("labor")) {
            for (com.google.firebase.database.DataSnapshot laborSnapshot : snapshot.child("labor").getChildren()) {
                LaborItem item = new LaborItem();
                item.numWorkers = DailyExpenseMath.asInt(laborSnapshot.child("numWorkers").getValue());
                item.dailyWage = DailyExpenseMath.asDouble(laborSnapshot.child("dailyWage").getValue());
                item.totalCost = DailyExpenseMath.asDouble(laborSnapshot.child("totalCost").getValue());
                item.notes = DailyExpenseMath.asString(laborSnapshot.child("notes").getValue());
                laborItems.add(item);
                View itemView = createLaborItemView(item, laborItems.size() - 1);
                laborItemViews.add(itemView);
                laborItemsContainer.addView(itemView);
            }
        }

        if (snapshot.hasChild("material")) {
            for (com.google.firebase.database.DataSnapshot materialSnapshot : snapshot.child("material").getChildren()) {
                MaterialItem item = new MaterialItem();
                item.materialName = DailyExpenseMath.asString(materialSnapshot.child("materialName").getValue());
                item.quantity = DailyExpenseMath.asDouble(materialSnapshot.child("quantity").getValue());
                item.quantityUnit = DailyExpenseMath.asString(materialSnapshot.child("quantityUnit").getValue());
                item.unitCost = DailyExpenseMath.asDouble(materialSnapshot.child("unitCost").getValue());
                String savedPriceUnit = DailyExpenseMath.asString(materialSnapshot.child("priceUnit").getValue());
                item.priceUnit = savedPriceUnit.isEmpty() ? item.quantityUnit : savedPriceUnit;
                item.totalCost = DailyExpenseMath.asDouble(materialSnapshot.child("totalCost").getValue());
                materialItems.add(item);
                View itemView = createMaterialItemView(item, materialItems.size() - 1);
                materialItemViews.add(itemView);
                materialItemsContainer.addView(itemView);
            }
        }

        if (snapshot.hasChild("equipment")) {
            for (com.google.firebase.database.DataSnapshot equipmentSnapshot : snapshot.child("equipment").getChildren()) {
                EquipmentItem item = new EquipmentItem();
                item.equipmentName = DailyExpenseMath.asString(equipmentSnapshot.child("equipmentName").getValue());
                if (equipmentSnapshot.hasChild("usageValue")) {
                    item.usageValue = DailyExpenseMath.asDouble(equipmentSnapshot.child("usageValue").getValue());
                    String unit = DailyExpenseMath.asString(equipmentSnapshot.child("usageUnit").getValue());
                    item.usageUnit = unit.isEmpty() ? "hours" : unit;
                } else if (equipmentSnapshot.hasChild("usage")) {
                    item.usageValue = DailyExpenseMath.asDouble(equipmentSnapshot.child("usage").getValue());
                    item.usageUnit = "hours";
                }
                item.isOwned = DailyExpenseMath.asBoolean(equipmentSnapshot.child("isOwned").getValue(), false);
                item.cost = DailyExpenseMath.asDouble(equipmentSnapshot.child("cost").getValue());
                if (item.cost > 0 && !item.isOwned) {
                    item.isCostLocked = true;
                }
                if (equipmentSnapshot.hasChild("totalCost")) {
                    item.totalCost = DailyExpenseMath.asDouble(equipmentSnapshot.child("totalCost").getValue());
                } else if (!item.isOwned && item.cost > 0 && item.usageValue > 0) {
                    item.totalCost = convertToHours(item.usageValue, item.usageUnit) * item.cost;
                }
                equipmentItems.add(item);
                View itemView = createEquipmentItemView(item, equipmentItems.size() - 1);
                equipmentItemViews.add(itemView);
                equipmentItemsContainer.addView(itemView);
            }
        }

        if (snapshot.hasChild("miscellaneous")) {
            for (com.google.firebase.database.DataSnapshot miscSnapshot : snapshot.child("miscellaneous").getChildren()) {
                MiscellaneousItem item = new MiscellaneousItem();
                item.expenseName = DailyExpenseMath.asString(miscSnapshot.child("expenseName").getValue());
                item.cost = DailyExpenseMath.asDouble(miscSnapshot.child("cost").getValue());
                miscItems.add(item);
                View itemView = createMiscItemView(item, miscItems.size() - 1);
                miscItemViews.add(itemView);
                miscItemsContainer.addView(itemView);
            }
        }

        calculateGrandTotal();
        setEditMode(false);
    }

    private void clearExpenseViews() {
        laborItems.clear();
        materialItems.clear();
        equipmentItems.clear();
        miscItems.clear();
        laborItemViews.clear();
        materialItemViews.clear();
        equipmentItemViews.clear();
        miscItemViews.clear();
        laborItemsContainer.removeAllViews();
        materialItemsContainer.removeAllViews();
        equipmentItemsContainer.removeAllViews();
        miscItemsContainer.removeAllViews();
    }

    private void collectDataFromViews() {
        // Collect labor data
        for (int i = 0; i < laborItemViews.size() && i < laborItems.size(); i++) {
            updateLaborItemFromView(i);
        }
        // Update material items
        for (int i = 0; i < materialItemViews.size() && i < materialItems.size(); i++) {
            updateMaterialItemFromView(i);
        }
        for (int i = 0; i < equipmentItemViews.size() && i < equipmentItems.size(); i++) {
            updateEquipmentItemFromView(i);
        }
        for (int i = 0; i < miscItemViews.size() && i < miscItems.size(); i++) {
            updateMiscItemFromView(i);
        }
    }
    
    private void updateLaborItemFromView(int index) {
        if (index < 0 || index >= laborItems.size() || index >= laborItemViews.size()) {
            return;
        }

        View itemView = laborItemViews.get(index);
        LaborItem item = laborItems.get(index);
        
        // Find the EditText fields and Spinner
        EditText etNumWorkers = itemView.findViewWithTag("numWorkers_" + index);
        EditText etDailyWage = itemView.findViewWithTag("dailyWage_" + index);
        Spinner notesSpinner = itemView.findViewWithTag("notes_" + index);
        
        if (etNumWorkers != null) {
            try {
                String numWorkersStr = etNumWorkers.getText().toString().trim();
                item.numWorkers = numWorkersStr.isEmpty() ? 0 : Integer.parseInt(numWorkersStr);
        } catch (NumberFormatException e) {
                item.numWorkers = 0;
            }
        }
        
        if (etDailyWage != null) {
            try {
                String dailyWageStr = etDailyWage.getText().toString().trim();
                item.dailyWage = dailyWageStr.isEmpty() ? 0.0 : Double.parseDouble(dailyWageStr);
            } catch (NumberFormatException e) {
                item.dailyWage = 0.0;
            }
        }
        
        // Auto-calculate total cost when workers or wage change
        item.totalCost = item.numWorkers * item.dailyWage;
        
        // Get notes from Spinner or custom input
        if (notesSpinner != null) {
            int selectedPosition = notesSpinner.getSelectedItemPosition();
            String[] notesOptions = {"Plowing", "Harrowing", "Pruning", "Others"};
            if (selectedPosition == notesOptions.length - 1) {
                // "Others" selected - get from custom input
                EditText etCustomActivity = itemView.findViewWithTag("customActivity_" + index);
                if (etCustomActivity != null) {
                    String customText = etCustomActivity.getText().toString().trim();
                    item.notes = customText.isEmpty() ? "Others" : customText;
                } else {
                    item.notes = "Others";
                }
            } else {
                // Regular option selected
                String selectedNote = (String) notesSpinner.getSelectedItem();
                if (selectedNote != null) {
                    item.notes = selectedNote;
                }
            }
        }
        
        // Recalculate totals
        calculateLaborTotal();
    }
    
    private void updateMaterialItemFromView(int index) {
        if (index < 0 || index >= materialItems.size() || index >= materialItemViews.size()) {
            return;
        }
        
        View itemView = materialItemViews.get(index);
        MaterialItem item = materialItems.get(index);
        
        // Find the EditText fields and Spinners
        Spinner materialNameSpinner = itemView.findViewWithTag("materialName_" + index);
        EditText etQuantity = itemView.findViewWithTag("quantity_" + index);
        Spinner quantityUnitSpinner = itemView.findViewWithTag("quantityUnit_" + index);
        EditText etUnitCost = itemView.findViewWithTag("unitCost_" + index);
        
        // Get material name from Spinner or custom input
        if (materialNameSpinner != null) {
            int selectedPosition = materialNameSpinner.getSelectedItemPosition();
            String[] materialOptions = {"seeds", "fertilizer", "pesticide", "compost", "Others"};
            if (selectedPosition == materialOptions.length - 1) {
                // "Others" selected - get from custom input
                EditText etCustomMaterial = itemView.findViewWithTag("customMaterial_" + index);
                if (etCustomMaterial != null) {
                    String customText = etCustomMaterial.getText().toString().trim();
                    item.materialName = customText.isEmpty() ? "Others" : customText;
                } else {
                    item.materialName = "Others";
                }
            } else {
                // Regular option selected
                String selectedMaterial = (String) materialNameSpinner.getSelectedItem();
                if (selectedMaterial != null) {
                    item.materialName = selectedMaterial;
                }
            }
        }
        
        // Get quantity value
        if (etQuantity != null) {
            try {
                String quantityStr = etQuantity.getText().toString().trim();
                item.quantity = quantityStr.isEmpty() ? 0.0 : Double.parseDouble(quantityStr);
            } catch (NumberFormatException e) {
                item.quantity = 0.0;
            }
        }
        
        // Get quantity unit from Spinner
        if (quantityUnitSpinner != null) {
            String selectedUnit = (String) quantityUnitSpinner.getSelectedItem();
            if (selectedUnit != null) {
                item.quantityUnit = selectedUnit;
            }
        }
        
        // Get unit cost
        if (etUnitCost != null) {
            try {
                String unitCostStr = etUnitCost.getText().toString().trim();
                item.unitCost = unitCostStr.isEmpty() ? 0.0 : Double.parseDouble(unitCostStr);
            } catch (NumberFormatException e) {
                item.unitCost = 0.0;
            }
        }

        Spinner priceUnitSpinner = itemView.findViewWithTag("priceUnit_" + index);
        if (priceUnitSpinner != null) {
            String selectedPriceUnit = (String) priceUnitSpinner.getSelectedItem();
            if (selectedPriceUnit != null) {
                item.priceUnit = selectedPriceUnit;
            }
        }
        
        // Auto-calculate total cost
        double computed = DailyExpenseMath.materialTotal(
        item.quantity, item.quantityUnit, item.unitCost, item.priceUnit);
        item.invalid = computed < 0;
        item.totalCost = item.invalid ? 0.0 : computed;

        TextView tvItemSubtotal = itemView.findViewWithTag("materialSubtotal_" + index);
        if (tvItemSubtotal != null) {
            if (item.invalid) {
                tvItemSubtotal.setText("Choose a matching \"Price per\" unit, or pick Total paid");
                tvItemSubtotal.setTextColor(android.graphics.Color.RED);
            } else {
                tvItemSubtotal.setText("Item sub-total: ₱" + String.format("%,.2f", item.totalCost));
                tvItemSubtotal.setTextColor(ContextCompat.getColor(this, R.color.text));
            }
        }
        
        // Recalculate totals
        calculateMaterialTotal();
    }
    
    private void updateEquipmentItemFromView(int index) {
        if (index < 0 || index >= equipmentItems.size() || index >= equipmentItemViews.size()) {
            return;
        }

        View itemView = equipmentItemViews.get(index);
        EquipmentItem item = equipmentItems.get(index);
        
        // Find the EditText fields, Spinner, and CheckBox
        EditText etEquipmentName = itemView.findViewWithTag("equipmentName_" + index);
        EditText etUsageValue = itemView.findViewWithTag("usageValue_" + index);
        Spinner usageUnitSpinner = itemView.findViewWithTag("usageUnit_" + index);
        android.widget.CheckBox cbOwned = itemView.findViewWithTag("owned_" + index);
        EditText etCost = itemView.findViewWithTag("cost_" + index);
        
        if (etEquipmentName != null) {
            item.equipmentName = etEquipmentName.getText().toString().trim();
        }
        
        // Get usage value
        if (etUsageValue != null) {
            try {
                String usageValueStr = etUsageValue.getText().toString().trim();
                item.usageValue = usageValueStr.isEmpty() ? 0.0 : Double.parseDouble(usageValueStr);
            } catch (NumberFormatException e) {
                item.usageValue = 0.0;
            }
        }
        
        // Get usage unit from Spinner
        if (usageUnitSpinner != null) {
            String selectedUnit = (String) usageUnitSpinner.getSelectedItem();
            if (selectedUnit != null) {
                item.usageUnit = selectedUnit;
            }
        }
        
        // Get ownership status
        if (cbOwned != null) {
            item.isOwned = cbOwned.isChecked();
        }
        
        // Only update cost if not owned
        if (etCost != null && !item.isOwned) {
            try {
                String costStr = etCost.getText().toString().trim();
                if (costStr.isEmpty()) {
                    item.cost = 0.0;
                } else {
                    item.cost = Double.parseDouble(costStr);
                }
            } catch (NumberFormatException e) {
                item.cost = 0.0;
            }
        } else if (item.isOwned) {
            item.cost = 0.0; // Cost is 0 if owned
            item.totalCost = 0.0; // Total cost is 0 if owned
        }
        
        // Calculate total cost: (usageValue converted to hours) × cost
        if (!item.isOwned && item.cost > 0 && item.usageValue > 0) {
            double usageInHours = convertToHours(item.usageValue, item.usageUnit);
            item.totalCost = usageInHours * item.cost;
        } else {
            item.totalCost = 0.0;
        }
        
        // Recalculate totals
        calculateEquipmentTotal();
    }
    
    private void updateMiscItemFromView(int index) {
        if (index < 0 || index >= miscItems.size() || index >= miscItemViews.size()) {
            return;
        }
        
        View itemView = miscItemViews.get(index);
        MiscellaneousItem item = miscItems.get(index);
        
        // Find the Spinner and EditText fields
        Spinner expenseNameSpinner = itemView.findViewWithTag("expenseName_" + index);
        EditText etCost = itemView.findViewWithTag("miscCost_" + index);
        
        // Get expense name from Spinner or custom input
        if (expenseNameSpinner != null) {
            int selectedPosition = expenseNameSpinner.getSelectedItemPosition();
            String[] expenseOptions = MISC_OPTIONS;
            
            if (selectedPosition == expenseOptions.length - 1) {
                // "Others" selected - get from custom input
                EditText etCustomExpense = itemView.findViewWithTag("customExpense_" + index);
                if (etCustomExpense != null) {
                    String customText = etCustomExpense.getText().toString().trim();
                    item.expenseName = customText.isEmpty() ? "Others" : customText;
                } else {
                    item.expenseName = "Others";
                }
            } else {
                // Regular option selected
                String selectedExpense = (String) expenseNameSpinner.getSelectedItem();
                if (selectedExpense != null) {
                    item.expenseName = selectedExpense;
                }
            }
        }
        
        if (etCost != null) {
            try {
                String costStr = etCost.getText().toString().trim();
                item.cost = costStr.isEmpty() ? 0.0 : Double.parseDouble(costStr);
            } catch (NumberFormatException e) {
                item.cost = 0.0;
            }
        }
        
        // Recalculate totals
        calculateMiscTotal();
    }
}
