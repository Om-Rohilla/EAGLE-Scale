# <img src="explorer/mark.svg" alt="" width="36" height="36"> EAGLE-Scale

EAGLE-Scale is a Java simulator and browser explorer for comparing cloud autoscaling policies under the same synthetic demand. Select a workload, compare response time or capacity, and inspect the cost and reliability trade-offs over the full run.

![EAGLE-Scale explorer showing incoming demand and sampled response times side by side](docs/explorer.png)

[Autoscaling explorer](https://eagle-scale-explorer.vercel.app/)

## Why build it

Scaling decisions look different when traffic rises abruptly, grows steadily, or returns in cycles. This project makes that comparison repeatable. Each policy receives identical arrivals, so the differences in the results can be traced to allocation decisions and the model assumptions.

A platform engineer can use the flash-crowd run to ask whether extra machines arrive early enough to keep latency down. A systems student can test the same question against periodic traffic and compare it with the simpler CPU threshold policy. The browser replays the exported runs locally. It requires no cloud or cluster credentials.

## Architecture

```mermaid
flowchart LR
    Load["Seeded workload"] --> Sim["15-second Java simulation"]
    Policy["One of four policies"] --> Sim
    Sim --> CSV["Per-step metrics"]
    CSV --> Export["Validated JSON and full-run summaries"]
    Export --> Browser["Interactive plots and comparison table"]
```

The Java simulator includes the policies, the resource model, and the metrics collector. `explorer/scripts/` reproduces the runs and validates matching traffic before export. The dependency-free browser page loads one workload at a time from the static build. A run summary presents cost and P95 latency for the selected pair. The browser validates the workload, time axis, policy set and trace lengths before it displays or caches a dataset. The experiment labels the peak sampled demand alongside matching trace plots. Play, pause, or scrub the shared inspection cursor across both plots. Visitors who enable reduced motion can step through the trace manually. The optional Python predictor is a separate experiment.

## Run the explorer locally

Use Node.js 24. The site has no runtime packages or environment variables.

```sh
npm run lint
npm test
npm run build
python3 -m http.server 8504 --bind 127.0.0.1 --directory dist
```

Open [localhost:8504](http://127.0.0.1:8504/). Publish only `dist/` to a static host. The Vercel configuration runs the syntax check, tests and build.

## Reproduce the results

Install Java 21, Maven 3.9 and Node.js 24. Run from the repository root.

```sh
sh explorer/scripts/reproduce.sh
npm test
```

This builds the Java runner, executes 24 simulations in an isolated temporary directory, and refreshes the explorer datasets. The exporter publishes the six workloads in one atomic rename of `explorer/data/recordings.jsonl`. The build validates the recording and emits the individual JSON downloads. Concurrent writers fail if `explorer/data/.recordings.pending` exists. If a process is killed, confirm it has exited before removing that pending file and rerunning. The export step rejects mismatched workloads, step counts, and arrival traces. The checked-in browser data was generated with `--java-only`, which uses the polynomial predictor and skips the optional Python LSTM. Charts sample long traces for legibility. Downloaded JSON includes those samples and the full-run summary.

To run one case and inspect its complete CSV output:

```sh
cd eagle-scale-sim
mvn compile exec:java -Dexec.mainClass=com.eaglescale.EagleScaleSimulation \
  -Dexec.args='flashcrowd eagle_scale --java-only'
```

This writes the case under `eagle-scale-sim/results/`. Existing files for that exact workload and policy are replaced. The records already in that directory are historical, and the browser explorer uses the independently regenerated datasets under `explorer/data/`.

## Simulator and limitations

- Workload generators synthesize flash crowds, steady growth, periodic peaks, irregular bursts, flight bookings, and week-long cycles. They use fixed seeds so each policy receives the same demand.
- The EAGLE-Scale policy combines polynomial predictions, statistical anomaly detection, adaptive utilization targets, and a VM and container resource model. The optional Python LSTM experiment remains separate from the browser comparison.
- The Java runner models capacity and queueing at discrete 15-second intervals. The HPA approximation does not execute a real Kubernetes controller. Modeled latency, drops and cost depend on simulator assumptions.
- P95 latency is the 95th percentile of step latency. The threshold count measures steps over 100 ms. Dropped requests are a separate modeled count. Dollar figures are simulated, and these experiments do not establish savings on a production workload.

Source paths include `eagle-scale-sim/src/main/java` for the Java runner and policies, `eagle-scale-sim/python_models` for experimental Python models, and `explorer/` for the browser, datasets, tests and regeneration scripts.

## Connect with Om Rohilla

[X](https://x.com/rhll_om) · [LinkedIn](https://www.linkedin.com/in/rohilla-om/) · [GitHub](https://github.com/Om-Rohilla)
