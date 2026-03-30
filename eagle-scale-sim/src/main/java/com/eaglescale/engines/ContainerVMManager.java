package com.eaglescale.engines;

/**
 * Engine 3: Container + VM Hybrid Support.
 * Containers handle rapid burst scaling (2-5s spin-up).
 * VMs handle sustained heavy loads (45-90s spin-up).
 *
 * Decision logic:
 *   - Rate of change high → deploy containers (fast)
 *   - Sustained high load → migrate to VMs (cost-effective)
 *   - Low load → containers only (scale-to-zero possible)
 */
public class ContainerVMManager {
    // Capacity per unit
    private static final double CONTAINER_CAPACITY = 200.0;  // req/s per container
    private static final double VM_CAPACITY = 500.0;          // req/s per VM

    // Spin-up times (seconds)
    private static final double CONTAINER_SPINUP = 3.0;
    private static final double VM_SPINUP = 60.0;

    // Cost multipliers (per hour)
    private static final double CONTAINER_COST = 0.005;  // Cheaper per unit
    private static final double VM_COST = 0.03;           // More expensive

    // State
    private int activeContainers = 0;
    private int activeVMs = 2; // Start with 2 baseline VMs
    private double sustainedHighLoadTime = 0;

    // Threshold for "sustained" high load (seconds)
    private static final double SUSTAINED_THRESHOLD = 300; // 5 minutes

    /**
     * Compute optimal container/VM mix based on current state.
     * @param currentLoad Current arrival rate
     * @param predictedLoad Predicted arrival rate
     * @param rateOfChange Rate of load change (dλ/dt)
     * @param deltaTime Time since last decision (seconds)
     * @return ResourceDecision with container and VM counts
     */
    public ResourceDecision decide(double currentLoad, double predictedLoad,
                                    double rateOfChange, double deltaTime) {
        double targetLoad = Math.max(currentLoad, predictedLoad);
        double existingCapacity = activeVMs * VM_CAPACITY + activeContainers * CONTAINER_CAPACITY;

        // Track sustained high load
        double utilization = existingCapacity > 0 ? currentLoad / existingCapacity : 1.0;
        if (utilization > 0.70) {
            sustainedHighLoadTime += deltaTime;
        } else {
            sustainedHighLoadTime = Math.max(0, sustainedHighLoadTime - deltaTime * 0.5);
        }

        // DECISION LOGIC
        int newContainers = activeContainers;
        int newVMs = activeVMs;

        double deficit = targetLoad * 1.15 - existingCapacity; // 15% headroom

        if (deficit > 0) {
            // Need more capacity
            if (Math.abs(rateOfChange) > 500 || deficit > VM_CAPACITY * 2) {
                // Rapid change or big deficit → containers first (fast spin-up)
                int containersNeeded = (int) Math.ceil(deficit / CONTAINER_CAPACITY);
                newContainers += containersNeeded;
            } else {
                // Gradual increase → add VM (more cost-effective long term)
                int vmsNeeded = (int) Math.ceil(deficit / VM_CAPACITY);
                newVMs += vmsNeeded;
            }
        } else if (deficit < -VM_CAPACITY) {
            // Over-provisioned → scale down
            double excess = -deficit;
            // Remove containers first (faster to remove)
            int containersToRemove = Math.min(activeContainers,
                (int)(excess / CONTAINER_CAPACITY));
            newContainers = activeContainers - containersToRemove;
            excess -= containersToRemove * CONTAINER_CAPACITY;

            // Remove VMs if still excess (but keep minimum 1)
            if (excess > VM_CAPACITY) {
                int vmsToRemove = Math.min(activeVMs - 1,
                    (int)(excess / VM_CAPACITY));
                newVMs = activeVMs - vmsToRemove;
            }
        }

        // CONSOLIDATION: If containers running for too long, migrate to VMs
        if (sustainedHighLoadTime > SUSTAINED_THRESHOLD && newContainers > 3) {
            // Convert groups of containers to VMs
            int containerGroups = newContainers / 3; // ~3 containers ≈ 1 VM capacity-wise
            int toConvert = Math.min(containerGroups, 2); // Convert max 2 at a time
            newVMs += toConvert;
            newContainers -= toConvert * 3;
            sustainedHighLoadTime = 0; // Reset timer
        }

        // Safety minimums
        newVMs = Math.max(1, newVMs);
        newContainers = Math.max(0, newContainers);

        // Compute cost
        double hourlyCost = newVMs * VM_COST + newContainers * CONTAINER_COST;

        // Determine spinup delay for new resources
        double spinupDelay = 0;
        if (newContainers > activeContainers) spinupDelay = CONTAINER_SPINUP;
        if (newVMs > activeVMs) spinupDelay = Math.max(spinupDelay, VM_SPINUP);

        // Update state
        activeContainers = newContainers;
        activeVMs = newVMs;

        return new ResourceDecision(newVMs, newContainers, hourlyCost, spinupDelay);
    }

    public int getActiveVMs() { return activeVMs; }
    public int getActiveContainers() { return activeContainers; }
    public double getTotalCapacity() {
        return activeVMs * VM_CAPACITY + activeContainers * CONTAINER_CAPACITY;
    }

    /**
     * Data class for resource decisions.
     */
    public static class ResourceDecision {
        public final int vmCount;
        public final int containerCount;
        public final double hourlyCost;
        public final double spinupDelay;

        public ResourceDecision(int vmCount, int containerCount,
                               double hourlyCost, double spinupDelay) {
            this.vmCount = vmCount;
            this.containerCount = containerCount;
            this.hourlyCost = hourlyCost;
            this.spinupDelay = spinupDelay;
        }

        public int totalUnits() { return vmCount + containerCount; }

        @Override
        public String toString() {
            return String.format("VMs=%d, Containers=%d (delay=%.1fs, $%.4f/hr)",
                vmCount, containerCount, spinupDelay, hourlyCost);
        }
    }
}
