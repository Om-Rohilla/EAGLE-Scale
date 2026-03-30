package com.eaglescale.policies;

import com.eaglescale.utils.MetricsCollector;
import java.util.List;

/**
 * Kubernetes HPA-Style Policy (Baseline 2).
 * Mimics Kubernetes Horizontal Pod Autoscaler behavior.
 * Target: 70% CPU utilization, with 5-minute cooldowns.
 */
public class KubernetesHPAPolicy {
    private static final double TARGET_UTILIZATION = 0.70;
    private static final double CAPACITY_PER_POD = 500.0;
    private static final int SCALE_UP_COOLDOWN = 4;          // 1 min (4 × 15s)
    private static final int SCALE_DOWN_COOLDOWN = 20;        // 5 min (20 × 15s) — K8s default
    private static final double TOLERANCE = 0.10;             // 10% tolerance band

    private int activePods = 2;
    private int cooldownRemaining = 0;
    private boolean lastActionWasScaleDown = false;

    /**
     * HPA decision logic: desiredReplicas = ceil(currentReplicas * (currentUtil / targetUtil))
     */
    public int decide(double currentLoad, List<Double> history, MetricsCollector metrics) {
        if (cooldownRemaining > 0) {
            cooldownRemaining--;
            return activePods;
        }

        double currentCapacity = activePods * CAPACITY_PER_POD;
        double utilization = currentCapacity > 0 ? currentLoad / currentCapacity : 1.0;

        // K8s HPA formula
        double ratio = utilization / TARGET_UTILIZATION;

        // Don't scale if within tolerance band
        if (Math.abs(ratio - 1.0) < TOLERANCE) {
            return activePods;
        }

        int desiredPods = (int) Math.ceil(activePods * ratio);
        desiredPods = Math.max(1, desiredPods);

        if (desiredPods != activePods) {
            boolean scalingDown = desiredPods < activePods;
            activePods = desiredPods;
            cooldownRemaining = scalingDown ? SCALE_DOWN_COOLDOWN : SCALE_UP_COOLDOWN;
            lastActionWasScaleDown = scalingDown;
            metrics.incrementScalingActions();
        }

        return activePods;
    }

    public int getActiveVMs() { return activePods; }
    public double getCapacity() { return activePods * CAPACITY_PER_POD; }
    public String getName() { return "kubernetes_hpa"; }
}
