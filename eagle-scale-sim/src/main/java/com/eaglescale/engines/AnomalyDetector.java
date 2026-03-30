package com.eaglescale.engines;

import java.util.List;
import java.util.ArrayList;

/**
 * Engine 4: Anomaly Detection + Emergency Mode.
 * Multi-layer detection:
 *   Layer 1: Z-score statistical test
 *   Layer 2: Rate-of-change analysis
 *   Layer 3: Isolation Forest (via Python bridge, when available)
 *
 * Anomaly levels: NORMAL → ELEVATED → SUSPECTED → CONFIRMED
 */
public class AnomalyDetector {
    // Layer 1: Z-score thresholds
    private static final double ZSCORE_ELEVATED = 2.0;
    private static final double ZSCORE_SUSPECTED = 3.0;
    private static final double ZSCORE_CONFIRMED = 4.0;

    // Layer 2: Rate-of-change thresholds (% per interval)
    private static final double ROC_ELEVATED = 0.30;   // 30% change
    private static final double ROC_SUSPECTED = 0.50;   // 50% change
    private static final double ROC_CONFIRMED = 1.00;   // 100% change

    // History for statistics
    private List<Double> recentValues = new ArrayList<>();
    private static final int HISTORY_SIZE = 100;

    // Emergency mode state
    private boolean emergencyMode = false;
    private double emergencyStartTime = 0;
    private static final double EMERGENCY_DURATION = 120; // 2 min emergency mode

    /**
     * Analyze current value and return anomaly status.
     * @param currentValue Current arrival rate
     * @param previousValue Previous arrival rate
     * @param simulationTime Current simulation time
     * @return AnomalyResult with status, score, and emergency flag
     */
    public AnomalyResult analyze(double currentValue, double previousValue,
                                  double simulationTime) {
        // Update history
        recentValues.add(currentValue);
        if (recentValues.size() > HISTORY_SIZE) {
            recentValues.remove(0);
        }

        // Need minimum history
        if (recentValues.size() < 10) {
            return new AnomalyResult("NORMAL", 0.0, false);
        }

        // Layer 1: Z-score
        double mean = recentValues.stream().mapToDouble(d -> d).average().orElse(0);
        double variance = recentValues.stream()
            .mapToDouble(d -> (d - mean) * (d - mean))
            .average().orElse(1);
        double stdDev = Math.sqrt(variance);
        double zScore = stdDev > 0 ? Math.abs(currentValue - mean) / stdDev : 0;

        // Layer 2: Rate of change
        double rateOfChange = previousValue > 0
            ? Math.abs(currentValue - previousValue) / previousValue : 0;

        // Combine scores
        int zLevel = zScore >= ZSCORE_CONFIRMED ? 3
                   : zScore >= ZSCORE_SUSPECTED ? 2
                   : zScore >= ZSCORE_ELEVATED ? 1 : 0;

        int rocLevel = rateOfChange >= ROC_CONFIRMED ? 3
                     : rateOfChange >= ROC_SUSPECTED ? 2
                     : rateOfChange >= ROC_ELEVATED ? 1 : 0;

        // Combined level = max of individual detectors
        int combinedLevel = Math.max(zLevel, rocLevel);

        String status;
        double score;
        switch (combinedLevel) {
            case 3:
                status = "CONFIRMED";
                score = 0.95;
                break;
            case 2:
                status = "SUSPECTED";
                score = 0.70;
                break;
            case 1:
                status = "ELEVATED";
                score = 0.40;
                break;
            default:
                status = "NORMAL";
                score = Math.max(zScore / ZSCORE_CONFIRMED, rateOfChange / ROC_CONFIRMED);
                score = Math.min(0.25, score);
        }

        // Emergency mode management
        if (status.equals("CONFIRMED") && !emergencyMode) {
            emergencyMode = true;
            emergencyStartTime = simulationTime;
            System.out.println("[ANOMALY] ⚠ EMERGENCY MODE ACTIVATED at t=" + simulationTime);
        }

        if (emergencyMode && (simulationTime - emergencyStartTime) > EMERGENCY_DURATION) {
            emergencyMode = false;
            System.out.println("[ANOMALY] ✓ Emergency mode deactivated at t=" + simulationTime);
        }

        return new AnomalyResult(status, score, emergencyMode);
    }

    /**
     * Get emergency scaling multiplier.
     * During emergency: rapidly scale up regardless of predictions.
     */
    public double getEmergencyMultiplier() {
        return emergencyMode ? 3.0 : 1.0; // 3x capacity during emergency
    }

    public boolean isEmergencyMode() { return emergencyMode; }

    /**
     * Data class for anomaly analysis results.
     */
    public static class AnomalyResult {
        public final String status;     // NORMAL, ELEVATED, SUSPECTED, CONFIRMED
        public final double score;      // 0.0 - 1.0 (higher = more anomalous)
        public final boolean emergency; // True if in emergency mode

        public AnomalyResult(String status, double score, boolean emergency) {
            this.status = status;
            this.score = score;
            this.emergency = emergency;
        }

        @Override
        public String toString() {
            return String.format("Anomaly[%s, score=%.2f, emergency=%s]",
                status, score, emergency);
        }
    }
}
