import { cp, mkdir, readFile, rm, writeFile } from "node:fs/promises";
import { resolve } from "node:path";
import { fileURLToPath } from "node:url";
import { isValidRun, sampleCounts } from "../trace.js";

const explorer = fileURLToPath(new URL("../", import.meta.url));
const output = resolve(explorer, "../dist");
const records = (await readFile(resolve(explorer, "data/recordings.jsonl"), "utf8")).trimEnd().split("\n");
const pending = new Set(Object.keys(sampleCounts));
const files = records.map((line) => {
  const run = JSON.parse(line);
  if (!pending.delete(run.workload) || !isValidRun(run, run.workload)) {
    throw new Error("Invalid or duplicate workload in recordings.jsonl");
  }
  return [run.workload, line];
});
if (pending.size) throw new Error("Missing recordings for " + [...pending].join(", "));

await rm(output, { recursive: true, force: true });
await mkdir(resolve(output, "data"), { recursive: true });
for (const path of ["index.html", "styles.css", "app.js", "trace.js", "mark.svg"]) {
  await cp(resolve(explorer, path), resolve(output, path), { recursive: true });
}
for (const [name, line] of files) {
  await writeFile(resolve(output, "data", name + ".json"), line + "\n");
}
console.log("Built the static explorer in dist/.");
