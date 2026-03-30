package com.eaglescale.engines;

/**
 * Engine 2: Cost-Optimized Instance Selection.
 * Selects the cheapest combination of Spot, Reserved, and On-Demand instances
 * to meet the required capacity while minimizing cost.
 *
 * Pricing model (per instance per hour):
 *   Spot:      $0.01  (can be revoked, used for burst capacity)
 *   Reserved:  $0.03  (committed, used for baseline)
 *   On-Demand: $0.10  (reliable, used for remaining capacity)
 */
public class CostOptimizer {
    // Instance capacity (requests per second per instance)
    private static final double CAPACITY_PER_INSTANCE = 500.0;

    // Pricing per instance per hour
    private static final double SPOT_PRICE = 0.01;
    private static final double RESERVED_PRICE = 0.03;
    private static final double ON_DEMAND_PRICE = 0.10;

    // Spot reliability (chance of NOT being revoked in a given hour)
    private static final double SPOT_RELIABILITY = 0.90;

    // Current reserved instances (long-term commitment)
    private int reservedInstances;

    public CostOptimizer(int initialReserved) {
        this.reservedInstances = initialReserved;
    }

    /**
     * Compute optimal instance mix to serve predicted load.
     * @param predictedLoad Predicted arrival rate (requests/second)
     * @param currentLoad Current actual load
     * @return InstanceMix with counts and cost
     */
    public InstanceMix optimize(double predictedLoad, double currentLoad) {
        // Total instances needed (with 20% headroom)
        int totalNeeded = (int) Math.ceil(
            Math.max(predictedLoad, currentLoad) * 1.2 / CAPACITY_PER_INSTANCE
        );
        totalNeeded = Math.max(1, totalNeeded);

        // Step 1: Use reserved instances first (already paid for)
        int reserved = Math.min(reservedInstances, totalNeeded);
        int remaining = totalNeeded - reserved;

        // Step 2: Fill with spot instances (cheap but unreliable)
        // Account for reliability: need extra to cover potential revocations
        int spotTarget = (int) Math.ceil(remaining * 0.6);
        int spotEffective = (int) (spotTarget * SPOT_RELIABILITY);
        remaining -= spotEffective;

        // Step 3: Cover remaining with on-demand (expensive but reliable)
        int onDemand = Math.max(0, remaining);
        // Always keep at least 1 on-demand for reliability
        if (onDemand == 0 && spotTarget > 0) {
            onDemand = 1;
            spotTarget = Math.max(0, spotTarget - 1);
        }

        // Compute hourly cost
        double hourlyCost = reserved * RESERVED_PRICE
                          + spotTarget * SPOT_PRICE
                          + onDemand * ON_DEMAND_PRICE;

        return new InstanceMix(reserved, spotTarget, onDemand, hourlyCost, totalNeeded);
    }

    /**
     * Baseline: all on-demand (for comparison).
     */
    public InstanceMix optimizeAllOnDemand(double predictedLoad) {
        int total = (int) Math.ceil(predictedLoad * 1.2 / CAPACITY_PER_INSTANCE);
        total = Math.max(1, total);
        double cost = total * ON_DEMAND_PRICE;
        return new InstanceMix(0, 0, total, cost, total);
    }

    public void setReservedInstances(int count) { this.reservedInstances = count; }

    /**
     * Data class for instance mix results.
     */
    public static class InstanceMix {
        public final int reserved;
        public final int spot;
        public final int onDemand;
        public final double hourlyCost;
        public final int totalInstances;

        public InstanceMix(int reserved, int spot, int onDemand,
                          double hourlyCost, int totalInstances) {
            this.reserved = reserved;
            this.spot = spot;
            this.onDemand = onDemand;
            this.hourlyCost = hourlyCost;
            this.totalInstances = totalInstances;
        }

        @Override
        public String toString() {
            return String.format("R=%d, S=%d, OD=%d (total=%d, $%.4f/hr)",
                reserved, spot, onDemand, totalInstances, hourlyCost);
        }
    }
}
