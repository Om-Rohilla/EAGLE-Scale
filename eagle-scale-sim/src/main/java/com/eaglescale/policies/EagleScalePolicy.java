package com.eaglescale.policies;

import com.eaglescale.engines.*;
import com.eaglescale.utils.MetricsCollector;
import java.util.List;

/**
 * EAGLE-Scale Full Framework Policy.
 * Combines all 5 engines:
 *   1. Hybrid Predictor (LSTM + Polynomial)
 *   2. Cost Optimizer (Spot/Reserved/On-Demand)
 *   3. Container + VM Hybrid Support
 *   4. Anomaly Detection + Emergency Mode
 *   5. Adaptive Utilization Target
 *
 * This is OUR contribution — the complete EAGLE-Scale auto-scaler.
 */
public class EagleScalePolicy {
    // Engines
    private final HybridPredictor predictor;
    private final CostOptimizer costOptimizer = new CostOptimizer(3); // 3 reserved instances
    private final ContainerVMManager containerVmManager = new ContainerVMManager();
    private final AnomalyDetector anomalyDetector = new AnomalyDetector();
    private final AdaptiveUref adaptiveUref = new AdaptiveUref();

    private static final int PREDICTION_STEPS = 4;  // 1 min ahead
    private double previousLoad = 0;

    public EagleScalePolicy() {
        this(true);
    }

    public EagleScalePolicy(boolean useLstm) {
        predictor = new HybridPredictor(useLstm);
    }

    /**
     * Full EAGLE-Scale decision pipeline.
     * @param currentLoad Current arrival rate
     * @param history Historical arrival rates
     * @param simulationTime Current simulation time in seconds
     * @param metrics Metrics collector
     * @return Total resource units (VMs + containers) deployed
     */
    public int decide(double currentLoad, List<Double> history,
                      double simulationTime, MetricsCollector metrics) {

        // === STEP 1: Anomaly Detection ===
        AnomalyDetector.AnomalyResult anomaly = anomalyDetector.analyze(
            currentLoad, previousLoad, simulationTime);

        // === STEP 2: Adaptive U_ref ===
        double uref = adaptiveUref.compute(history, anomaly.status, "web");

        // === STEP 3: Hybrid Prediction ===
        double predicted = predictor.predict(history, PREDICTION_STEPS);

        // Update predictor with actual value for adaptive weighting
        if (previousLoad > 0) {
            predictor.updateWithActual(currentLoad);
        }

        // Record prediction vs actual
        metrics.recordPrediction(predicted, currentLoad);

        // === STEP 4: Emergency Override ===
        if (anomaly.emergency) {
            // During emergency: bypass predictions, scale to 3x current capacity
            predicted = currentLoad * anomalyDetector.getEmergencyMultiplier();
        }

        // === STEP 5: Container/VM Decision ===
        double rateOfChange = previousLoad > 0
            ? (currentLoad - previousLoad) / previousLoad : 0;

        ContainerVMManager.ResourceDecision resources = containerVmManager.decide(
            currentLoad, predicted / uref, rateOfChange * currentLoad, 15.0);

        // Record resource counts
        metrics.recordVmCount(resources.vmCount);
        metrics.recordContainerCount(resources.containerCount);

        // === STEP 6: Cost Optimization ===
        CostOptimizer.InstanceMix costMix = costOptimizer.optimize(predicted, currentLoad);
        metrics.addCost(costMix.hourlyCost / 240.0); // Per-interval cost (15s intervals)

        // Scaling action tracking
        metrics.incrementScalingActions();

        previousLoad = currentLoad;

        return resources.totalUnits();
    }

    /**
     * Get current total capacity across VMs and containers.
     */
    public double getCapacity() {
        return containerVmManager.getTotalCapacity();
    }

    /**
     * Get the polynomial-only prediction for comparison metrics.
     */
    public double getBaselinePrediction(List<Double> history) {
        return predictor.getPolyPrediction(history, PREDICTION_STEPS);
    }

    public String getName() { return "eagle_scale"; }
    public boolean isEmergencyMode() { return anomalyDetector.isEmergencyMode(); }
}
