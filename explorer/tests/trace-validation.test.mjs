import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import { isValidRun } from "../trace.js";

const example = JSON.parse(await readFile(new URL("../data/flashcrowd.json", import.meta.url)));

test("only matched, finite policy recordings reach the charts", () => {
  assert.ok(isValidRun(example, "flashcrowd"));
  assert.equal(isValidRun(example, "periodic"), false);
  for (const change of [
    (data) => data.runs.eagle_scale.trace.pop(),
    (data) => { data.traffic[1][0] = 0; },
    (data) => { data.runs.kubernetes_hpa.cost = null; },
    (data) => { data.runs.eagle_scale.trace[0][0] = Infinity; },
    (data) => { delete data.runs.average_load; },
  ]) {
    const copy = structuredClone(example);
    change(copy);
    assert.equal(isValidRun(copy, "flashcrowd"), false);
  }
});
