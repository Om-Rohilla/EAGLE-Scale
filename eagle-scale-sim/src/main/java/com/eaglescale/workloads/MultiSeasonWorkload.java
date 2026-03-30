package com.eaglescale.workloads;

import java.util.Random;

/**
 * Multi-Season Workload: 7-day simulation with daily + weekly patterns.
 * Mimics a typical web application with diurnal cycles.
 */
public class MultiSeasonWorkload {
    private Random random = new Random(42);

    public double getArrivalRate(double timeSeconds) {
        double hour = (timeSeconds / 3600.0) % 24;  // Hour of day
        int day = (int)(timeSeconds / 86400) % 7;    // Day of week (0=Mon)

        // Daily pattern: sine wave peaking at 2 PM
        double daily = 4000 + 3500 * Math.sin(
            2 * Math.PI * (hour - 6) / 24.0
        );

        // Weekly pattern: weekdays busy, weekends quiet
        double weeklyMultiplier = (day < 5) ? 1.2 : 0.7;

        double noise = random.nextGaussian() * 200;
        return Math.max(100, daily * weeklyMultiplier + noise);
    }

    public double getDurationSeconds() { return 7 * 86400; } // 7 days
    public String getName() { return "multiseason"; }
}
