package com.eaglescale.workloads;

import java.util.Random;

/**
 * Flash Crowd Workload: Sudden 10x traffic spike (e.g., viral event, sale launch).
 * 3 phases: stable → spike → recovery. Duration: ~1 hour.
 */
public class FlashCrowdWorkload {
    private Random random = new Random(42);

    public double getArrivalRate(double timeSeconds) {
        double noise = random.nextGaussian() * 50;

        // Phase 1: Stable (0-1800s = 0-30 min)
        if (timeSeconds < 1800) {
            return Math.max(100, 1000 + noise);
        }
        // Phase 2: Spike (1800-2400s = 30-40 min) — 10x surge
        else if (timeSeconds < 2400) {
            double spikeFactor = 1.0 - Math.exp(-(timeSeconds - 1800) / 60.0);
            return Math.max(100, 1000 + 9000 * spikeFactor + random.nextGaussian() * 500);
        }
        // Phase 3: Decay (2400-3000s = 40-50 min)
        else if (timeSeconds < 3000) {
            double decay = Math.exp(-(timeSeconds - 2400) / 120.0);
            return Math.max(100, 1000 + 9000 * decay + random.nextGaussian() * 300);
        }
        // Phase 4: Recovery (3000-3600s = 50-60 min)
        else {
            return Math.max(100, 1000 + noise);
        }
    }

    public double getDurationSeconds() { return 3600; }
    public String getName() { return "flashcrowd"; }
}
