import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import { test } from "node:test";

const expected = {
  flashcrowd: 240,
  increasing: 240,
  periodic: 960,
  unpredictable: 480,
  flight: 5760,
  multiseason: 40320,
};

const recordings = (await readFile(new URL("../data/recordings.jsonl", import.meta.url), "utf8"))
  .trimEnd().split("\n").map((line) => JSON.parse(line));
assert.deepEqual(recordings.map(({ workload }) => workload).sort(), Object.keys(expected).sort());

for (const [name, count] of Object.entries(expected)) {
  test(`${name} has a matched and well-formed trace for all four policies`, () => {
    const dataset = recordings.find((run) => run.workload === name);
    const { workload, mode, intervalSeconds, samples, traffic, runs } = dataset;
    assert.equal(workload, name);
    assert.equal(mode, "java-only");
    assert.equal(samples, count);
    assert.equal(intervalSeconds, 15);
    assert.equal(traffic[0][0], 0);
    assert.equal(traffic.at(-1)[0], (count - 1) * intervalSeconds);
    assert.ok(traffic.length <= 481);
    assert.ok(traffic.every(([time, arrival], index) =>
      Number.isFinite(time) && Number.isFinite(arrival) &&
      time % intervalSeconds === 0 && arrival >= 0 && (!index || time > traffic[index - 1][0])));
    assert.deepEqual(Object.keys(runs), ["eagle_scale", "average_load", "load_aware", "kubernetes_hpa"]);
    for (const { cost, p95, sla, drops, trace } of Object.values(runs)) {
      assert.ok([cost, p95, sla, drops].every((value) => Number.isFinite(value) && value >= 0));
      assert.ok(sla <= 100);
      assert.equal(trace.length, traffic.length);
      assert.ok(trace.every((row) => row.length === 4 && row.every((value) => Number.isFinite(value) && value >= 0)));
    }
  });
}
