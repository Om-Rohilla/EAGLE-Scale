package com.eaglescale.engines;

import java.util.List;

/**
 * Engine 5: Adaptive Utilization Reference (U_ref).
 * Dynamically adjusts the target CPU utilization threshold
 * based on workload trends, anomaly status, and application type.
 *
 * Formula: U_ref = BASE + dTrend + dAnomaly + dApp
 * Clamped to [MIN, MAX] range.
 */
public class AdaptiveUref {
    private static final double BASE = 0.80;
    private static final double MIN = 0.45;
    private static final double MAX = 0.95;

    /**
     * Compute adaptive utilization target.
     * @param lambdaHistory Recent arrival rate history
     * @param anomalyStatus Current anomaly status from AnomalyDetector
     * @param appType Application type: "web", "gaming", "batch"
     * @return Optimal U_ref value [0.45, 0.95]
     */
    public double compute(List<Double> lambdaHistory,
                          String anomalyStatus, String appType) {
        // Component 1: Trend adjustment
        double dTrend = computeTrendAdjustment(lambdaHistory);

        // Component 2: Anomaly adjustment
        double dAnomaly = switch (anomalyStatus) {
            case "CONFIRMED" -> -0.30;  // Very conservative during confirmed anomaly
            case "SUSPECTED" -> -0.10;
            case "ELEVATED"  -> -0.05;
            default -> 0.00;            // NORMAL — no adjustment
        };

        // Component 3: Application type adjustment
        double dApp = switch (appType) {
            case "gaming" -> -0.25;     // Gaming: needs low latency headroom
            case "batch"  ->  0.15;     // Batch: can tolerate higher utilization
            default -> 0.00;            // "web" — standard
        };

        double uref = BASE + dTrend + dAnomaly + dApp;
        return Math.max(MIN, Math.min(MAX, uref));
    }

    /**
     * Compute trend-based adjustment using linear regression slope.
     * Rising trend → lower U_ref (prepare headroom)
     * Falling trend → higher U_ref (save resources)
     */
    private double computeTrendAdjustment(List<Double> history) {
        if (history.size() < 5) return 0.0;

        int n = Math.min(20, history.size());
        List<Double> recent = history.subList(history.size() - n, history.size());

        // Simple linear regression for slope
        double sumX = 0, sumY = 0, sumXY = 0, sumX2 = 0;
        for (int i = 0; i < n; i++) {
            sumX += i;
            sumY += recent.get(i);
            sumXY += i * recent.get(i);
            sumX2 += i * i;
        }
        double denominator = n * sumX2 - sumX * sumX;
        if (denominator == 0) return 0.0;

        double slope = (n * sumXY - sumX * sumY) / denominator;
        double mean = sumY / n;
        double trendRatio = (mean > 0) ? slope / mean : 0;

        // Map trend to adjustment
        if (trendRatio > 0.05) return -0.15;       // Strong uptrend → big headroom
        if (trendRatio > 0.01) return -0.05;        // Mild uptrend → small headroom
        if (trendRatio >= -0.01) return 0.00;       // Stable → no change
        if (trendRatio >= -0.05) return 0.05;       // Mild downtrend → save resources
        return 0.10;                                 // Strong downtrend → max savings
    }
}
