import { mkdir, open, readFile, rename, unlink } from "node:fs/promises";
import { resolve } from "node:path";

import { isValidRun } from "../trace.js";

const [source, output] = process.argv.slice(2);
if (!source || !output) throw new Error("Specify the simulator results and explorer output directories.");

const workloads = ["flashcrowd", "increasing", "periodic", "unpredictable", "flight", "multiseason"];
const policies = ["eagle_scale", "average_load", "load_aware", "kubernetes_hpa"];
const timeSeriesHeader = "time,arrival_rate,prediction,actual,vm_count,container_count,response_time,cpu_util";

async function parseCsv(file, header) {
  const [actual, ...rows] = (await readFile(file, "utf8")).trim().split(/\r?\n/u);
  if (actual !== header || rows.length === 0) throw new Error(`Unexpected CSV layout: ${file}`);
  return rows.map((row) => row.split(","));
}

function number(value, field) {
  if (typeof value !== "string" || value.trim() === "" || !Number.isFinite(Number(value))) {
    throw new Error(`Invalid metric ${field}: ${value}`);
  }
  return Number(value);
}

async function recording(workload) {
  const runs = {};
  let sharedTraffic;
  for (const policy of policies) {
    const prefix = resolve(source, `${workload}_${policy}`);
    const summary = Object.fromEntries(await parseCsv(`${prefix}_summary.csv`, "metric,value"));
    const rows = await parseCsv(`${prefix}_timeseries.csv`, timeSeriesHeader);
    if (summary.policy !== policy || summary.workload !== workload || Number(summary.total_data_points) !== rows.length) {
      throw new Error(`Summary does not match ${workload} / ${policy}.`);
    }
    const steps = rows.map((row, index) => {
      const [time, arrival, , , vms, containers, latency, cpu] = row.map((value) => number(value, "trace"));
      if (row.length !== 8 || time !== index * 15 || arrival < 0 || latency < 0 || vms < 0 || containers < 0) {
        throw new Error(`Invalid step ${index} in ${workload} / ${policy}.`);
      }
      return { time, arrival, vms, containers, latency, cpu };
    });
    const traffic = steps.map(({ arrival }) => arrival);
    if (sharedTraffic && (sharedTraffic.length !== traffic.length || traffic.some((arrival, i) => arrival !== sharedTraffic[i]))) {
      throw new Error(`Policies saw different traffic in ${workload}.`);
    }
    sharedTraffic = traffic;
    const stride = Math.max(1, Math.ceil(steps.length / 480));
    const sampled = steps.filter((_, index) => index % stride === 0 || index === steps.length - 1);
    runs[policy] = {
      cost: number(summary.total_cost, "total_cost"),
      p95: number(summary.p95_rt_ms, "p95_rt_ms"),
      sla: number(summary.sla_violations_pct, "sla_violations_pct"),
      drops: number(summary.dropped_requests, "dropped_requests"),
      trace: sampled.map(({ vms, containers, latency, cpu }) => [latency, vms, containers, cpu]),
      traffic: sampled.map(({ time, arrival }) => [time, arrival]),
    };
  }
  const traffic = runs.eagle_scale.traffic;
  for (const run of Object.values(runs)) delete run.traffic;
  const dataset = { workload, mode: "java-only", intervalSeconds: 15, samples: sharedTraffic.length, traffic, runs };
  if (!isValidRun(dataset, workload)) throw new Error(`Invalid recording: ${workload}`);
  return JSON.stringify(dataset);
}

// The lock file is also the pending generation. Rename publishes all six records together.
await mkdir(output, { recursive: true });
const pending = resolve(output, ".recordings.pending");
const destination = resolve(output, "recordings.jsonl");
const file = await open(pending, "wx");
try {
  for (const workload of workloads) {
    await file.writeFile(await recording(workload) + "\n");
  }
  await file.sync();
  await file.close();
  await rename(pending, destination);
} catch (error) {
  await file.close();
  await unlink(pending);
  throw error;
}
