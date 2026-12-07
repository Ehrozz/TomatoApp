package com.android.tomatoapp.financial.ui;

import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.android.tomatoapp.R;
import com.android.tomatoapp.core.network.LocalDataManager;
import com.android.tomatoapp.core.ui.BaseBottomNavActivity;
import com.android.tomatoapp.financial.data.DailyExpenseEntity;
import com.android.tomatoapp.financial.data.DailyExpenseMath;
import com.android.tomatoapp.financial.data.HarvestLogEntity;
import com.android.tomatoapp.settings.data.SettingsPreferences;

import org.json.JSONObject;

/**
 * Finance history for one work program: harvest picks listed above daily expense days.
 */
public class DailyExpensesHistoryActivity extends BaseBottomNavActivity {

    private static final String TAG = "DailyExpensesHistoryActivity";
    private static final int TYPE_SECTION = 0;
    private static final int TYPE_HARVEST = 1;
    private static final int TYPE_EXPENSE = 2;

    private RecyclerView recyclerView;
    private TextView emptyState;
    private TextView headerText;
    private String programId;
    private String cultivar;
    private DatabaseReference expensesRef;
    private FirebaseUser currentUser;
    private FinanceHistoryAdapter adapter;
    private final List<Object> rows = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_daily_expenses_history);

        setupBottomNavigation();

        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("Finance History");
        }

        programId = getIntent().getStringExtra("programId");
        cultivar = getIntent().getStringExtra("cultivar");

        currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null || programId == null) {
            finish();
            return;
        }

        recyclerView = findViewById(R.id.recyclerView);
        emptyState = findViewById(R.id.emptyState);
        headerText = findViewById(R.id.headerText);

        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        adapter = new FinanceHistoryAdapter(rows);
        recyclerView.setAdapter(adapter);

        expensesRef = FirebaseDatabase.getInstance()
                .getReference("users")
                .child(currentUser.getUid())
                .child("workPrograms")
                .child(programId)
                .child("dailyExpenses");

        loadFinanceHistory();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (currentUser != null && programId != null) {
            loadFinanceHistory();
        }
    }

    private void loadFinanceHistory() {
        if (currentUser == null || programId == null) return;
        final String uid = currentUser.getUid();

        new Thread(() -> {
            LocalDataManager ldm = LocalDataManager.getInstance(this);
            ldm.syncHarvestLogsFromFirebase(uid);
            List<HarvestEntry> harvests = buildHarvestEntries(
                    ldm.getHarvestLogsFromLocal(uid, programId));
            List<ExpenseEntry> expenses = buildEntriesFromLocal(
                    ldm.getDailyExpensesFromLocal(uid, programId));

            double expenseTotal = ldm.sumLocalDailyExpenses(uid, programId);
            double harvestKg = ldm.sumLocalHarvestKg(uid, programId);
            double harvestIncome = ldm.sumLocalHarvestIncome(uid, programId);

            runOnUiThread(() -> {
                if (isFinishing()) return;
                updateHeader(expenseTotal, harvests.size(), harvestKg, harvestIncome);
                rebuildRows(harvests, expenses);
            });

            if (!LocalDataManager.isOnline(this) || expensesRef == null) return;

            expensesRef.addListenerForSingleValueEvent(new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    ldm.syncDailyExpensesFromFirebase(uid);
                    List<ExpenseEntry> remoteExpenses = buildEntriesFromSnapshot(snapshot);
                    List<HarvestEntry> refreshedHarvests = buildHarvestEntries(
                            ldm.getHarvestLogsFromLocal(uid, programId));
                    double expenseSum = 0;
                    for (ExpenseEntry e : remoteExpenses) expenseSum += e.getTotal();
                    final double remoteExpenseTotal = expenseSum;
                    final double kg = ldm.sumLocalHarvestKg(uid, programId);
                    final double income = ldm.sumLocalHarvestIncome(uid, programId);
                    final List<ExpenseEntry> expensesForUi = remoteExpenses;
                    final List<HarvestEntry> harvestsForUi = refreshedHarvests;
                    runOnUiThread(() -> {
                        if (isFinishing()) return;
                        updateHeader(remoteExpenseTotal, harvestsForUi.size(), kg, income);
                        rebuildRows(harvestsForUi, expensesForUi);
                    });
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    Log.e(TAG, "Expense sync cancelled", error.toException());
                }
            });
        }).start();
    }

    private void updateHeader(double expenseTotal, int picks, double harvestKg, double harvestIncome) {
        if (headerText == null) return;
        String name = cultivar != null ? cultivar : "Program";
        headerText.setText(String.format(Locale.getDefault(),
                "%s\nExpenses ₱%,.0f · Harvest %d picks / %,.1f kg · Income ₱%,.0f",
                name, expenseTotal, picks, harvestKg, harvestIncome));
    }

    private void rebuildRows(List<HarvestEntry> harvests, List<ExpenseEntry> expenses) {
        rows.clear();
        if (harvests != null && !harvests.isEmpty()) {
            rows.add("Harvest logs (" + harvests.size() + ")");
            rows.addAll(harvests);
        }
        if (expenses != null && !expenses.isEmpty()) {
            rows.add("Daily expenses (" + expenses.size() + ")");
            rows.addAll(expenses);
        }
        adapter.notifyDataSetChanged();
        boolean empty = rows.isEmpty();
        recyclerView.setVisibility(empty ? View.GONE : View.VISIBLE);
        emptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (empty) {
            emptyState.setText("No harvest or expense logs yet");
        }
    }

    private List<HarvestEntry> buildHarvestEntries(List<HarvestLogEntity> logs) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        SimpleDateFormat displayFormat = SettingsPreferences.getDateFormatInstance(this);
        List<HarvestEntry> entries = new ArrayList<>();
        if (logs == null) return entries;
        for (HarvestLogEntity log : logs) {
            if (log == null || log.quantityKg <= 0) continue;
            String dateKey = log.harvestDate != null ? log.harvestDate : "";
            String display = dateKey;
            try {
                Date parsed = sdf.parse(dateKey);
                if (parsed != null) display = displayFormat.format(parsed);
            } catch (Exception ignored) {
            }
            entries.add(new HarvestEntry(
                    log.logId,
                    dateKey,
                    display,
                    log.quantityKg,
                    log.pricePerKg,
                    log.income > 0 ? log.income : log.quantityKg * Math.max(0, log.pricePerKg),
                    log.notes,
                    log.timestamp
            ));
        }
        Collections.sort(entries, (a, b) -> {
            int byDate = b.dateKey.compareTo(a.dateKey);
            if (byDate != 0) return byDate;
            return Long.compare(b.timestamp, a.timestamp);
        });
        return entries;
    }

    private List<ExpenseEntry> buildEntriesFromLocal(List<DailyExpenseEntity> rows) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        SimpleDateFormat displayFormat = SettingsPreferences.getDateFormatInstance(this);
        List<ExpenseEntry> entries = new ArrayList<>();
        for (DailyExpenseEntity row : rows) {
            if (row == null || row.dateKey == null) continue;
            if (row.dateKey.contains("_catchup_")) continue;
            try {
                Date expenseDate = sdf.parse(row.dateKey);
                if (expenseDate == null) continue;
                JSONObject root = new JSONObject(row.expensesJson == null ? "{}" : row.expensesJson);
                double laborCost = sumCategoryJson(root.opt("labor"), "totalCost");
                double materialCost = sumCategoryJson(root.opt("material"), "totalCost");
                double equipmentCost = sumEquipmentJson(root.opt("equipment"));
                double miscellaneousCost = sumCategoryJson(root.opt("miscellaneous"), "cost");
                final int[] totalWorkers = {0};
                DailyExpenseMath.forEachItem(root.opt("labor"), item ->
                        totalWorkers[0] += DailyExpenseMath.asInt(item.opt("numWorkers")));
                double total = laborCost + materialCost + equipmentCost + miscellaneousCost;
                if (total > 0) {
                    entries.add(new ExpenseEntry(
                            row.dateKey,
                            displayFormat.format(expenseDate),
                            laborCost,
                            materialCost,
                            equipmentCost,
                            miscellaneousCost,
                            totalWorkers[0]
                    ));
                }
            } catch (Exception e) {
                Log.e(TAG, "Error parsing local expense entry", e);
            }
        }
        sortEntriesNewestFirst(entries, sdf);
        return entries;
    }

    private static double sumCategoryJson(Object category, String costKey) {
        final double[] total = {0.0};
        DailyExpenseMath.forEachItem(category, item -> total[0] += DailyExpenseMath.asDouble(item.opt(costKey)));
        return total[0];
    }

    private static double sumEquipmentJson(Object equipment) {
        final double[] total = {0.0};
        DailyExpenseMath.forEachItem(equipment, item -> {
            if (DailyExpenseMath.asBoolean(item.opt("isOwned"), false)) return;
            double line = DailyExpenseMath.asDouble(item.opt("totalCost"));
            if (line <= 0) line = DailyExpenseMath.asDouble(item.opt("cost"));
            total[0] += line;
        });
        return total[0];
    }

    private List<ExpenseEntry> buildEntriesFromSnapshot(DataSnapshot snapshot) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        SimpleDateFormat displayFormat = SettingsPreferences.getDateFormatInstance(this);
        List<ExpenseEntry> entries = new ArrayList<>();
        for (DataSnapshot dateSnapshot : snapshot.getChildren()) {
            String dateKey = dateSnapshot.getKey();
            if (dateKey == null || dateKey.contains("_catchup_")) continue;
            try {
                Date expenseDate = sdf.parse(dateKey);
                if (expenseDate == null) continue;

                double laborCost = 0.0;
                double materialCost = 0.0;
                double equipmentCost = 0.0;
                double miscellaneousCost = 0.0;
                int totalWorkers = 0;

                if (dateSnapshot.hasChild("labor")) {
                    for (DataSnapshot laborSnapshot : dateSnapshot.child("labor").getChildren()) {
                        laborCost += DailyExpenseMath.asDouble(laborSnapshot.child("totalCost").getValue());
                        totalWorkers += DailyExpenseMath.asInt(laborSnapshot.child("numWorkers").getValue());
                    }
                }
                if (dateSnapshot.hasChild("material")) {
                    for (DataSnapshot materialSnapshot : dateSnapshot.child("material").getChildren()) {
                        materialCost += DailyExpenseMath.asDouble(materialSnapshot.child("totalCost").getValue());
                    }
                }
                if (dateSnapshot.hasChild("equipment")) {
                    for (DataSnapshot equipmentSnapshot : dateSnapshot.child("equipment").getChildren()) {
                        if (DailyExpenseMath.asBoolean(equipmentSnapshot.child("isOwned").getValue(), false)) continue;
                        double line = DailyExpenseMath.asDouble(equipmentSnapshot.child("totalCost").getValue());
                        if (line <= 0) line = DailyExpenseMath.asDouble(equipmentSnapshot.child("cost").getValue());
                        equipmentCost += line;
                    }
                }
                if (dateSnapshot.hasChild("miscellaneous")) {
                    for (DataSnapshot miscSnapshot : dateSnapshot.child("miscellaneous").getChildren()) {
                        miscellaneousCost += DailyExpenseMath.asDouble(miscSnapshot.child("cost").getValue());
                    }
                }

                double total = laborCost + materialCost + equipmentCost + miscellaneousCost;
                if (total > 0) {
                    entries.add(new ExpenseEntry(
                            dateKey,
                            displayFormat.format(expenseDate),
                            laborCost,
                            materialCost,
                            equipmentCost,
                            miscellaneousCost,
                            totalWorkers
                    ));
                }
            } catch (Exception e) {
                Log.e(TAG, "Error parsing expense entry", e);
            }
        }
        sortEntriesNewestFirst(entries, sdf);
        return entries;
    }

    private static void sortEntriesNewestFirst(List<ExpenseEntry> entries, SimpleDateFormat sdf) {
        Collections.sort(entries, (e1, e2) -> {
            try {
                Date d1 = sdf.parse(e1.dateKey);
                Date d2 = sdf.parse(e2.dateKey);
                if (d1 != null && d2 != null) {
                    return d2.compareTo(d1);
                }
            } catch (Exception ignored) {
            }
            return 0;
        });
    }

    private static class HarvestEntry {
        final String logId;
        final String dateKey;
        final String displayDate;
        final double quantityKg;
        final double pricePerKg;
        final double income;
        final String notes;
        final long timestamp;

        HarvestEntry(String logId, String dateKey, String displayDate, double quantityKg,
                     double pricePerKg, double income, String notes, long timestamp) {
            this.logId = logId;
            this.dateKey = dateKey != null ? dateKey : "";
            this.displayDate = displayDate;
            this.quantityKg = quantityKg;
            this.pricePerKg = pricePerKg;
            this.income = income;
            this.notes = notes;
            this.timestamp = timestamp;
        }
    }

    private static class ExpenseEntry {
        String dateKey;
        String displayDate;
        double laborCost;
        double materialCost;
        double equipmentCost;
        double miscellaneousCost;
        int numWorkers;

        ExpenseEntry(String dateKey, String displayDate, double laborCost, double materialCost,
                     double equipmentCost, double miscellaneousCost, int numWorkers) {
            this.dateKey = dateKey;
            this.displayDate = displayDate;
            this.laborCost = laborCost;
            this.materialCost = materialCost;
            this.equipmentCost = equipmentCost;
            this.miscellaneousCost = miscellaneousCost;
            this.numWorkers = numWorkers;
        }

        double getTotal() {
            return laborCost + materialCost + equipmentCost + miscellaneousCost;
        }
    }

    private class FinanceHistoryAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private final List<Object> items;
        private final Set<Integer> expandedExpensePositions = new HashSet<>();

        FinanceHistoryAdapter(List<Object> items) {
            this.items = items;
        }

        @Override
        public int getItemViewType(int position) {
            Object row = items.get(position);
            if (row instanceof String) return TYPE_SECTION;
            if (row instanceof HarvestEntry) return TYPE_HARVEST;
            return TYPE_EXPENSE;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LayoutInflater inflater = LayoutInflater.from(parent.getContext());
            if (viewType == TYPE_SECTION) {
                return new SectionViewHolder(inflater.inflate(
                        R.layout.item_finance_section_header, parent, false));
            }
            if (viewType == TYPE_HARVEST) {
                return new HarvestViewHolder(inflater.inflate(
                        R.layout.item_harvest_log_history, parent, false));
            }
            return new ExpenseViewHolder(inflater.inflate(
                    R.layout.item_daily_expense_history, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            Object row = items.get(position);
            if (holder instanceof SectionViewHolder && row instanceof String) {
                ((SectionViewHolder) holder).title.setText((String) row);
                return;
            }
            if (holder instanceof HarvestViewHolder && row instanceof HarvestEntry) {
                HarvestEntry entry = (HarvestEntry) row;
                HarvestViewHolder h = (HarvestViewHolder) holder;
                h.dateText.setText(entry.displayDate);
                h.incomeText.setText(String.format(Locale.getDefault(), "₱%,.2f", entry.income));
                h.detailText.setText(String.format(Locale.getDefault(),
                        "%,.2f kg × ₱%,.2f/kg", entry.quantityKg, entry.pricePerKg));
                if (entry.notes != null && !entry.notes.trim().isEmpty()) {
                    h.notesText.setVisibility(View.VISIBLE);
                    h.notesText.setText(entry.notes.trim());
                } else {
                    h.notesText.setVisibility(View.GONE);
                }
                return;
            }
            if (holder instanceof ExpenseViewHolder && row instanceof ExpenseEntry) {
                ExpenseEntry entry = (ExpenseEntry) row;
                ExpenseViewHolder eh = (ExpenseViewHolder) holder;
                boolean isExpanded = expandedExpensePositions.contains(position);

                eh.dateText.setText(entry.displayDate);
                eh.totalTextSummary.setText(String.format(Locale.getDefault(), "₱%,.2f", entry.getTotal()));
                eh.laborText.setText(String.format(Locale.getDefault(), "₱%,.2f", entry.laborCost));
                eh.materialText.setText(String.format(Locale.getDefault(), "₱%,.2f", entry.materialCost));
                eh.equipmentText.setText(String.format(Locale.getDefault(), "₱%,.2f", entry.equipmentCost));
                eh.miscellaneousText.setText(String.format(Locale.getDefault(), "₱%,.2f", entry.miscellaneousCost));

                if (entry.laborCost > 0 && entry.numWorkers > 0) {
                    eh.workersText.setText(String.format(Locale.getDefault(), "%d worker(s)", entry.numWorkers));
                    eh.workersText.setVisibility(isExpanded ? View.VISIBLE : View.GONE);
                } else {
                    eh.workersText.setVisibility(View.GONE);
                }

                eh.detailsContainer.setVisibility(isExpanded ? View.VISIBLE : View.GONE);
                eh.expandIcon.setText(isExpanded ? "▼" : "▶");

                eh.headerLayout.setOnClickListener(v -> {
                    int adapterPosition = eh.getAdapterPosition();
                    if (adapterPosition == RecyclerView.NO_POSITION) return;
                    if (expandedExpensePositions.contains(adapterPosition)) {
                        expandedExpensePositions.remove(adapterPosition);
                    } else {
                        expandedExpensePositions.add(adapterPosition);
                    }
                    notifyItemChanged(adapterPosition);
                });
            }
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class SectionViewHolder extends RecyclerView.ViewHolder {
            final TextView title;

            SectionViewHolder(@NonNull View itemView) {
                super(itemView);
                title = itemView.findViewById(R.id.sectionTitle);
            }
        }

        class HarvestViewHolder extends RecyclerView.ViewHolder {
            final TextView dateText;
            final TextView incomeText;
            final TextView detailText;
            final TextView notesText;

            HarvestViewHolder(@NonNull View itemView) {
                super(itemView);
                dateText = itemView.findViewById(R.id.harvestDateText);
                incomeText = itemView.findViewById(R.id.harvestIncomeText);
                detailText = itemView.findViewById(R.id.harvestDetailText);
                notesText = itemView.findViewById(R.id.harvestNotesText);
            }
        }

        class ExpenseViewHolder extends RecyclerView.ViewHolder {
            LinearLayout headerLayout;
            TextView dateText;
            TextView totalTextSummary;
            TextView expandIcon;
            LinearLayout detailsContainer;
            TextView laborText;
            TextView materialText;
            TextView equipmentText;
            TextView miscellaneousText;
            TextView workersText;

            ExpenseViewHolder(@NonNull View itemView) {
                super(itemView);
                headerLayout = itemView.findViewById(R.id.headerLayout);
                dateText = itemView.findViewById(R.id.dateText);
                totalTextSummary = itemView.findViewById(R.id.totalTextSummary);
                expandIcon = itemView.findViewById(R.id.expandIcon);
                detailsContainer = itemView.findViewById(R.id.detailsContainer);
                laborText = itemView.findViewById(R.id.laborText);
                materialText = itemView.findViewById(R.id.materialText);
                equipmentText = itemView.findViewById(R.id.equipmentText);
                miscellaneousText = itemView.findViewById(R.id.miscellaneousText);
                workersText = itemView.findViewById(R.id.workersText);
            }
        }
    }
}
