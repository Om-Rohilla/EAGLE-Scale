import { isValidRun, policyNames, sampleCounts } from "./trace.js";

const get = (id) => document.getElementById(id);
const metrics = {
  latency: { title: "Response time", unit: "ms", column: 0, precision: 1 },
  vms: { title: "Active virtual machines", unit: "VMs", column: 1, precision: 0 },
  containers: { title: "Active containers", unit: "containers", column: 2, precision: 0 },
  cpu: { title: "Modeled utilization", unit: "% of capacity", column: 3, precision: 1 },
};
const steps = get("time");
const workload = get("workload");
const baseline = get("baseline");
const metric = get("metric");
const formatter = new Intl.NumberFormat("en-US", { maximumFractionDigits: 1 });
const currency = new Intl.NumberFormat("en-US", { style: "currency", currency: "USD" });
const cache = new Map();
const colors = getComputedStyle(document.documentElement);
const color = (token) => colors.getPropertyValue(token).trim();
let dataset;
let request;
let playbackFrame;
let remainingPlayback = false;
const playButton = get("play-trace");
const reducedMotion = matchMedia("(prefers-reduced-motion: reduce)");
const playbackDuration = 8500;

function stopPlayback(resume = false) {
  cancelAnimationFrame(playbackFrame);
  playbackFrame = undefined;
  remainingPlayback = resume;
  playButton.textContent = reducedMotion.matches ? "Next step" : resume ? "Resume trace" : "Play trace";
}

function togglePlayback() {
  if (playbackFrame !== undefined) {
    stopPlayback(true);
    return;
  }
  if (!dataset) return;
  const last = Number(steps.max);
  const first = remainingPlayback ? Number(steps.value) : 0;
  if (reducedMotion.matches) {
    steps.value = Math.min(last, Number(steps.value) + 1);
    draw();
    return;
  }
  if (first >= last) {
    steps.value = 0;
    draw();
    stopPlayback();
    return;
  }
  const start = performance.now();
  steps.value = first;
  draw();
  playButton.textContent = "Pause trace";
  function frame(now) {
    const index = Math.min(last, first + Math.floor((now - start) * last / playbackDuration));
    if (Number(steps.value) !== index) {
      steps.value = index;
      draw();
    }
    if (index === last) stopPlayback();
    else playbackFrame = requestAnimationFrame(frame);
  }
  playbackFrame = requestAnimationFrame(frame);
}

function renderPeak(traffic) {
  const peak = Math.max(...traffic.map(([, value]) => value));
  get("preview-peak").textContent = `${formatter.format(peak)} req/s`;
  get("run-peak").hidden = false;
}

function duration(seconds) {
  if (seconds >= 86_400) return `${formatter.format(seconds / 86_400)} d`;
  if (seconds >= 3_600) return `${formatter.format(seconds / 3_600)} h`;
  if (seconds >= 60) return `${formatter.format(seconds / 60)} min`;
  return `${Math.round(seconds)} s`;
}

function chart(canvas, series, times, current, threshold) {
  const width = canvas.clientWidth;
  const height = canvas.clientHeight;
  if (!width || !height) return;
  const ratio = Math.min(2, window.devicePixelRatio || 1);
  canvas.width = Math.round(width * ratio);
  canvas.height = Math.round(height * ratio);
  const context = canvas.getContext("2d");
  if (!context) return;
  context.scale(ratio, ratio);
  const pad = { top: 12, right: 12, bottom: 25, left: width < 480 ? 44 : 54 };
  const maxTime = times.at(-1) || 1;
  const maxValue = Math.max(1, ...series.flatMap(({ values }) => values));
  const scaleTop = maxValue * 1.07;
  const x = (time) => pad.left + time / maxTime * (width - pad.left - pad.right);
  const y = (value) => height - pad.bottom - value / scaleTop * (height - pad.top - pad.bottom);

  context.font = "11px system-ui, sans-serif";
  context.textAlign = "right";
  context.textBaseline = "middle";
  for (let tick = 0; tick <= 4; tick++) {
    const value = maxValue * tick / 4;
    context.strokeStyle = color("--grid");
    context.beginPath();
    context.moveTo(pad.left, y(value));
    context.lineTo(width - pad.right, y(value));
    context.stroke();
    context.fillStyle = color("--muted");
    context.fillText(formatter.format(value), pad.left - 7, y(value));
  }

  const tickCount = width < 450 ? 3 : 5;
  for (let tick = 0; tick <= tickCount; tick++) {
    const time = maxTime * tick / tickCount;
    context.fillStyle = color("--muted");
    context.textAlign = tick === 0 ? "left" : tick === tickCount ? "right" : "center";
    context.fillText(duration(time), x(time), height - 8);
  }

  if (threshold && threshold <= maxValue) {
    context.strokeStyle = color("--threshold");
    context.setLineDash([2, 5]);
    context.beginPath();
    context.moveTo(pad.left, y(threshold));
    context.lineTo(width - pad.right, y(threshold));
    context.stroke();
    context.fillStyle = color("--threshold");
    context.textAlign = "right";
    context.fillText("100 ms threshold", width - pad.right - 3, y(threshold) - 8);
  }

  for (const { values, color, dashed } of series) {
    if (series.length === 1) {
      const fill = context.createLinearGradient(0, pad.top, 0, height - pad.bottom);
      fill.addColorStop(0, "#35868a38");
      fill.addColorStop(1, "#35868a00");
      context.fillStyle = fill;
      context.beginPath();
      context.moveTo(x(times[0]), y(0));
      values.forEach((value, index) => context.lineTo(x(times[index]), y(value)));
      context.lineTo(x(times.at(-1)), y(0));
      context.closePath();
      context.fill();
    }
    context.strokeStyle = color;
    context.lineWidth = 1.65;
    context.setLineDash(dashed ? [5, 4] : []);
    context.beginPath();
    values.forEach((value, index) => context.lineTo(x(times[index]), y(value)));
    context.stroke();
  }
  context.strokeStyle = color("--cursor");
  context.lineWidth = 1;
  context.setLineDash([3, 4]);
  context.beginPath();
  context.moveTo(x(times[current]), pad.top);
  context.lineTo(x(times[current]), height - pad.bottom);
  context.stroke();
  for (const { values, color } of series) {
    context.fillStyle = color;
    context.beginPath();
    context.arc(x(times[current]), y(values[current]), 3.2, 0, 2 * Math.PI);
    context.fill();
  }
}

function selectedMetric() {
  const kind = metrics[metric.value];
  if (metric.value === "vms" && baseline.value === "kubernetes_hpa") {
    return { ...kind, title: "Active VMs and pods", axisUnit: "count", baselineUnit: "pods" };
  }
  return { ...kind, axisUnit: kind.unit, baselineUnit: kind.unit };
}

function draw() {
  if (!dataset || get("experiment").hidden) return;
  const selected = baseline.value;
  const current = Number(steps.value);
  const kind = selectedMetric();
  const times = dataset.traffic.map(([time]) => time);
  const arrivals = dataset.traffic.map(([, value]) => value);
  const eagle = dataset.runs.eagle_scale.trace.map((row) => row[kind.column]);
  const comparison = dataset.runs[selected].trace.map((row) => row[kind.column]);
  chart(get("traffic-chart"), [{ values: arrivals, color: color("--traffic") }], times, current);
  chart(get("metric-chart"), [
    { values: comparison, color: color("--baseline"), dashed: true },
    { values: eagle, color: color("--eagle") },
  ], times, current, metric.value === "latency" ? 100 : null);
  get("time-label").value = duration(times[current]);
  steps.setAttribute("aria-valuetext", duration(times[current]));
  const value = (number) => number.toFixed(kind.precision);
  get("step-values").textContent = `${formatter.format(arrivals[current])} requests/s · EAGLE-Scale ${value(eagle[current])} ${kind.unit} · ${policyNames[selected]} ${value(comparison[current])} ${kind.baselineUnit}`;
}

function renderSelection() {
  if (!dataset) return;
  const kind = selectedMetric();
  const reference = dataset.runs[baseline.value];
  const eagle = dataset.runs.eagle_scale;
  get("slip-workload").textContent = workload.selectedOptions[0].text;
  get("slip-baseline").textContent = policyNames[baseline.value];
  for (const [prefix, run] of [["eagle", eagle], ["baseline", reference]]) {
    get(prefix + "-cost").textContent = currency.format(run.cost);
    get(prefix + "-latency").textContent = formatter.format(run.p95) + " ms";
  }
  get("metric-title").textContent = kind.title;
  get("metric-unit").textContent = kind.axisUnit;
  const differentUnits = kind.unit !== kind.baselineUnit;
  get("eagle-name").textContent = differentUnits ? "EAGLE-Scale (VMs)" : "EAGLE-Scale";
  get("baseline-name").textContent = policyNames[baseline.value] + (differentUnits ? " (pods)" : "");
  for (const row of get("results-body").rows) {
    row.classList.toggle("selected-baseline", row.dataset.policy === baseline.value);
  }
  get("metric-chart").setAttribute("aria-label", `Sampled ${kind.title.toLowerCase()} for ${get("eagle-name").textContent} and ${get("baseline-name").textContent}`);
  draw();
}

function renderRun(url) {
  const { traffic, samples, runs } = dataset;
  renderPeak(traffic);
  const elapsed = samples * dataset.intervalSeconds;
  get("run-description").textContent = `${workload.selectedOptions[0].text} · ${duration(elapsed)} · ${formatter.format(samples)} simulated steps`;
  const download = get("download");
  download.href = url;
  download.hidden = false;
  const body = get("results-body");
  body.replaceChildren();
  for (const [key, run] of Object.entries(runs)) {
    const row = body.insertRow();
    const heading = document.createElement("th");
    heading.scope = "row";
    heading.textContent = policyNames[key];
    row.dataset.policy = key;
    row.append(heading);
    for (const value of [currency.format(run.cost), `${run.p95.toFixed(2)} ms`, `${run.sla.toFixed(2)}%`, formatter.format(run.drops)]) {
      row.insertCell().textContent = value;
    }
  }
  steps.max = traffic.length - 1;
  steps.value = traffic.reduce((peak, [, load], index) => load > traffic[peak][1] ? index : peak, 0);
  get("experiment").hidden = false;
  renderSelection();
}

async function load() {
  if (playbackFrame !== undefined || remainingPlayback) stopPlayback();
  request?.abort();
  const current = new AbortController();
  request = current;
  const selected = workload.value;
  dataset = null;
  get("download").hidden = true;
  get("experiment").hidden = true;
  get("load-error").hidden = true;
  get("loading").hidden = false;
  get("run-description").textContent = "";
  get("run-peak").hidden = true;
  get("slip-workload").textContent = "Awaiting data";
  get("slip-baseline").textContent = "Baseline";
  for (const id of ["baseline-cost", "baseline-latency", "eagle-cost", "eagle-latency"]) get(id).textContent = "—";
  try {
    if (!Object.hasOwn(sampleCounts, selected)) throw new Error("Unknown workload");
    const url = `data/${selected}.json`;
    let data = cache.get(selected);
    if (!data) {
      const response = await fetch(url, { signal: current.signal });
      if (!response.ok) throw new Error("Simulation data was unavailable");
      data = await response.json();
      if (!isValidRun(data, selected)) throw new Error("Invalid simulation data");
      cache.set(selected, data);
    }
    if (request !== current) return;
    dataset = data;
    renderRun(url);
  } catch (error) {
    if (request === current && error.name !== "AbortError") get("load-error").hidden = false;
  } finally {
    if (request === current) get("loading").hidden = true;
  }
}

get("controls").addEventListener("submit", (event) => event.preventDefault());
workload.addEventListener("change", load);
baseline.addEventListener("change", renderSelection);
metric.addEventListener("change", renderSelection);
steps.addEventListener("input", () => {
  if (playbackFrame !== undefined || remainingPlayback) stopPlayback();
  draw();
});
playButton.addEventListener("click", togglePlayback);
get("restart-trace").addEventListener("click", () => {
  stopPlayback();
  steps.value = 0;
  draw();
});
function updateMotionControl() {
  if (playbackFrame !== undefined || remainingPlayback) stopPlayback();
  playButton.textContent = reducedMotion.matches ? "Next step" : "Play trace";
}
reducedMotion.addEventListener("change", updateMotionControl);
updateMotionControl();
document.addEventListener("visibilitychange", () => {
  if (document.hidden && playbackFrame !== undefined) stopPlayback(true);
});
get("retry").addEventListener("click", load);
new ResizeObserver(draw).observe(get("traffic-chart"));
load();
