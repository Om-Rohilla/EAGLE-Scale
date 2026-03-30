package com.eaglescale.workloads;

import java.util.Random;

/**
 * Flight Booking Workload: 24-hour real booking pattern.
 * Mimics airline booking website traffic over a day.
 */
public class FlightBookingWorkload {
    private Random random = new Random(42);

    public double getArrivalRate(double timeSeconds) {
        double hour = (timeSeconds / 3600.0) % 24;

        // Flight booking pattern: peaks at 9 AM and 8 PM
        double morningPeak = 6000 * Math.exp(-0.5 * Math.pow((hour - 9) / 2.0, 2));
        double eveningPeak = 5000 * Math.exp(-0.5 * Math.pow((hour - 20) / 2.5, 2));
        double lunchDip = -1500 * Math.exp(-0.5 * Math.pow((hour - 13) / 1.5, 2));
        double nightBase = 500;

        double rate = nightBase + morningPeak + eveningPeak + lunchDip;

        // Occasional flash sale (every ~6 hours, 10% chance per interval)
        if ((int)(timeSeconds / 60) % 360 == 0 && random.nextDouble() < 0.10) {
            rate *= 3.0; // Triple during flash sale
        }

        double noise = random.nextGaussian() * 200;
        return Math.max(200, rate + noise);
    }

    public double getDurationSeconds() { return 86400; } // 24 hours
    public String getName() { return "flight"; }
}
