#!/bin/bash
# EAGLE-Scale Experiment Suite
# Runs all 6 workloads × 4 policies = 24 experiments

echo "╔══════════════════════════════════════════╗"
echo "║    EAGLE-Scale Full Experiment Suite     ║"
echo "╚══════════════════════════════════════════╝"

cd ~/eagle-scale/eagle-scale-sim
source ~/eagle-scale/venv/bin/activate

WORKLOADS=("increasing" "periodic" "unpredictable" "flight" "flashcrowd" "multiseason")
POLICIES=("average_load" "load_aware" "kubernetes_hpa" "eagle_scale")

TOTAL=$((${#WORKLOADS[@]} * ${#POLICIES[@]}))
COUNT=0

for workload in "${WORKLOADS[@]}"; do
    for policy in "${POLICIES[@]}"; do
        COUNT=$((COUNT + 1))
        echo ""
        echo "═══════════════════════════════════════════"
        echo "[$COUNT/$TOTAL] Workload=$workload  Policy=$policy"
        echo "═══════════════════════════════════════════"
        mvn -q exec:java \
          -Dexec.mainClass="com.eaglescale.EagleScaleSimulation" \
          -Dexec.args="$workload $policy"
        echo ""
    done
done

echo ""
echo "╔══════════════════════════════════════════╗"
echo "║      All $TOTAL experiments complete!         ║"
echo "╠══════════════════════════════════════════╣"
echo "║  Results in: results/                    ║"
echo "║  Run: python3 python_models/generate_graphs.py  ║"
echo "╚══════════════════════════════════════════╝"
