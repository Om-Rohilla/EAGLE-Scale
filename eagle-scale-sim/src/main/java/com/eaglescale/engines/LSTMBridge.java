package com.eaglescale.engines;

import com.eaglescale.utils.PythonBridge;
import java.util.List;

/**
 * Engine 1b: LSTM Bridge.
 * Wraps the Python LSTM model for long-term workload prediction.
 * Aggregates per-interval data into hourly averages before calling LSTM.
 */
public class LSTMBridge {
    private static final int INTERVALS_PER_HOUR = 240; // 15s intervals = 240 per hour
    private boolean enabled = true;

    /**
     * Get LSTM prediction from Python model.
     * @param history Per-interval arrival rates
     * @param stepsAhead Steps to predict ahead (in intervals)
     * @return LSTM predicted arrival rate, or -1 if not enough data
     */
    public double predict(List<Double> history, int stepsAhead) {
        if (!enabled || history.size() < INTERVALS_PER_HOUR * 48) {
            return -1; // Not enough data for LSTM (need 48+ hours)
        }

        try {
            // Aggregate to hourly averages
            double[] hourlyData = aggregateToHourly(history);

            // Call Python LSTM
            int hourlyStepsAhead = Math.max(1, stepsAhead / INTERVALS_PER_HOUR);
            return PythonBridge.lstmPredict(hourlyData, hourlyStepsAhead);
        } catch (Exception e) {
            System.err.println("[LSTMBridge] Prediction failed: " + e.getMessage());
            return -1; // Signal fallback to polynomial
        }
    }

    /**
     * Aggregate per-interval data to hourly averages.
     */
    private double[] aggregateToHourly(List<Double> intervalData) {
        int numHours = intervalData.size() / INTERVALS_PER_HOUR;
        double[] hourly = new double[numHours];
        for (int h = 0; h < numHours; h++) {
            double sum = 0;
            int start = h * INTERVALS_PER_HOUR;
            for (int i = start; i < start + INTERVALS_PER_HOUR && i < intervalData.size(); i++) {
                sum += intervalData.get(i);
            }
            hourly[h] = sum / INTERVALS_PER_HOUR;
        }
        return hourly;
    }

    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public boolean isEnabled() { return enabled; }
}
