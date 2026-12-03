package com.eaglescale.engines;

import java.util.List;

/**
 * Engine 1: Hybrid Predictor — EAGLE-Scale's core prediction engine.
 * Combines Polynomial (short-term) + LSTM (long-term) predictions
 * using a weighted ensemble based on recent accuracy.
 */
public class HybridPredictor {
    private final PolynomialPredictor polyPredictor = new PolynomialPredictor();
    private final LSTMBridge lstmBridge = new LSTMBridge();

    // Track recent prediction errors for adaptive weighting
    private double polyErrorSum = 0;
    private double lstmErrorSum = 0;
    private int errorCount = 0;
    private double lastPolyPrediction = 0;
    private double lastLstmPrediction = -1;

    public HybridPredictor() {
        this(true);
    }

    public HybridPredictor(boolean useLstm) {
        lstmBridge.setEnabled(useLstm);
    }

    /**
     * Get hybrid prediction combining polynomial and LSTM.
     * Weight is determined by recent prediction accuracy.
     *
     * @param history List of historical arrival rates
     * @param stepsAhead Number of intervals to predict ahead
     * @return Weighted ensemble prediction
     */
    public double predict(List<Double> history, int stepsAhead) {
        // Always get polynomial prediction (short-term)
        double polyPred = polyPredictor.predict(history, stepsAhead);
        lastPolyPrediction = polyPred;

        // Try LSTM prediction (long-term, needs 48+ hours data)
        double lstmPred = lstmBridge.predict(history, stepsAhead);
        lastLstmPrediction = lstmPred;

        // If LSTM not available, use polynomial only
        if (lstmPred < 0) {
            return polyPred;
        }

        // Compute adaptive weight based on recent accuracy
        double alpha = computeAlpha();

        // Weighted ensemble: hybrid = alpha * LSTM + (1-alpha) * Poly
        double hybrid = alpha * lstmPred + (1 - alpha) * polyPred;
        return Math.max(0, hybrid);
    }

    /**
     * Update error tracking with actual observed value.
     * Call this after each prediction cycle to improve weighting.
     */
    public void updateWithActual(double actual) {
        if (lastPolyPrediction > 0) {
            polyErrorSum += Math.abs(lastPolyPrediction - actual) / Math.max(1, actual);
        }
        if (lastLstmPrediction > 0) {
            lstmErrorSum += Math.abs(lastLstmPrediction - actual) / Math.max(1, actual);
        }
        errorCount++;
    }

    /**
     * Compute adaptive alpha (LSTM weight) based on recent accuracy.
     * Higher alpha = more trust in LSTM.
     */
    private double computeAlpha() {
        if (errorCount < 10) {
            return 0.3; // Default: 30% LSTM, 70% polynomial when starting
        }

        double polyMAPE = polyErrorSum / errorCount;
        double lstmMAPE = lstmErrorSum / errorCount;

        // Better predictor gets higher weight
        // If LSTM has half the error of Poly, alpha ≈ 0.67
        double totalError = polyMAPE + lstmMAPE;
        if (totalError < 0.001) return 0.5; // Both perfect

        // Alpha = how much better LSTM is relative to total error
        double alpha = polyMAPE / totalError;

        // Clamp to [0.2, 0.8] — never fully trust one model
        return Math.max(0.2, Math.min(0.8, alpha));
    }

    /**
     * Get last computed alpha (for reporting).
     */
    public double getCurrentAlpha() {
        return computeAlpha();
    }

    /**
     * Get the polynomial-only prediction (for comparison).
     */
    public double getPolyPrediction(List<Double> history, int stepsAhead) {
        return polyPredictor.predict(history, stepsAhead);
    }
}
