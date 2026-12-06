package com.eaglescale;

import com.eaglescale.workloads.*;
import com.eaglescale.policies.*;
import com.eaglescale.utils.MetricsCollector;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * EAGLE-Scale Main Simulation Runner.
 * Runs a time-stepped simulation that:
 *   1. Generates workload at each time step (15 seconds)
 *   2. Applies the selected scaling policy
 *   3. Computes response time based on load vs capacity
 *   4. Collects all metrics and exports results
 *
 * Usage: mvn exec:java -Dexec.mainClass="com.eaglescale.EagleScaleSimulation"
 *        -Dexec.args="<workload> <policy>"
 *
 * Workloads: increasing, periodic, unpredictable, flight, flashcrowd, multiseason
 * Policies:  average_load, load_aware, kubernetes_hpa, eagle_scale
 */
public class EagleScaleSimulation {

    // Simulation parameters
    private static final double INTERVAL = 15.0;          // Time step: 15 seconds
    private static final double BASE_RT = 8.0;             // Base response time (ms)

    // State
    private final Random random = new Random(42);

    public static void main(String[] args) {
        // Parse arguments
        String workloadType = args.length > 0 ? args[0] : "flashcrowd";
        String policyType = args.length > 1 ? args[1] : "eagle_scale";
        if (args.length > 3 || (args.length == 3 && !args[2].equals("--java-only"))) {
            throw new IllegalArgumentException("Usage: EagleScaleSimulation <workload> <policy> [--java-only]");
        }
        boolean useLstm = args.length < 3;

        System.out.println("╔══════════════════════════════════════════╗");
        System.out.println("║      EAGLE-Scale Simulation Engine      ║");
        System.out.println("╚══════════════════════════════════════════╝");
        System.out.println("  Workload: " + workloadType);
        System.out.println("  Policy:   " + policyType);
        System.out.println("──────────────────────────────────────────");

        EagleScaleSimulation sim = new EagleScaleSimulation();
        sim.run(workloadType, policyType, useLstm);
    }

    public void run(String workloadType, String policyType) {
        run(workloadType, policyType, true);
    }

    private void run(String workloadType, String policyType, boolean useLstm) {
        // Get simulation duration from workload
        double duration = getDuration(workloadType);
        int totalSteps = (int)(duration / INTERVAL);

        System.out.printf("  Duration: %.0f seconds (%d steps)%n", duration, totalSteps);
        System.out.println("──────────────────────────────────────────\n");

        // Initialize metrics
        MetricsCollector metrics = new MetricsCollector(policyType, workloadType);

        // Initialize policies
        AverageLoadPolicy avgPolicy = new AverageLoadPolicy();
        LoadAwarePolicy loadAwarePolicy = new LoadAwarePolicy();
        KubernetesHPAPolicy k8sPolicy = new KubernetesHPAPolicy();
        EagleScalePolicy eaglePolicy = new EagleScalePolicy(useLstm);

        // Workload history
        List<Double> history = new ArrayList<>();

        // Reset workload RNG for reproducibility
        FlashCrowdWorkload flashWorkload = new FlashCrowdWorkload();
        MultiSeasonWorkload multiWorkload = new MultiSeasonWorkload();
        IncreasingWorkload incWorkload = new IncreasingWorkload();
        PeriodicWorkload perWorkload = new PeriodicWorkload();
        UnpredictableWorkload unWorkload = new UnpredictableWorkload();
        FlightBookingWorkload flightWorkload = new FlightBookingWorkload();

        // Progress tracking
        int progressInterval = Math.max(1, totalSteps / 20); // Show 20 progress updates

        // === MAIN SIMULATION LOOP ===
        for (int step = 0; step < totalSteps; step++) {
            double t = step * INTERVAL;

            // 1. Generate workload
            double arrivalRate = getArrivalRate(workloadType, t,
                flashWorkload, multiWorkload, incWorkload,
                perWorkload, unWorkload, flightWorkload);

            history.add(arrivalRate);

            // 2. Apply scaling policy
            int activeUnits;
            double capacity;

            switch (policyType) {
                case "average_load":
                    activeUnits = avgPolicy.decide(arrivalRate, history, metrics);
                    capacity = avgPolicy.getCapacity();
                    break;
                case "load_aware":
                    activeUnits = loadAwarePolicy.decide(arrivalRate, history, metrics);
                    capacity = loadAwarePolicy.getCapacity();
                    break;
                case "kubernetes_hpa":
                    activeUnits = k8sPolicy.decide(arrivalRate, history, metrics);
                    capacity = k8sPolicy.getCapacity();
                    break;
                case "eagle_scale":
                    activeUnits = eaglePolicy.decide(arrivalRate, history, t, metrics);
                    capacity = eaglePolicy.getCapacity();
                    break;
                default:
                    throw new IllegalArgumentException("Unknown policy: " + policyType);
            }

            // 3. Compute response time
            double utilization = capacity > 0 ? arrivalRate / capacity : 1.0;
            double responseTime = computeResponseTime(utilization, arrivalRate, capacity);

            // 4. Check for dropped requests
            int dropped = 0;
            if (arrivalRate > capacity * 1.5) {
                // Drop requests when severely over capacity
                dropped = (int)((arrivalRate - capacity * 1.5) * INTERVAL);
            }

            // 5. Compute cost for non-EAGLE policies (EAGLE does it internally)
            if (!policyType.equals("eagle_scale")) {
                double hourlyCost = activeUnits * 0.10; // All on-demand pricing
                metrics.addCost(hourlyCost / 240.0);    // Per 15s interval
            }

            // 6. Record metrics
            metrics.recordTimestamp(t);
            metrics.recordArrivalRate(arrivalRate);
            metrics.recordResponseTime(responseTime);
            metrics.recordCpuUtilization(utilization * 100);
            if (!policyType.equals("eagle_scale")) {
                metrics.recordVmCount(activeUnits);
            }
            if (dropped > 0) metrics.addDropped(dropped);

            // Record predictions for non-eagle policies
            if (policyType.equals("average_load") || policyType.equals("kubernetes_hpa")) {
                metrics.recordPrediction(arrivalRate, arrivalRate); // No prediction
            }

            // Progress output
            if (step % progressInterval == 0 || step == totalSteps - 1) {
                double pct = (step + 1.0) / totalSteps * 100;
                System.out.printf("\r  [%3.0f%%] t=%.0fs  λ=%.0f  VMs=%d  RT=%.1fms  util=%.0f%%",
                    pct, t, arrivalRate, activeUnits, responseTime, utilization * 100);
            }
        }

        System.out.println(); // New line after progress

        // === EXPORT RESULTS ===
        try {
            Path output = Files.createDirectories(Path.of("results"));
            String baseFilename = output.resolve(workloadType + "_" + policyType).toString();
            metrics.exportSummaryCSV(baseFilename + "_summary.csv");
            metrics.exportTimeSeriesCSV(baseFilename + "_timeseries.csv");
        } catch (IOException e) {
            throw new UncheckedIOException("Could not export simulation results", e);
        }

        // Print summary
        metrics.printSummary();
    }

    /**
     * Compute response time based on utilization using M/M/1 queueing model.
     * RT increases exponentially as utilization approaches 1.0.
     */
    private double computeResponseTime(double utilization, double load, double capacity) {
        // Clamp utilization
        utilization = Math.max(0, Math.min(0.99, utilization));

        if (load <= 0) return BASE_RT;

        // M/M/1 model: RT = 1 / (μ - λ) = 1 / (capacity * (1 - utilization))
        double serviceRate = capacity > 0 ? capacity : 1;
        double queueDelay = 1.0 / (serviceRate * Math.max(0.01, 1.0 - utilization));

        // Convert to milliseconds and add base processing time
        double rt = BASE_RT + queueDelay * 1000.0;

        // Add noise
        rt += random.nextGaussian() * 2.0;

        // If over capacity, add significant penalty
        if (utilization > 0.95) {
            rt += (utilization - 0.95) * 5000; // +500ms per % over 95%
        }

        return Math.max(1.0, rt);
    }

    /**
     * Get arrival rate from the appropriate workload generator.
     */
    private double getArrivalRate(String type, double t,
            FlashCrowdWorkload flash, MultiSeasonWorkload multi,
            IncreasingWorkload inc, PeriodicWorkload per,
            UnpredictableWorkload un, FlightBookingWorkload flight) {
        return switch (type) {
            case "flashcrowd"    -> flash.getArrivalRate(t);
            case "multiseason"   -> multi.getArrivalRate(t);
            case "increasing"    -> inc.getArrivalRate(t);
            case "periodic"      -> per.getArrivalRate(t);
            case "unpredictable" -> un.getArrivalRate(t);
            case "flight"        -> flight.getArrivalRate(t);
            default -> throw new IllegalArgumentException("Unknown workload: " + type);
        };
    }

    /**
     * Get simulation duration for each workload type.
     */
    private double getDuration(String type) {
        return switch (type) {
            case "flashcrowd"    -> 3600;     // 1 hour
            case "multiseason"   -> 604800;   // 7 days
            case "increasing"    -> 3600;     // 1 hour
            case "periodic"      -> 14400;    // 4 hours
            case "unpredictable" -> 7200;     // 2 hours
            case "flight"        -> 86400;    // 24 hours
            default -> 3600;
        };
    }
}
