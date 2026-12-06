import { cp, mkdir, rm } from "node:fs/promises";
import { resolve } from "node:path";
import { fileURLToPath } from "node:url";

const explorer = fileURLToPath(new URL("../", import.meta.url));
const output = resolve(explorer, "../dist");
await rm(output, { recursive: true, force: true });
await mkdir(output, { recursive: true });
for (const path of ["index.html", "styles.css", "app.js", "trace.js", "mark.svg", "data"]) {
  await cp(resolve(explorer, path), resolve(output, path), { recursive: true });
}
console.log("Built the static explorer in dist/.");
