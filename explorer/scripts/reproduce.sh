#!/bin/sh
set -eu

explorer="$(CDPATH='' cd -- "$(dirname -- "$0")/.." && pwd)"
root="$(dirname "$explorer")"
scratch="$(mktemp -d)"
trap 'rm -rf "$scratch"' EXIT

mvn -q -B -f "$root/eagle-scale-sim/pom.xml" package dependency:build-classpath \
    -Dmdep.outputFile="$scratch/classpath"
classpath="$root/eagle-scale-sim/target/classes:$(cat "$scratch/classpath")"

cd "$scratch"
for workload in flashcrowd increasing periodic unpredictable flight multiseason; do
    for policy in average_load load_aware kubernetes_hpa eagle_scale; do
        printf 'Running %s / %s\n' "$workload" "$policy"
        if ! java -cp "$classpath" com.eaglescale.EagleScaleSimulation \
            "$workload" "$policy" --java-only > run.log 2>&1; then
            tail -20 run.log >&2
            exit 1
        fi
    done
done
node "$explorer/scripts/export-data.mjs" "$scratch/results" "$explorer/data"
