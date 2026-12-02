package com.android.tomatoapp.analytics.data;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.android.tomatoapp.workprogram.data.WorkProgramEntity;

/**
 * Pure analytics calculations over WorkProgramEntity data.
 */
public class AnalyticsManager {

    public static class CultivarSummary {
        public final String cultivarName;
        public double totalArea;
        public double totalIncome;
        public double totalExpenses;
        public double totalAdjustedIncome;
        public double totalAdjustedExpenses;
        public double totalCompletionRate;
        public double totalCompletionWeight;
        public double totalYield; // Total kg harvested
        public double totalActualYield; // Total kg/hectare
        public double totalEstimatedYieldKg;
        public double totalEstimatedYieldPerHa;
        public int programCount;
        public double savedArea;
        public int savedCount;
        public int unsavedCount;

        public CultivarSummary(String cultivarName) {
            this.cultivarName = cultivarName;
        }

        public double getProfit() {
            return totalIncome - totalExpenses;
        }

        public double getAdjustedProfit() {
            return totalAdjustedIncome - totalAdjustedExpenses;
        }

        public double getIncomePerArea() {
            return totalArea > 0 ? totalIncome / totalArea : 0;
        }

        public double getProfitPerArea() {
            // Projected net income per hectare (Finance: projectedIncome - projectedExpenses).
            return totalArea > 0 ? getProfit() / totalArea : 0;
        }

        public double getAdjustedProfitPerArea() {
            return savedArea > 0 ? getAdjustedProfit() / savedArea : 0;
        }

        public double getAverageCompletionRate() {
            if (totalCompletionWeight > 0) {
                return totalCompletionRate / totalCompletionWeight;
            }
            return programCount > 0 ? totalCompletionRate / programCount : 0;
        }
        
        public double getAverageYield() {
            return programCount > 0 ? totalActualYield / programCount : 0;
        }
        
        public double getTotalYield() {
            return totalYield;
        }

        public double getAverageEstimatedYieldPerHa() {
            return programCount > 0 ? totalEstimatedYieldPerHa / programCount : 0;
        }
    }
    
    /**
     * Summary by season for research comparison.
     */
    public static class SeasonSummary {
        public final String season; // "on-season" or "off-season"
        public int programCount;
        public double totalArea;
        public double totalIncome;
        public double totalExpenses;
        public double totalAdjustedIncome;
        public double totalAdjustedExpenses;
        public double totalCompletionRate;
        public double totalCompletionWeight;
        public double totalYield;
        public double totalActualYield;
        public double totalEstimatedYieldKg;
        public double totalEstimatedYieldPerHa;
        public double savedArea;
        public int savedCount;
        public int unsavedCount;
        
        public SeasonSummary(String season) {
            this.season = season;
        }
        
        public double getProfit() {
            return totalIncome - totalExpenses;
        }

        public double getAdjustedProfit() {
            return totalAdjustedIncome - totalAdjustedExpenses;
        }
        
        public double getProfitPerArea() {
            // Projected net income per hectare (Finance: projectedIncome - projectedExpenses).
            return totalArea > 0 ? getProfit() / totalArea : 0;
        }
        
        public double getAverageCompletionRate() {
            if (totalCompletionWeight > 0) {
                return totalCompletionRate / totalCompletionWeight;
            }
            return programCount > 0 ? totalCompletionRate / programCount : 0;
        }
        
        public double getAverageYield() {
            return programCount > 0 ? totalActualYield / programCount : 0;
        }

        public double getAverageEstimatedYieldPerHa() {
            return programCount > 0 ? totalEstimatedYieldPerHa / programCount : 0;
        }
    }

    /**
     * Group work programs by cultivar and aggregate metrics.
     */
    public List<CultivarSummary> summarizeByCultivar(List<WorkProgramEntity> items) {
        Map<String, CultivarSummary> map = new HashMap<>();
        if (items == null) return new ArrayList<>();

        for (WorkProgramEntity e : items) {
            if (e == null || e.cultivarName == null) continue;
            CultivarSummary s = map.get(e.cultivarName);
            if (s == null) {
                s = new CultivarSummary(e.cultivarName);
                map.put(e.cultivarName, s);
            }
            s.totalArea += e.areaSize;
            s.totalIncome += e.projectedIncome;
            s.totalExpenses += e.projectedExpenses;
            FinanceSummary finance = FinanceSummary.of(e);
            if (finance.saved) {
                s.savedCount++;
                s.savedArea += e.areaSize;
                s.totalAdjustedIncome += finance.income;
                s.totalAdjustedExpenses += finance.expensesUsed;
            } else {
                s.unsavedCount++;
            }
            s.totalCompletionRate += e.completionRate * e.areaSize;
            s.totalCompletionWeight += e.areaSize;
            s.totalYield += e.totalYield;
            s.totalActualYield += e.actualYield;
            s.totalEstimatedYieldKg += e.estimatedYieldKg;
            s.totalEstimatedYieldPerHa += e.estimatedYieldPerHa;
            s.programCount++;
        }

        return new ArrayList<>(map.values());
    }
    
    /**
     * Group work programs by season and aggregate metrics for comparison.
     */
    public List<SeasonSummary> summarizeBySeason(List<WorkProgramEntity> items) {
        Map<String, SeasonSummary> map = new HashMap<>();
        if (items == null) return new ArrayList<>();
        
        for (WorkProgramEntity e : items) {
            if (e == null) continue;
            
            String season = e.season != null ? e.season : (e.isOffSeason ? "off-season" : "on-season");
            SeasonSummary s = map.get(season);
            if (s == null) {
                s = new SeasonSummary(season);
                map.put(season, s);
            }
            
            s.programCount++;
            s.totalArea += e.areaSize;
            s.totalIncome += e.projectedIncome;
            s.totalExpenses += e.projectedExpenses;
            FinanceSummary finance = FinanceSummary.of(e);
            if (finance.saved) {
                s.savedCount++;
                s.savedArea += e.areaSize;
                s.totalAdjustedIncome += finance.income;
                s.totalAdjustedExpenses += finance.expensesUsed;
            } else {
                s.unsavedCount++;
            }
            s.totalCompletionRate += e.completionRate * e.areaSize;
            s.totalCompletionWeight += e.areaSize;
            s.totalYield += e.totalYield;
            s.totalActualYield += e.actualYield;
            s.totalEstimatedYieldKg += e.estimatedYieldKg;
            s.totalEstimatedYieldPerHa += e.estimatedYieldPerHa;
        }
        
        return new ArrayList<>(map.values());
    }
    
    /**
     * Compare on-season vs off-season performance.
     * Returns a comparison object with key metrics.
     */
    public static class SeasonComparison {
        public SeasonSummary onSeason;
        public SeasonSummary offSeason;
        
        public double getProfitDifference() {
            if (onSeason == null || offSeason == null) return 0;
            return offSeason.getProfit() - onSeason.getProfit();
        }

        public double getAdjustedProfitDifference() {
            if (onSeason == null || offSeason == null) return 0;
            return offSeason.getAdjustedProfit() - onSeason.getAdjustedProfit();
        }
        
        public double getProfitDifferencePercent() {
            if (onSeason == null || onSeason.getProfit() == 0) return 0;
            return (getProfitDifference() / onSeason.getProfit()) * 100;
        }

        public double getAdjustedProfitDifferencePercent() {
            if (onSeason == null || onSeason.getAdjustedProfit() == 0) return 0;
            return (getAdjustedProfitDifference() / onSeason.getAdjustedProfit()) * 100;
        }
        
        public double getYieldDifference() {
            if (onSeason == null || offSeason == null) return 0;
            return offSeason.getAverageYield() - onSeason.getAverageYield();
        }
        
        public double getYieldDifferencePercent() {
            if (onSeason == null || onSeason.getAverageYield() == 0) return 0;
            return (getYieldDifference() / onSeason.getAverageYield()) * 100;
        }
    }
    
    /**
     * Create a season comparison from summaries.
     */
    public SeasonComparison compareSeasons(List<SeasonSummary> summaries) {
        SeasonComparison comparison = new SeasonComparison();
        
        for (SeasonSummary summary : summaries) {
            if ("on-season".equals(summary.season)) {
                comparison.onSeason = summary;
            } else if ("off-season".equals(summary.season)) {
                comparison.offSeason = summary;
            }
        }
        
        return comparison;
    }
}
