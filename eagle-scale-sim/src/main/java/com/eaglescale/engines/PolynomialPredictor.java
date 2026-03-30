package com.eaglescale.engines;

import org.apache.commons.math3.fitting.PolynomialCurveFitter;
import org.apache.commons.math3.fitting.WeightedObservedPoints;
import java.util.List;

/**
 * Engine 1a: Polynomial Predictor (Base Paper's Method).
 * Fits a quadratic curve to recent workload history and extrapolates.
 * This is the BASELINE predictor used by the Load-Aware policy.
 */
public class PolynomialPredictor {
    private static final int DEGREE = 2;   // Quadratic polynomial
    private static final int WINDOW = 20;  // Use last 20 data points (~5 minutes at 15s intervals)

    /**
     * Predict future workload using quadratic regression.
     * @param history List of historical arrival rates
     * @param stepsAhead Number of intervals to predict ahead
     * @return Predicted arrival rate
     */
    public double predict(List<Double> history, int stepsAhead) {
        if (history.size() < 3) {
            return history.isEmpty() ? 0 : history.get(history.size() - 1);
        }

        int start = Math.max(0, history.size() - WINDOW);
        WeightedObservedPoints points = new WeightedObservedPoints();
        for (int i = start; i < history.size(); i++) {
            points.add(i - start, history.get(i));
        }

        try {
            PolynomialCurveFitter fitter = PolynomialCurveFitter.create(DEGREE);
            double[] coefficients = fitter.fit(points.toList());

            double t = (history.size() - start) + stepsAhead;
            // y = a0 + a1*t + a2*t^2
            double prediction = coefficients[0]
                              + coefficients[1] * t
                              + coefficients[2] * t * t;

            return Math.max(0, prediction);
        } catch (Exception e) {
            // Fallback if fitting fails
            return history.get(history.size() - 1);
        }
    }
}
