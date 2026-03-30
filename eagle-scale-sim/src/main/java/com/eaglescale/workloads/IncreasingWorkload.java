package com.eaglescale.workloads;

import java.util.Random;

/**
 * Increasing Workload: Linearly increasing load for 1 hour.
 * Tests how well auto-scalers handle sustained growth.
 */
public class IncreasingWorkload {
    private Random random = new Random(42);

    public double getArrivalRate(double timeSeconds) {
        double baseRate = 500;
        double growthRate = 5.0; // +5 requests/sec every second
        double noise = random.nextGaussian() * 100;
        return Math.max(100, baseRate + growthRate * timeSeconds + noise);
    }

    public double getDurationSeconds() { return 3600; } // 1 hour
    public String getName() { return "increasing"; }
}
