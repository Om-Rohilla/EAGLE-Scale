package com.eaglescale.workloads;

import java.util.Random;

/**
 * Periodic Workload: Regular sine wave pattern for 4 hours.
 * Tests steady-state predictive accuracy.
 */
public class PeriodicWorkload {
    private Random random = new Random(42);

    public double getArrivalRate(double timeSeconds) {
        // 30-minute period sine wave
        double period = 1800.0;
        double base = 3000;
        double amplitude = 2500;
        double noise = random.nextGaussian() * 150;
        return Math.max(100,
            base + amplitude * Math.sin(2 * Math.PI * timeSeconds / period) + noise);
    }

    public double getDurationSeconds() { return 14400; } // 4 hours
    public String getName() { return "periodic"; }
}
