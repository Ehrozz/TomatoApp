package com.android.tomatoapp.financial.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.text.TextPaint;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.android.tomatoapp.R;
import com.android.tomatoapp.analytics.data.ExportFileHelper;
import com.android.tomatoapp.common.utils.PhaseHelper;
import com.android.tomatoapp.core.network.LocalDataManager;
import com.android.tomatoapp.core.ui.BaseBottomNavActivity;
import com.android.tomatoapp.financial.data.DailyExpenseMath;
import com.android.tomatoapp.financial.data.ExpensePhase;
import com.android.tomatoapp.settings.data.SettingsPreferences;
import com.android.tomatoapp.workprogram.data.WorkProgramEntity;

public class CurrentExpensesActivity extends BaseBottomNavActivity {

    private TextView cultivarHeader;
    private TextView dateRangeHeader;
    private RecyclerView phase1Table, phase2Table, phase3Table, phase4Table, phase5Table;
    private MaterialCardView phase1Card, phase2Card, phase3Card, phase4Card, phase5Card;
    private String programId;
    private String cultivar;
    private String startDate;
    private DatabaseReference expensesRef;
    private FirebaseUser currentUser;
    private Map<Integer, List<ExpenseEntry>> allExpensesByPhase = new HashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_current_expenses);

        setupBottomNavigation();

        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("Expenses Overview");
        }

        // Get intent data
        programId = getIntent().getStringExtra("programId");
        cultivar = getIntent().getStringExtra("cultivar");
        startDate = getIntent().getStringExtra("startDate");

        // Check if user is logged in
        currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null || programId == null) {
            showSingleToast("Error: Missing required information", Toast.LENGTH_SHORT);
            finish();
            return;
        }

        // Initialize views
        cultivarHeader = findViewById(R.id.cultivarHeader);
        dateRangeHeader = findViewById(R.id.dateRangeHeader);
        phase1Table = findViewById(R.id.phase1Table);
        phase2Table = findViewById(R.id.phase2Table);
        phase3Table = findViewById(R.id.phase3Table);
        phase4Table = findViewById(R.id.phase4Table);
        phase5Table = findViewById(R.id.phase5Table);
        phase1Card = findViewById(R.id.phase1Card);
        phase2Card = findViewById(R.id.phase2Card);
        phase3Card = findViewById(R.id.phase3Card);
        phase4Card = findViewById(R.id.phase4Card);
        phase5Card = findViewById(R.id.phase5Card);
        
        // Setup RecyclerViews
        phase1Table.setLayoutManager(new LinearLayoutManager(this));
        phase2Table.setLayoutManager(new LinearLayoutManager(this));
        phase3Table.setLayoutManager(new LinearLayoutManager(this));
        phase4Table.setLayoutManager(new LinearLayoutManager(this));
        phase5Table.setLayoutManager(new LinearLayoutManager(this));

        // Set headers
        if (cultivar != null) {
            cultivarHeader.setText("Cultivar: " + cultivar);
        }

        // Initialize Firebase reference
        expensesRef = FirebaseDatabase.getInstance()
                .getReference("users")
                .child(currentUser.getUid())
                .child("workPrograms")
                .child(programId)
                .child("dailyExpenses");
        
        // Setup export buttons
        com.google.android.material.button.MaterialButton btnExportPDF = findViewById(R.id.btnExportPDF);
        com.google.android.material.button.MaterialButton btnExportCSV = findViewById(R.id.btnExportCSV);
        
        if (btnExportPDF != null) {
            btnExportPDF.setOnClickListener(v -> exportToPDF());
        }
        
        if (btnExportCSV != null) {
            btnExportCSV.setOnClickListener(v -> exportToCSV());
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadExpensesData();
    }

    private String getActivityNameFromPhase(int phase) {
        switch (phase) {
            case 1:
                return "Land Preparation";
            case 2:
                return "Vegetative";
            case 3:
                return "Flowering";
            case 4:
                return "Maturity";
            case 5:
                return "Post-harvest";
            default:
                return "";
        }
    }

    private void loadExpensesData() {
        if (expensesRef == null || startDate == null) return;

        expensesRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                new Thread(() -> {
                    WorkProgramEntity program = LocalDataManager.getInstance(CurrentExpensesActivity.this)
                            .getWorkProgramById(programId);
                    String planting = startDate;
                    String transplant = null;
                    String stop = null;
                    String phase3 = null;
                    String phase4 = null;
                    String phase5 = null;
                    if (program != null) {
                        if (program.startingDate != null && !program.startingDate.trim().isEmpty()) {
                            planting = program.startingDate;
                        }
                        transplant = program.transplantDate;
                        stop = program.stopDate;
                        phase3 = program.phase3Date;
                        phase4 = program.phase4Date;
                        phase5 = program.phase5Date;
                    }
                    Map<Integer, List<ExpenseEntry>> expensesByPhase =
                            expensesFromSnapshot(snapshot, planting, transplant, stop, phase3, phase4, phase5);
                    runOnUiThread(() -> {
                        if (!isDestroyed()) displayExpensesByPhase(expensesByPhase);
                    });
                }).start();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(CurrentExpensesActivity.this, "Error loading expenses", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private Map<Integer, List<ExpenseEntry>> expensesFromSnapshot(DataSnapshot snapshot,
                                                                  String planting, String transplant,
                                                                  String stop, String phase3,
                                                                  String phase4, String phase5) {
        Map<Integer, List<ExpenseEntry>> expensesByPhase = new HashMap<>();
        for (DataSnapshot dateSnapshot : snapshot.getChildren()) {
            String dateKey = dateSnapshot.getKey();
            if (dateKey == null) continue;
            try {
                int loggedPhase = DailyExpenseMath.asInt(dateSnapshot.child("phase").getValue());
                boolean catchUp = "CATCH_UP".equalsIgnoreCase(
                        DailyExpenseMath.asString(dateSnapshot.child("entryType").getValue()));
                int phase = ExpensePhase.phaseFor(planting, transplant, stop, phase3, phase4, phase5,
                        dateKey, loggedPhase, catchUp);
                String day = isoDay(dateKey);

                        if (dateSnapshot.hasChild("labor")) {
                            String activityName = catchUp ? "Before joining - Phase " + phase
                                    : getActivityNameFromPhase(phase);
                            for (DataSnapshot laborSnapshot : dateSnapshot.child("labor").getChildren()) {
                                int numWorkers = DailyExpenseMath.asInt(laborSnapshot.child("numWorkers").getValue());
                                double totalCost = DailyExpenseMath.asDouble(laborSnapshot.child("totalCost").getValue());
                                String notes = DailyExpenseMath.asString(laborSnapshot.child("notes").getValue());
                                if (totalCost <= 0 && numWorkers <= 0) continue;
                                
                                ExpenseEntry entry = new ExpenseEntry(
                                    day,
                                    activityName, // Activity from phase
                                    "Hired Work",
                                    totalCost,
                                    numWorkers,
                                    0.0, // materialCost
                                    0.0, // equipmentCost
                                    0.0, // miscCost
                                    notes != null ? notes : "" // Notes contains specific activity like "Plowing"
                                );
                                
                                if (!expensesByPhase.containsKey(phase)) {
                                    expensesByPhase.put(phase, new ArrayList<>());
                                }
                                expensesByPhase.get(phase).add(entry);
                            }
                        }
                        
                        // Process material items
                        if (dateSnapshot.hasChild("material")) {
                            String activityName = catchUp ? "Before joining - Phase " + phase
                                    : getActivityNameFromPhase(phase);
                            for (DataSnapshot materialSnapshot : dateSnapshot.child("material").getChildren()) {
                                double totalCost = DailyExpenseMath.asDouble(materialSnapshot.child("totalCost").getValue());
                                String materialName = DailyExpenseMath.asString(materialSnapshot.child("materialName").getValue());
                                String quantityUnit = DailyExpenseMath.asString(materialSnapshot.child("quantityUnit").getValue());
                                double quantity = DailyExpenseMath.asDouble(materialSnapshot.child("quantity").getValue());
                                if (totalCost <= 0) continue;
                                
                                String notes = materialName;
                                if (quantity > 0 && quantityUnit != null && !quantityUnit.isEmpty()) {
                                    notes += " (" + quantity + " " + quantityUnit + ")";
                                }
                                
                                ExpenseEntry entry = new ExpenseEntry(
                                    day,
                                    activityName, // Activity from phase
                                    "Material",
                                    0.0, // laborCost
                                    0, // numWorkers
                                    totalCost,
                                    0.0, // equipmentCost
                                    0.0, // miscCost
                                    notes
                                );
                                
                                if (!expensesByPhase.containsKey(phase)) {
                                    expensesByPhase.put(phase, new ArrayList<>());
                                }
                                expensesByPhase.get(phase).add(entry);
                            }
                        }
                        
                        // Process equipment items
                        if (dateSnapshot.hasChild("equipment")) {
                            String activityName = catchUp ? "Before joining - Phase " + phase
                                    : getActivityNameFromPhase(phase);
                            for (DataSnapshot equipmentSnapshot : dateSnapshot.child("equipment").getChildren()) {
                                // Get totalCost if available (new format), otherwise calculate from cost
                                if (DailyExpenseMath.asBoolean(equipmentSnapshot.child("isOwned").getValue(), false)) {
                                    continue;
                                }
                                double totalCost = DailyExpenseMath.asDouble(equipmentSnapshot.child("totalCost").getValue());
                                if (totalCost <= 0) {
                                    totalCost = DailyExpenseMath.asDouble(equipmentSnapshot.child("cost").getValue());
                                }
                                if (totalCost <= 0) continue;
                                String equipmentName = DailyExpenseMath.asString(equipmentSnapshot.child("equipmentName").getValue());
                                
                                // Build notes with usage information
                                String notes = equipmentName != null ? equipmentName : "";
                                String usageStr = "";
                                
                                // Handle new format (usageValue + usageUnit)
                                if (equipmentSnapshot.hasChild("usageValue")) {
                                    double usageValue = DailyExpenseMath.asDouble(equipmentSnapshot.child("usageValue").getValue());
                                    String usageUnit = DailyExpenseMath.asString(equipmentSnapshot.child("usageUnit").getValue());
                                    if (usageValue > 0) {
                                        usageStr = usageValue + " " + (usageUnit.isEmpty() ? "hours" : usageUnit);
                                    }
                                } else if (equipmentSnapshot.hasChild("usage")) {
                                    // Legacy format
                                    String usage = equipmentSnapshot.child("usage").getValue(String.class);
                                    if (usage != null && !usage.isEmpty()) {
                                        usageStr = usage;
                                    }
                                }
                                
                                if (!usageStr.isEmpty()) {
                                    notes += " (" + usageStr + ")";
                                }
                                
                                ExpenseEntry entry = new ExpenseEntry(
                                    day,
                                    activityName, // Activity from phase
                                    "Equipment/Tools",
                                    0.0, // laborCost
                                    0, // numWorkers
                                    0.0, // materialCost
                                    totalCost,
                                    0.0, // miscCost
                                    notes
                                );
                                
                                if (!expensesByPhase.containsKey(phase)) {
                                    expensesByPhase.put(phase, new ArrayList<>());
                                }
                                expensesByPhase.get(phase).add(entry);
                            }
                        }
                        
                        // Process miscellaneous items
                        if (dateSnapshot.hasChild("miscellaneous")) {
                            String activityName = catchUp ? "Before joining - Phase " + phase
                                    : getActivityNameFromPhase(phase);
                            for (DataSnapshot miscSnapshot : dateSnapshot.child("miscellaneous").getChildren()) {
                                double cost = DailyExpenseMath.asDouble(miscSnapshot.child("cost").getValue());
                                if (cost <= 0) continue;
                                String expenseName = DailyExpenseMath.asString(miscSnapshot.child("expenseName").getValue());
                                
                                ExpenseEntry entry = new ExpenseEntry(
                                    day,
                                    activityName, // Activity from phase
                                    "Miscellaneous",
                                    0.0, // laborCost
                                    0, // numWorkers
                                    0.0, // materialCost
                                    0.0, // equipmentCost
                                    cost,
                                    expenseName
                                );
                                
                                if (!expensesByPhase.containsKey(phase)) {
                                    expensesByPhase.put(phase, new ArrayList<>());
                                }
                                expensesByPhase.get(phase).add(entry);
                            }
                        }
            } catch (Exception e) {
                // Skip a log that cannot be read.
            }
        }
        return expensesByPhase;
    }

    private void displayExpensesByPhase(Map<Integer, List<ExpenseEntry>> expensesByPhase) {
        allExpensesByPhase = expensesByPhase;
        
        // Display each phase's expenses
        displayPhaseExpenses(1, phase1Table, phase1Card, expensesByPhase.get(1));
        displayPhaseExpenses(2, phase2Table, phase2Card, expensesByPhase.get(2));
        displayPhaseExpenses(3, phase3Table, phase3Card, expensesByPhase.get(3));
        displayPhaseExpenses(4, phase4Table, phase4Card, expensesByPhase.get(4));
        displayPhaseExpenses(5, phase5Table, phase5Card, expensesByPhase.get(5));
        
        // Update date range header
        updateDateRangeHeader(expensesByPhase);
    }
    
    private void displayPhaseExpenses(int phase, RecyclerView recyclerView, MaterialCardView card, List<ExpenseEntry> expenses) {
        if (expenses == null || expenses.isEmpty()) {
            card.setVisibility(View.GONE);
            return;
        }
        
        card.setVisibility(View.VISIBLE);
        
        // Update card title with full phase description
        updatePhaseCardTitle(card, phase);
        
        ExpenseTableAdapter adapter = new ExpenseTableAdapter(expenses);
        recyclerView.setAdapter(adapter);
    }
    
    private void updatePhaseCardTitle(MaterialCardView card, int phase) {
        if (card == null) return;
        
        // Find the TextView that contains the phase title
        TextView phaseTitle = findPhaseTitleTextView(card);
        if (phaseTitle != null) {
            phaseTitle.setText(PhaseHelper.getPhaseNameWithDescription(phase));
        }
    }
    
    private TextView findPhaseTitleTextView(ViewGroup parent) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child instanceof TextView) {
                TextView textView = (TextView) child;
                String text = textView.getText().toString();
                if (text.startsWith("Phase")) {
                    return textView;
                }
            } else if (child instanceof ViewGroup) {
                TextView found = findPhaseTitleTextView((ViewGroup) child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }
    
    private void updateDateRangeHeader(Map<Integer, List<ExpenseEntry>> expensesByPhase) {
        String earliestDate = null;
        String latestDate = null;
        
        for (List<ExpenseEntry> entries : expensesByPhase.values()) {
            for (ExpenseEntry entry : entries) {
                if (earliestDate == null || entry.date.compareTo(earliestDate) < 0) {
                    earliestDate = entry.date;
                }
                if (latestDate == null || entry.date.compareTo(latestDate) > 0) {
                    latestDate = entry.date;
                }
            }
        }
        
        if (earliestDate != null && latestDate != null) {
            try {
                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
                SimpleDateFormat displayFormat = SettingsPreferences.getDateFormatInstance(this);
                Date start = sdf.parse(earliestDate);
                Date end = sdf.parse(latestDate);
                if (start != null && end != null) {
                    dateRangeHeader.setText("Date Range: " + displayFormat.format(start) + " to " + displayFormat.format(end));
                }
            } catch (Exception e) {
                dateRangeHeader.setText("Date Range: " + earliestDate + " to " + latestDate);
            }
        } else {
            dateRangeHeader.setText("No expenses recorded yet");
        }
    }
    
    // Table Adapter
    private class ExpenseTableAdapter extends RecyclerView.Adapter<ExpenseTableAdapter.ExpenseViewHolder> {
        private final List<ExpenseEntry> expenses;
        private final SimpleDateFormat displayFormat;
        
        ExpenseTableAdapter(List<ExpenseEntry> expenses) {
            this.expenses = expenses;
            this.displayFormat = SettingsPreferences.getDateFormatInstance(CurrentExpensesActivity.this);
        }
        
        @NonNull
        @Override
        public ExpenseViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_expense_table_row, parent, false);
            return new ExpenseViewHolder(view);
        }
        
        @Override
        public void onBindViewHolder(@NonNull ExpenseViewHolder holder, int position) {
            ExpenseEntry entry = expenses.get(position);
            
            try {
                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
                Date date = sdf.parse(entry.date);
                if (date != null) {
                    holder.dateText.setText(displayFormat.format(date));
                } else {
                    holder.dateText.setText(entry.date);
                }
            } catch (Exception e) {
                holder.dateText.setText(entry.date);
            }
            
            holder.activityText.setText(entry.activity != null ? entry.activity : "");
            holder.categoryText.setText(entry.category != null ? entry.category : "");
            holder.laborCostText.setText(entry.laborCost > 0 ? String.format("₱%,.2f", entry.laborCost) : "₱0");
            holder.workersText.setText(entry.numWorkers > 0 ? String.valueOf(entry.numWorkers) : "0");
            holder.materialCostText.setText(entry.materialCost > 0 ? String.format("₱%,.2f", entry.materialCost) : "₱0");
            holder.equipmentCostText.setText(entry.equipmentCost > 0 ? String.format("₱%,.2f", entry.equipmentCost) : "₱0");
            holder.miscCostText.setText(entry.miscCost > 0 ? String.format("₱%,.2f", entry.miscCost) : "₱0");
            holder.notesText.setText(entry.notes != null ? entry.notes : "");
            holder.totalText.setText(String.format("₱%,.2f", entry.getTotal()));
        }
        
        @Override
        public int getItemCount() {
            return expenses.size();
        }
        
        class ExpenseViewHolder extends RecyclerView.ViewHolder {
            TextView dateText, activityText, categoryText, laborCostText, workersText;
            TextView materialCostText, equipmentCostText, miscCostText, notesText, totalText;
            
            ExpenseViewHolder(@NonNull View itemView) {
                super(itemView);
                dateText = itemView.findViewById(R.id.dateText);
                activityText = itemView.findViewById(R.id.activityText);
                categoryText = itemView.findViewById(R.id.categoryText);
                laborCostText = itemView.findViewById(R.id.laborCostText);
                workersText = itemView.findViewById(R.id.workersText);
                materialCostText = itemView.findViewById(R.id.materialCostText);
                equipmentCostText = itemView.findViewById(R.id.equipmentCostText);
                miscCostText = itemView.findViewById(R.id.miscCostText);
                notesText = itemView.findViewById(R.id.notesText);
                totalText = itemView.findViewById(R.id.totalText);
            }
        }
    }

    private static class ExpenseEntry {
        String date;
        String activity; // From labor notes
        String category; // Hired Work, Material, Equipment/Tools, Miscellaneous
        double laborCost;
        int numWorkers;
        double materialCost;
        double equipmentCost;
        double miscCost;
        String notes;
        
        ExpenseEntry(String date, String activity, String category, double laborCost, int numWorkers,
                    double materialCost, double equipmentCost, double miscCost, String notes) {
            this.date = date;
            this.activity = activity != null ? activity : "";
            this.category = category != null ? category : "";
            this.laborCost = laborCost;
            this.numWorkers = numWorkers;
            this.materialCost = materialCost;
            this.equipmentCost = equipmentCost;
            this.miscCost = miscCost;
            this.notes = notes != null ? notes : "";
        }
        
        double getTotal() {
            return laborCost + materialCost + equipmentCost + miscCost;
        }
    }
    
    private static final int PDF_WIDTH = 842;
    private static final int PDF_HEIGHT = 595;
    private static final int PDF_MARGIN = 36;
    private static final int PDF_PAD = 6;
    private static final int PDF_LEFT = 0;
    private static final int PDF_CENTER = 1;
    private static final int PDF_RIGHT = 2;
    private static final String[] PDF_HEADERS = {
            "Date", "Phase", "Activity", "Category", "Labor (₱)", "Workers",
            "Material (₱)", "Equipment (₱)", "Misc (₱)", "Notes", "Total (₱)"
    };
    private static final float[] PDF_WIDTHS = {70, 44, 82, 68, 66, 54, 68, 84, 66, 100, 68};
    private static final int[] PDF_ALIGN = {
            PDF_LEFT, PDF_CENTER, PDF_LEFT, PDF_LEFT, PDF_RIGHT, PDF_CENTER,
            PDF_RIGHT, PDF_RIGHT, PDF_RIGHT, PDF_LEFT, PDF_RIGHT
    };

    private void exportToPDF() {
        if (allExpensesByPhase.isEmpty()) {
            Toast.makeText(this, "No expenses to export", Toast.LENGTH_SHORT).show();
            return;
        }
        PdfDocument document = new PdfDocument();
        try {
            ExpensePdf pdf = new ExpensePdf(document);
            pdf.line("Expenses Overview", 16, true);
            if (cultivar != null) pdf.line("Cultivar: " + cultivar, 9, false);
            String earliest = null;
            String latest = null;
            for (int phase = 1; phase <= 5; phase++) {
                List<ExpenseEntry> expenses = allExpensesByPhase.get(phase);
                if (expenses == null) continue;
                for (ExpenseEntry entry : expenses) {
                    String day = isoDay(entry.date);
                    if (day.isEmpty()) continue;
                    if (earliest == null || day.compareTo(earliest) < 0) earliest = day;
                    if (latest == null || day.compareTo(latest) > 0) latest = day;
                }
            }
            if (earliest != null && latest != null) {
                pdf.line("Date Range: " + earliest + " to " + latest, 9, false);
            }
            pdf.y += 6;
            pdf.drawHeader();
            double grand = 0;
            for (int phase = 1; phase <= 5; phase++) {
                List<ExpenseEntry> expenses = allExpensesByPhase.get(phase);
                if (expenses == null || expenses.isEmpty()) continue;
                double phaseTotal = 0;
                for (ExpenseEntry entry : expenses) {
                    pdf.ensureRow();
                    pdf.drawRow(new String[] {
                            isoDay(entry.date),
                            String.valueOf(phase),
                            entry.activity,
                            entry.category,
                            pdfCost(entry.laborCost),
                            entry.numWorkers > 0 ? String.valueOf(entry.numWorkers) : "\u2013",
                            pdfCost(entry.materialCost),
                            pdfCost(entry.equipmentCost),
                            pdfCost(entry.miscCost),
                            entry.notes,
                            pdfMoney(entry.getTotal())
                    }, false);
                    phaseTotal += entry.getTotal();
                }
                grand += phaseTotal;
                pdf.ensureRow();
                pdf.drawRow(new String[] {
                        "", "", "Phase " + phase + " total", "", "", "", "", "", "", "", pdfMoney(phaseTotal)
                }, true);
            }
            pdf.ensureRow();
            pdf.drawRow(new String[] {
                    "", "", "Grand total", "", "", "", "", "", "", "", pdfMoney(grand)
            }, true);
            document.finishPage(pdf.page);

            String fileName = "Expenses Overview for " + ExportFileHelper.safeFileName(
                    cultivar != null ? cultivar : "Expenses") + ".pdf";
            File file = ExportFileHelper.createExportFile(this, fileName);
            try (FileOutputStream output = new FileOutputStream(file)) {
                document.writeTo(output);
            }
            ExportFileHelper.publishToDownloads(this, file);
            Toast.makeText(this, "Saved to Downloads/TomatoApp: " + file.getName(), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Error exporting PDF: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        } finally {
            try {
                document.close();
            } catch (Exception ignored) {
                // The page may already be closed after a failed write.
            }
        }
    }

    private void exportToCSV() {
        if (allExpensesByPhase.isEmpty()) {
            Toast.makeText(this, "No expenses to export", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            String fileName = "Expenses Overview for " + ExportFileHelper.safeFileName(
                    cultivar != null ? cultivar : "Expenses") + ".csv";
            File file = ExportFileHelper.createExportFile(this, fileName);
            try (FileWriter writer = new FileWriter(file)) {
                writer.append("Date,Phase,Activity,Category,Labor Cost (PHP),Number of Workers,")
                        .append("Material Cost (PHP),Equipment/Tools Cost (PHP),Miscellaneous Cost (PHP),")
                        .append("Notes,Total Cost (PHP)\n");
                for (int phase = 1; phase <= 5; phase++) {
                    List<ExpenseEntry> expenses = allExpensesByPhase.get(phase);
                    if (expenses == null) continue;
                    for (ExpenseEntry entry : expenses) {
                        writer.append(csv(isoDay(entry.date))).append(',')
                                .append(String.valueOf(phase)).append(',')
                                .append(csv(entry.activity)).append(',')
                                .append(csv(entry.category)).append(',')
                                .append(money(entry.laborCost)).append(',')
                                .append(String.valueOf(entry.numWorkers)).append(',')
                                .append(money(entry.materialCost)).append(',')
                                .append(money(entry.equipmentCost)).append(',')
                                .append(money(entry.miscCost)).append(',')
                                .append(csv(entry.notes)).append(',')
                                .append(money(entry.getTotal())).append('\n');
                    }
                }
            }
            ExportFileHelper.publishToDownloads(this, file);
            Toast.makeText(this, "Saved to Downloads/TomatoApp: " + file.getName(), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Error exporting CSV: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private static String money(double value) {
        return String.format(Locale.US, "%.2f", value);
    }

    private static String pdfMoney(double value) {
        return String.format(Locale.US, "%,.2f", value);
    }

    private static String pdfCost(double value) {
        return value == 0d ? "\u2013" : pdfMoney(value);
    }

    private static String csv(String value) {
        if (value == null) return "";
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private static String isoDay(String value) {
        if (value == null) return "";
        String text = value.trim();
        if (text.length() >= 10 && text.charAt(4) == '-' && text.charAt(7) == '-') {
            String day = text.substring(0, 10);
            for (int i = 0; i < 10; i++) {
                if (i == 4 || i == 7) continue;
                char c = day.charAt(i);
                if (c < '0' || c > '9') return text;
            }
            return day;
        }
        return text;
    }

    private final class ExpensePdf {
        final PdfDocument document;
        final TextPaint textPaint = textPaint(9, false);
        final TextPaint boldPaint = textPaint(9, true);
        final Paint headerBg = new Paint();
        PdfDocument.Page page;
        Canvas canvas;
        int pageNumber;
        float y;
        boolean tableOpen;

        ExpensePdf(PdfDocument document) {
            this.document = document;
            headerBg.setColor(0xFFE0E0E0);
            startPage();
        }

        void startPage() {
            pageNumber++;
            page = document.startPage(new PdfDocument.PageInfo.Builder(
                    PDF_WIDTH, PDF_HEIGHT, pageNumber).create());
            canvas = page.getCanvas();
            y = PDF_MARGIN;
            if (tableOpen) drawHeader();
        }

        void newPage() {
            document.finishPage(page);
            startPage();
        }

        void line(String text, int size, boolean bold) {
            TextPaint paint = textPaint(size, bold);
            if (y + size + 8 > PDF_HEIGHT - PDF_MARGIN) newPage();
            canvas.drawText(text == null ? "" : text, PDF_MARGIN, y + size, paint);
            y += size + 6;
        }

        void ensureRow() {
            if (y + 16 > PDF_HEIGHT - PDF_MARGIN) newPage();
        }

        void drawHeader() {
            tableOpen = false;
            if (y + 28 > PDF_HEIGHT - PDF_MARGIN) {
                document.finishPage(page);
                pageNumber++;
                page = document.startPage(new PdfDocument.PageInfo.Builder(
                        PDF_WIDTH, PDF_HEIGHT, pageNumber).create());
                canvas = page.getCanvas();
                y = PDF_MARGIN;
            }
            float top = y;
            float bottom = top + 16;
            canvas.drawRect(PDF_MARGIN, top, PDF_WIDTH - PDF_MARGIN, bottom, headerBg);
            float x = PDF_MARGIN;
            for (int i = 0; i < PDF_HEADERS.length; i++) {
                String shown = fit(PDF_HEADERS[i], PDF_WIDTHS[i] - 2 * PDF_PAD, boldPaint);
                float textWidth = boldPaint.measureText(shown);
                canvas.drawText(shown, textLeft(x, PDF_WIDTHS[i], textWidth, PDF_ALIGN[i]), bottom - 4, boldPaint);
                x += PDF_WIDTHS[i];
            }
            y = bottom + 4;
            tableOpen = true;
        }

        void drawRow(String[] values, boolean bold) {
            TextPaint paint = bold ? boldPaint : textPaint;
            float x = PDF_MARGIN;
            for (int i = 0; i < values.length && i < PDF_WIDTHS.length; i++) {
                String text = values[i] == null ? "" : values[i];
                String shown = fit(text, PDF_WIDTHS[i] - 2 * PDF_PAD, paint);
                float textWidth = paint.measureText(shown);
                canvas.drawText(shown, textLeft(x, PDF_WIDTHS[i], textWidth, PDF_ALIGN[i]), y + 11, paint);
                x += PDF_WIDTHS[i];
            }
            y += 14;
        }

        float textLeft(float x, float columnWidth, float textWidth, int alignment) {
            if (alignment == PDF_RIGHT) return x + columnWidth - PDF_PAD - textWidth;
            if (alignment == PDF_CENTER) return x + (columnWidth - textWidth) / 2f;
            return x + PDF_PAD;
        }

        String fit(String text, float width, TextPaint paint) {
            if (paint.measureText(text) <= width) return text;
            String ellipsis = "...";
            int end = text.length();
            while (end > 0 && paint.measureText(text.substring(0, end) + ellipsis) > width) end--;
            return (end == 0 ? "" : text.substring(0, end)) + ellipsis;
        }
    }

    private static TextPaint textPaint(int size, boolean bold) {
        TextPaint paint = new TextPaint();
        paint.setTextSize(size);
        paint.setFakeBoldText(bold);
        paint.setAntiAlias(true);
        paint.setColor(Color.BLACK);
        return paint;
    }

}
