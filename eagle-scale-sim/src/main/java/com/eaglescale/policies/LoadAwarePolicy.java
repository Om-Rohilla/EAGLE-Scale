package com.eaglescale.policies;

import com.eaglescale.engines.PolynomialPredictor;
import com.eaglescale.utils.MetricsCollector;
import java.util.List;

/**
 * Load-Aware Predictive Policy (Base Paper).
 * Uses polynomial regression to predict future load and pre-scales.
 * This is the paper we are IMPROVING upon.
 */
public class LoadAwarePolicy {
    private static final double UREF = 0.80;               // Fixed utilization target
    private static final double CAPACITY_PER_VM = 500.0;
    private static final int PREDICTION_STEPS = 4;          // Predict 1 min ahead (4 × 15s)
    private static final int COOLDOWN_INTERVALS = 4;        // 1 min cooldown

    private final PolynomialPredictor predictor = new PolynomialPredictor();
    private int activeVMs = 2;
    private int cooldownRemaining = 0;

    /**
     * Make scaling decision using polynomial prediction.
     * @param currentLoad Current arrival rate
     * @param history Historical arrival rates
     * @param metrics Metrics collector
     * @return Number of active VMs after decision
     */
    public int decide(double currentLoad, List<Double> history, MetricsCollector metrics) {
        if (cooldownRemaining > 0) {
            cooldownRemaining--;
            return activeVMs;
        }

        // Predict future load
        double predicted = predictor.predict(history, PREDICTION_STEPS);
        metrics.recordPrediction(predicted, currentLoad);

        // Target capacity = predicted_load / U_ref
        double targetCapacity = predicted / UREF;
        int neededVMs = (int) Math.ceil(targetCapacity / CAPACITY_PER_VM);
        neededVMs = Math.max(1, neededVMs);

        if (neededVMs != activeVMs) {
            activeVMs = neededVMs;
            cooldownRemaining = COOLDOWN_INTERVALS;
            metrics.incrementScalingActions();
        }

        return activeVMs;
    }

    public int getActiveVMs() { return activeVMs; }
    public double getCapacity() { return activeVMs * CAPACITY_PER_VM; }
    public String getName() { return "load_aware"; }
}
