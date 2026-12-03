# EAGLE-Scale

EAGLE-Scale is a time-stepped autoscaling simulator for students and engineers comparing capacity policies. Four policies see the same synthetic workload. The simulator records request latency, allocated VMs and containers, modeled costs, and dropped requests.

The browser explorer compares EAGLE-Scale with an average-load policy, a load-aware policy, and a simplified Kubernetes HPA model. Choose one of six traffic patterns, switch the metric, and scrub the sampled trace. The summary table uses every 15-second step in each run.

[Open the live autoscaling explorer](https://eagle-scale-explorer.vercel.app/)

![EAGLE-Scale explorer comparing response times during a flash crowd](docs/explorer.png)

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

This builds the Java runner, executes 24 simulations in an isolated temporary directory, and refreshes the explorer datasets. The export step rejects mismatched workloads, step counts, and arrival traces. The checked-in browser data was generated with `--java-only`, which uses the polynomial predictor and skips the optional Python LSTM. Charts sample long traces for legibility. Downloaded JSON includes those samples and the full-run summary.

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
