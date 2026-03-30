package com.eaglescale.workloads;

import java.util.Random;

/**
 * Unpredictable Workload: Random bursts and drops for 2 hours.
 * Tests resilience to chaotic traffic patterns.
 */
public class UnpredictableWorkload {
    private Random random = new Random(42);
    private double lastRate = 2000;

    public double getArrivalRate(double timeSeconds) {
        // Random walk with occasional jumps
        double change = random.nextGaussian() * 300;

        // 5% chance of random burst (3x-5x current)
        if (random.nextDouble() < 0.05) {
            change = lastRate * (2 + random.nextDouble() * 2);
        }
        // 3% chance of random drop (to 20%-40% of current)
        else if (random.nextDouble() < 0.03) {
            change = -lastRate * (0.6 + random.nextDouble() * 0.2);
        }

        lastRate = Math.max(200, Math.min(15000, lastRate + change));
        return lastRate;
    }

    public double getDurationSeconds() { return 7200; } // 2 hours
    public String getName() { return "unpredictable"; }
}
