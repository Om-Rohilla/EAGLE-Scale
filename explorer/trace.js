export const sampleCounts = Object.freeze({
  flashcrowd: 240, increasing: 240, periodic: 960,
  unpredictable: 480, flight: 5760, multiseason: 40320,
});

export const policyNames = Object.freeze({
  eagle_scale: "EAGLE-Scale",
  average_load: "Average-load policy",
  load_aware: "Load-aware policy",
  kubernetes_hpa: "Kubernetes HPA model",
});

const nonnegative = (value) => Number.isFinite(value) && value >= 0;
const numericRow = (row, length) =>
  Array.isArray(row) && row.length === length && row.every(nonnegative);

export function isValidRun(data, workload) {
  if (!Object.hasOwn(sampleCounts, workload) || data?.workload !== workload ||
      data.mode !== "java-only" || data.samples !== sampleCounts[workload] ||
      data.intervalSeconds !== 15 || !Array.isArray(data.traffic)) return false;

  const { traffic, runs } = data;
  if (traffic.length < 2 || traffic.length > 481 || !runs ||
      Object.keys(runs).length !== Object.keys(policyNames).length) return false;
  const ordered = traffic.every((row, i) => numericRow(row, 2) &&
    row[0] % data.intervalSeconds === 0 && (i === 0 || row[0] > traffic[i - 1][0]));
  if (!ordered || traffic[0][0] !== 0 ||
      traffic.at(-1)[0] !== (data.samples - 1) * data.intervalSeconds) return false;

  return Object.keys(policyNames).every((key) => {
    const run = runs[key];
    return run && [run.cost, run.p95, run.sla, run.drops].every(nonnegative) &&
      run.sla <= 100 && Array.isArray(run.trace) && run.trace.length === traffic.length &&
      run.trace.every((row) => numericRow(row, 4));
  });
}
