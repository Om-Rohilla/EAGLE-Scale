package com.eaglescale.utils;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.*;
import java.util.Map;

/**
 * Bridge between Java simulation and Python ML models (LSTM, Isolation Forest).
 * Calls Python scripts via ProcessBuilder and parses JSON responses.
 */
public class PythonBridge {
    private static final String PYTHON = System.getProperty("user.home")
        + "/eagle-scale/venv/bin/python3";
    private static final String MODELS_DIR = System.getProperty("user.home")
        + "/eagle-scale/eagle-scale-sim/python_models/";
    private static final Gson gson = new Gson();

    /**
     * Call LSTM predictor to forecast future workload.
     * @param hourlyHistory Array of hourly arrival rates
     * @param stepsAhead How many steps to predict ahead
     * @return Predicted arrival rate
     */
    public static double lstmPredict(double[] hourlyHistory, int stepsAhead) {
        try {
            String historyJson = gson.toJson(hourlyHistory);
            ProcessBuilder pb = new ProcessBuilder(
                PYTHON, MODELS_DIR + "lstm_predictor.py",
                historyJson, String.valueOf(stepsAhead)
            );
            pb.redirectErrorStream(true);
            Process p = pb.start();
            BufferedReader reader = new BufferedReader(
                new InputStreamReader(p.getInputStream())
            );

            String line, lastLine = "";
            while ((line = reader.readLine()) != null) lastLine = line;
            p.waitFor();

            // Parse JSON response: {"prediction": 1234.5}
            Map<String, Object> result = gson.fromJson(lastLine,
                new TypeToken<Map<String, Object>>(){}.getType());
            return ((Number) result.get("prediction")).doubleValue();
        } catch (Exception e) {
            System.err.println("[LSTM Bridge] Error: " + e.getMessage());
            // Fallback: return last known value
            return hourlyHistory.length > 0
                ? hourlyHistory[hourlyHistory.length - 1] : 0.0;
        }
    }

    /**
     * Call Isolation Forest to detect anomalies.
     * @param currentFeatures [lambda, dLambda, hourOfDay, dayOfWeek]
     * @param featureHistory Historical rows of the same features
     * @return Map with "score" (0-1, higher=more anomalous) and "is_anomaly" (boolean)
     */
    public static Map<String, Object> detectAnomaly(double[] currentFeatures,
                                                     double[][] featureHistory) {
        try {
            String currentJson = gson.toJson(currentFeatures);
            String historyJson = gson.toJson(featureHistory);
            ProcessBuilder pb = new ProcessBuilder(
                PYTHON, MODELS_DIR + "isolation_forest.py",
                currentJson, historyJson
            );
            pb.redirectErrorStream(true);
            Process p = pb.start();
            BufferedReader reader = new BufferedReader(
                new InputStreamReader(p.getInputStream())
            );

            String line, lastLine = "";
            while ((line = reader.readLine()) != null) lastLine = line;
            p.waitFor();

            return gson.fromJson(lastLine,
                new TypeToken<Map<String, Object>>(){}.getType());
        } catch (Exception e) {
            System.err.println("[Anomaly Bridge] Error: " + e.getMessage());
            return Map.of("score", 0.0, "is_anomaly", false);
        }
    }
}
