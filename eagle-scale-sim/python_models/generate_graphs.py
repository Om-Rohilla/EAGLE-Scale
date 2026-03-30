"""
EAGLE-Scale Graph Generator.
Reads experiment CSVs and generates publication-quality plots for the research paper.
"""
import matplotlib
matplotlib.use('Agg')  # Non-interactive backend
import matplotlib.pyplot as plt
import pandas as pd
import numpy as np
import os
import glob

RESULTS_DIR = os.path.expanduser("~/eagle-scale/eagle-scale-sim/results")
plt.rcParams.update({'font.size': 11, 'figure.dpi': 150})


def load_summaries():
    """Load all summary CSV files into a DataFrame with proper types."""
    files = glob.glob(os.path.join(RESULTS_DIR, "*_summary.csv"))
    if not files:
        print("No summary files found. Run experiments first!")
        return None

    rows = []
    for f in files:
        data = {}
        df = pd.read_csv(f)
        for _, row in df.iterrows():
            key = str(row['metric'])
            val = row['value']
            # Keep policy and workload as strings, convert rest to float
            if key in ('policy', 'workload'):
                data[key] = str(val)
            else:
                try:
                    data[key] = float(val)
                except (ValueError, TypeError):
                    data[key] = 0.0
        rows.append(data)

    result = pd.DataFrame(rows)
    print(f"Loaded {len(result)} experiment results")
    print(f"Policies found: {result['policy'].unique().tolist()}")
    print(f"Workloads found: {result['workload'].unique().tolist()}")
    return result


def plot_sla_violations():
    """Bar chart: SLA violation rate by policy."""
    df = load_summaries()
    if df is None:
        return

    # Group by policy, average across workloads
    policies = df.groupby('policy')['sla_violations_pct'].mean().sort_values()
    
    color_map = {'average_load': '#ff6b6b', 'load_aware': '#ffa502',
                 'kubernetes_hpa': '#70a1ff', 'eagle_scale': '#2ed573'}
    colors = [color_map.get(p, '#999') for p in policies.index]
    labels = {'average_load': 'Avg Load', 'load_aware': 'Load-Aware\n(Base Paper)',
              'kubernetes_hpa': 'K8s HPA', 'eagle_scale': 'EAGLE-Scale'}

    fig, ax = plt.subplots(figsize=(8, 5))
    bars = ax.bar([labels.get(p, p) for p in policies.index], policies.values,
                  color=colors, edgecolor='black', linewidth=0.5)
    ax.set_ylabel('SLA Violation Rate (%)', fontsize=12)
    ax.set_title('Average SLA Violations Across All Workloads', fontsize=14, fontweight='bold')
    ax.bar_label(bars, fmt='%.2f%%', fontsize=9)
    plt.tight_layout()
    plt.savefig(f'{RESULTS_DIR}/sla_violations.png')
    plt.close()
    print("Saved: sla_violations.png")


def plot_cost_comparison():
    """Bar chart: average cost by policy."""
    df = load_summaries()
    if df is None:
        return

    policies = df.groupby('policy')['total_cost'].mean().sort_values()
    color_map = {'average_load': '#ff6b6b', 'load_aware': '#ffa502',
                 'kubernetes_hpa': '#70a1ff', 'eagle_scale': '#2ed573'}
    colors = [color_map.get(p, '#999') for p in policies.index]
    labels = {'average_load': 'Avg Load', 'load_aware': 'Load-Aware\n(Base Paper)',
              'kubernetes_hpa': 'K8s HPA', 'eagle_scale': 'EAGLE-Scale'}

    fig, ax = plt.subplots(figsize=(8, 5))
    bars = ax.bar([labels.get(p, p) for p in policies.index], policies.values,
                  color=colors, edgecolor='black', linewidth=0.5)
    ax.set_ylabel('Average Cost ($)', fontsize=12)
    ax.set_title('Average Infrastructure Cost per Workload', fontsize=14, fontweight='bold')
    ax.bar_label(bars, fmt='$%.2f', fontsize=9)
    plt.tight_layout()
    plt.savefig(f'{RESULTS_DIR}/cost_comparison.png')
    plt.close()
    print("Saved: cost_comparison.png")


def plot_response_timeline(workload="flashcrowd"):
    """Line chart: response time during specific workload."""
    policies = ['average_load', 'load_aware', 'kubernetes_hpa', 'eagle_scale']
    colors = ['#ff6b6b', '#ffa502', '#70a1ff', '#2ed573']
    labels_list = ['Avg Load', 'Load-Aware (Base)', 'K8s HPA', 'EAGLE-Scale']

    fig, ax = plt.subplots(figsize=(12, 5))
    plotted = False

    for policy, color, label in zip(policies, colors, labels_list):
        filepath = os.path.join(RESULTS_DIR, f"{workload}_{policy}_timeseries.csv")
        if os.path.exists(filepath):
            ts = pd.read_csv(filepath)
            ax.plot(ts['time'], ts['response_time'], color=color,
                    linewidth=1.5, label=label, alpha=0.8)
            plotted = True

    if not plotted:
        print(f"No timeseries data found for {workload}")
        plt.close()
        return

    ax.axhline(y=100, color='red', linestyle='--', linewidth=1, alpha=0.5, label='SLA=100ms')
    ax.set_xlabel('Time (seconds)', fontsize=12)
    ax.set_ylabel('Response Time (ms)', fontsize=12)
    ax.set_title(f'Response Time: {workload.title()} Workload', fontsize=14, fontweight='bold')
    ax.legend(fontsize=10)
    ax.set_yscale('log')
    plt.tight_layout()
    plt.savefig(f'{RESULTS_DIR}/rt_{workload}.png')
    plt.close()
    print(f"Saved: rt_{workload}.png")


def plot_prediction_accuracy():
    """Bar chart: prediction RMSE by policy (only for policies that predict)."""
    df = load_summaries()
    if df is None:
        return

    # Filter to only policies with predictions (non-zero RMSE)
    df_pred = df[df['prediction_rmse'] > 0]
    if df_pred.empty:
        print("No prediction data found")
        return

    policies = df_pred.groupby('policy')['prediction_rmse'].mean().sort_values()
    color_map = {'load_aware': '#ffa502', 'eagle_scale': '#2ed573'}
    colors = [color_map.get(p, '#999') for p in policies.index]
    labels = {'load_aware': 'Load-Aware\n(Polynomial)', 'eagle_scale': 'EAGLE-Scale\n(Hybrid)'}

    fig, ax = plt.subplots(figsize=(7, 5))
    bars = ax.bar([labels.get(p, p) for p in policies.index], policies.values,
                  color=colors, edgecolor='black', linewidth=0.5)
    ax.set_ylabel('Prediction RMSE', fontsize=12)
    ax.set_title('Prediction Accuracy: Polynomial vs Hybrid', fontsize=14, fontweight='bold')
    ax.bar_label(bars, fmt='%.1f', fontsize=9)
    plt.tight_layout()
    plt.savefig(f'{RESULTS_DIR}/prediction_accuracy.png')
    plt.close()
    print("Saved: prediction_accuracy.png")


def plot_vm_timeline(workload="flashcrowd"):
    """Line chart: VM/resource count over time."""
    policies = ['average_load', 'load_aware', 'kubernetes_hpa', 'eagle_scale']
    colors = ['#ff6b6b', '#ffa502', '#70a1ff', '#2ed573']
    labels_list = ['Avg Load', 'Load-Aware (Base)', 'K8s HPA', 'EAGLE-Scale']

    fig, (ax1, ax2) = plt.subplots(2, 1, figsize=(12, 8), sharex=True)
    plotted_workload = False

    for policy, color, label in zip(policies, colors, labels_list):
        filepath = os.path.join(RESULTS_DIR, f"{workload}_{policy}_timeseries.csv")
        if os.path.exists(filepath):
            ts = pd.read_csv(filepath)
            if not plotted_workload:
                ax1.plot(ts['time'], ts['arrival_rate'], 'k-', linewidth=1.5,
                         label='Arrival Rate', alpha=0.7)
                plotted_workload = True
            ax2.plot(ts['time'], ts['vm_count'], color=color,
                     linewidth=1.5, label=label, alpha=0.8)

    if not plotted_workload:
        print(f"No timeseries data found for {workload}")
        plt.close()
        return

    ax1.set_ylabel('Arrival Rate (req/s)', fontsize=12)
    ax1.set_title(f'Scaling Behavior: {workload.title()} Workload', fontsize=14, fontweight='bold')
    ax1.legend(fontsize=10)
    ax2.set_xlabel('Time (seconds)', fontsize=12)
    ax2.set_ylabel('Resource Count', fontsize=12)
    ax2.legend(fontsize=10)
    plt.tight_layout()
    plt.savefig(f'{RESULTS_DIR}/scaling_{workload}.png')
    plt.close()
    print(f"Saved: scaling_{workload}.png")


def plot_dropped_requests():
    """Bar chart: dropped requests by policy."""
    df = load_summaries()
    if df is None:
        return

    policies = df.groupby('policy')['dropped_requests'].sum().sort_values()
    color_map = {'average_load': '#ff6b6b', 'load_aware': '#ffa502',
                 'kubernetes_hpa': '#70a1ff', 'eagle_scale': '#2ed573'}
    colors = [color_map.get(p, '#999') for p in policies.index]
    labels = {'average_load': 'Avg Load', 'load_aware': 'Load-Aware\n(Base Paper)',
              'kubernetes_hpa': 'K8s HPA', 'eagle_scale': 'EAGLE-Scale'}

    fig, ax = plt.subplots(figsize=(8, 5))
    bars = ax.bar([labels.get(p, p) for p in policies.index], policies.values,
                  color=colors, edgecolor='black', linewidth=0.5)
    ax.set_ylabel('Total Dropped Requests', fontsize=12)
    ax.set_title('Dropped Requests Comparison', fontsize=14, fontweight='bold')
    ax.bar_label(bars, fmt='%.0f', fontsize=9)
    plt.tight_layout()
    plt.savefig(f'{RESULTS_DIR}/dropped_requests.png')
    plt.close()
    print("Saved: dropped_requests.png")


def plot_full_comparison_table():
    """Generate a comprehensive summary table as an image."""
    df = load_summaries()
    if df is None:
        return

    # Create summary per policy
    summary = df.groupby('policy').agg({
        'mean_rt_ms': 'mean',
        'sla_violations_pct': 'mean',
        'total_cost': 'mean',
        'dropped_requests': 'sum',
        'avg_vm_count': 'mean',
        'avg_cpu_util_pct': 'mean'
    }).round(2)

    # Rename for display
    summary.columns = ['Mean RT (ms)', 'SLA Viol. (%)', 'Avg Cost ($)',
                        'Total Drops', 'Avg VMs', 'Avg CPU (%)']
    
    label_map = {'average_load': 'Avg Load', 'load_aware': 'Load-Aware',
                 'kubernetes_hpa': 'K8s HPA', 'eagle_scale': 'EAGLE-Scale'}
    summary.index = [label_map.get(p, p) for p in summary.index]

    # Save as CSV too
    summary.to_csv(f'{RESULTS_DIR}/full_comparison.csv')
    print("Saved: full_comparison.csv")
    print("\n" + "=" * 60)
    print("FULL COMPARISON TABLE")
    print("=" * 60)
    print(summary.to_string())
    print("=" * 60 + "\n")


if __name__ == "__main__":
    os.makedirs(RESULTS_DIR, exist_ok=True)

    print("=" * 50)
    print("EAGLE-Scale Graph Generator")
    print("=" * 50)

    plot_sla_violations()
    plot_cost_comparison()
    plot_prediction_accuracy()
    plot_dropped_requests()
    plot_response_timeline("flashcrowd")
    plot_response_timeline("flight")
    plot_response_timeline("periodic")
    plot_vm_timeline("flashcrowd")
    plot_vm_timeline("flight")
    plot_full_comparison_table()

    print("\nAll graphs generated in:", RESULTS_DIR)
