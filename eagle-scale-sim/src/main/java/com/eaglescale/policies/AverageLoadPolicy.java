package com.eaglescale.policies;

import com.eaglescale.engines.PolynomialPredictor;
import com.eaglescale.utils.MetricsCollector;
import java.util.List;

/**
 * Reactive Average Load Policy (Baseline 1).
 * Simple reactive scaling: scales based on current average CPU utilization.
 * No prediction — purely reactive.
 */
public class AverageLoadPolicy {
    private static final double SCALE_UP_THRESHOLD = 0.70;   // Scale up at 70% CPU
    private static final double SCALE_DOWN_THRESHOLD = 0.30;  // Scale down at 30% CPU
    private static final double CAPACITY_PER_VM = 500.0;      // req/s per VM
    private static final int COOLDOWN_INTERVALS = 4;           // 1 min cooldown (4 × 15s)

    private int activeVMs = 2;
    private int cooldownRemaining = 0;

    /**
     * Make scaling decision based on current utilization.
     * @param currentLoad Current arrival rate
     * @param history Not used (reactive only)
     * @param metrics Metrics collector
     * @return Number of active VMs after decision
     */
    public int decide(double currentLoad, List<Double> history, MetricsCollector metrics) {
        if (cooldownRemaining > 0) {
            cooldownRemaining--;
            return activeVMs;
        }

        double currentCapacity = activeVMs * CAPACITY_PER_VM;
        double utilization = currentCapacity > 0 ? currentLoad / currentCapacity : 1.0;

        if (utilization > SCALE_UP_THRESHOLD) {
            // Scale up: add enough VMs to bring utilization to 50%
            int needed = (int) Math.ceil(currentLoad / (CAPACITY_PER_VM * 0.50));
            activeVMs = Math.max(activeVMs + 1, needed);
            cooldownRemaining = COOLDOWN_INTERVALS;
            metrics.incrementScalingActions();
        } else if (utilization < SCALE_DOWN_THRESHOLD && activeVMs > 1) {
            activeVMs = Math.max(1, activeVMs - 1);
            cooldownRemaining = COOLDOWN_INTERVALS;
            metrics.incrementScalingActions();
        }

        return activeVMs;
    }

    public int getActiveVMs() { return activeVMs; }
    public double getCapacity() { return activeVMs * CAPACITY_PER_VM; }
    public String getName() { return "average_load"; }
}
