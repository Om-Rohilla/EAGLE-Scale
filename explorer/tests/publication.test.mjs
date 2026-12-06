import assert from "node:assert/strict";
import { execFile } from "node:child_process";
import { mkdtemp, readFile, readdir, rm, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { test } from "node:test";
import { fileURLToPath } from "node:url";
import { promisify } from "node:util";

const run = promisify(execFile);
const exporter = fileURLToPath(new URL("../scripts/export-data.mjs", import.meta.url));

test("failed or overlapping exports preserve the published generation", async (t) => {
  const dir = await mkdtemp(join(tmpdir(), "eagle-publication-"));
  t.after(() => rm(dir, { recursive: true, force: true }));
  const published = join(dir, "recordings.jsonl");
  const pending = join(dir, ".recordings.pending");
  await writeFile(published, "previous generation");
  const exportData = () => run(process.execPath, [exporter, join(dir, "absent-input"), dir]);

  await assert.rejects(exportData, /ENOENT/);
  assert.deepEqual(await readdir(dir), ["recordings.jsonl"]);
  assert.equal(await readFile(published, "utf8"), "previous generation");

  await writeFile(pending, "another writer");
  await assert.rejects(exportData, /EEXIST/);
  assert.equal(await readFile(pending, "utf8"), "another writer");
  assert.equal(await readFile(published, "utf8"), "previous generation");
});
