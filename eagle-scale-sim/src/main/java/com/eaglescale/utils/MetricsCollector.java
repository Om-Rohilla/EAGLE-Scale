package com.eaglescale.utils;

import java.util.*;
import java.io.*;

/**
 * Collects and computes simulation metrics for EAGLE-Scale experiments.
 */
public class MetricsCollector {
    private List<Double> responseTimes = new ArrayList<>();
    private List<Double> vmCounts = new ArrayList<>();
    private List<Double> containerCounts = new ArrayList<>();
    private List<Double> predictions = new ArrayList<>();
    private List<Double> actuals = new ArrayList<>();
    private List<Double> timestamps = new ArrayList<>();
    private List<Double> arrivalRates = new ArrayList<>();
    private List<Double> cpuUtilizations = new ArrayList<>();
    private int droppedRequests = 0;
    private double totalCost = 0.0;
    private int scalingActions = 0;
    private long experimentStartTime;
    private String policyName = "";
    private String workloadName = "";

    public MetricsCollector(String policyName, String workloadName) {
        this.policyName = policyName;
        this.workloadName = workloadName;
        this.experimentStartTime = System.currentTimeMillis();
    }

    public void recordResponseTime(double rt) { responseTimes.add(rt); }
    public void recordVmCount(double c) { vmCounts.add(c); }
    public void recordContainerCount(double c) { containerCounts.add(c); }
    public void recordCpuUtilization(double u) { cpuUtilizations.add(u); }
    public void recordTimestamp(double t) { timestamps.add(t); }
    public void recordArrivalRate(double r) { arrivalRates.add(r); }

    public void recordPrediction(double pred, double actual) {
        predictions.add(pred);
        actuals.add(actual);
    }

    public void addDropped(int n) { droppedRequests += n; }
    public void addCost(double c) { totalCost += c; }
    public void incrementScalingActions() { scalingActions++; }

    // --- Computed Metrics ---

    public double getMeanRT() {
        return responseTimes.stream().mapToDouble(d -> d).average().orElse(0.0);
    }

    public double getP95RT() {
        if (responseTimes.isEmpty()) return 0.0;
        List<Double> sorted = new ArrayList<>(responseTimes);
        Collections.sort(sorted);
        int idx = (int) Math.ceil(sorted.size() * 0.95) - 1;
        return sorted.get(Math.max(0, idx));
    }

    public double getP99RT() {
        if (responseTimes.isEmpty()) return 0.0;
        List<Double> sorted = new ArrayList<>(responseTimes);
        Collections.sort(sorted);
        int idx = (int) Math.ceil(sorted.size() * 0.99) - 1;
        return sorted.get(Math.max(0, idx));
    }

    public double getMaxRT() {
        return responseTimes.stream().mapToDouble(d -> d).max().orElse(0.0);
    }

    public double getSLAViolationRate() {
        if (responseTimes.isEmpty()) return 0.0;
        long violations = responseTimes.stream().filter(rt -> rt > 100.0).count();
        return (double) violations / responseTimes.size() * 100.0;
    }

    public double getPredictionRMSE() {
        if (predictions.isEmpty()) return 0.0;
        double sum = 0;
        for (int i = 0; i < predictions.size(); i++) {
            double diff = predictions.get(i) - actuals.get(i);
            sum += diff * diff;
        }
        return Math.sqrt(sum / predictions.size());
    }

    public double getPredictionMAPE() {
        if (predictions.isEmpty()) return 0.0;
        double sum = 0;
        int count = 0;
        for (int i = 0; i < predictions.size(); i++) {
            if (actuals.get(i) > 0) {
                sum += Math.abs(predictions.get(i) - actuals.get(i)) / actuals.get(i);
                count++;
            }
        }
        return count > 0 ? (sum / count) * 100.0 : 0.0;
    }

    public double getTotalCost() { return totalCost; }
    public int getDroppedRequests() { return droppedRequests; }
    public int getScalingActions() { return scalingActions; }

    public double getAvgVmCount() {
        return vmCounts.stream().mapToDouble(d -> d).average().orElse(0.0);
    }

    public double getAvgCpuUtilization() {
        return cpuUtilizations.stream().mapToDouble(d -> d).average().orElse(0.0);
    }

    // --- Export Methods ---

    public void exportSummaryCSV(String filename) throws IOException {
        PrintWriter pw = new PrintWriter(new FileWriter(filename));
        pw.println("metric,value");
        pw.println("policy," + policyName);
        pw.println("workload," + workloadName);
        pw.println("mean_rt_ms," + String.format("%.2f", getMeanRT()));
        pw.println("p95_rt_ms," + String.format("%.2f", getP95RT()));
        pw.println("p99_rt_ms," + String.format("%.2f", getP99RT()));
        pw.println("max_rt_ms," + String.format("%.2f", getMaxRT()));
        pw.println("sla_violations_pct," + String.format("%.2f", getSLAViolationRate()));
        pw.println("prediction_rmse," + String.format("%.2f", getPredictionRMSE()));
        pw.println("prediction_mape_pct," + String.format("%.2f", getPredictionMAPE()));
        pw.println("total_cost," + String.format("%.2f", totalCost));
        pw.println("dropped_requests," + droppedRequests);
        pw.println("scaling_actions," + scalingActions);
        pw.println("avg_vm_count," + String.format("%.2f", getAvgVmCount()));
        pw.println("avg_cpu_util_pct," + String.format("%.2f", getAvgCpuUtilization()));
        pw.println("total_data_points," + responseTimes.size());
        long elapsed = System.currentTimeMillis() - experimentStartTime;
        pw.println("experiment_time_sec," + (elapsed / 1000));
        pw.close();
        System.out.println("[EXPORT] Summary: " + filename);
    }

    public void exportTimeSeriesCSV(String filename) throws IOException {
        PrintWriter pw = new PrintWriter(new FileWriter(filename));
        pw.println("time,arrival_rate,prediction,actual,vm_count,container_count,response_time,cpu_util");
        int n = timestamps.size();
        for (int i = 0; i < n; i++) {
            pw.printf("%.1f,%.1f,%.1f,%.1f,%.0f,%.0f,%.2f,%.2f%n",
                i < timestamps.size() ? timestamps.get(i) : 0,
                i < arrivalRates.size() ? arrivalRates.get(i) : 0,
                i < predictions.size() ? predictions.get(i) : 0,
                i < actuals.size() ? actuals.get(i) : 0,
                i < vmCounts.size() ? vmCounts.get(i) : 0,
                i < containerCounts.size() ? containerCounts.get(i) : 0,
                i < responseTimes.size() ? responseTimes.get(i) : 0,
                i < cpuUtilizations.size() ? cpuUtilizations.get(i) : 0
            );
        }
        pw.close();
        System.out.println("[EXPORT] Time series: " + filename);
    }

    public void printSummary() {
        System.out.println("\n========== EXPERIMENT RESULTS ==========");
        System.out.println("Policy:            " + policyName);
        System.out.println("Workload:          " + workloadName);
        System.out.println("─────────────────────────────────────────");
        System.out.printf("Mean RT:           %.2f ms%n", getMeanRT());
        System.out.printf("P95 RT:            %.2f ms%n", getP95RT());
        System.out.printf("P99 RT:            %.2f ms%n", getP99RT());
        System.out.printf("Max RT:            %.2f ms%n", getMaxRT());
        System.out.printf("SLA Violations:    %.2f%%%n", getSLAViolationRate());
        System.out.printf("Prediction RMSE:   %.2f%n", getPredictionRMSE());
        System.out.printf("Prediction MAPE:   %.2f%%%n", getPredictionMAPE());
        System.out.printf("Total Cost:        $%.2f%n", totalCost);
        System.out.printf("Dropped Requests:  %d%n", droppedRequests);
        System.out.printf("Scaling Actions:   %d%n", scalingActions);
        System.out.printf("Avg VM Count:      %.1f%n", getAvgVmCount());
        System.out.printf("Avg CPU Util:      %.1f%%%n", getAvgCpuUtilization());
        System.out.println("=========================================\n");
    }
}
