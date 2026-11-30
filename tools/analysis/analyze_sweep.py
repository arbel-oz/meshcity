"""Compares many runs: reads every summary.csv below a folder and writes sweep.html."""

from __future__ import annotations

import argparse
from pathlib import Path

import pandas as pd

from meshcity_analysis.report import write_sweep_report


def main() -> None:
    """Command-line entry point."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path, help="folder that contains run folders")
    parser.add_argument("--p95-limit-ms", type=float, default=10_000, help="latency threshold line")
    args = parser.parse_args()
    paths = sorted(args.folder.glob("*/summary.csv"))
    if not paths:
        raise SystemExit(f"no */summary.csv under {args.folder}; run analyze_run.py first")
    summaries = pd.concat([pd.read_csv(p) for p in paths], ignore_index=True)
    write_sweep_report(summaries, args.folder / "sweep.html", args.p95_limit_ms)
    print(f"{len(summaries)} runs -> {args.folder / 'sweep.html'}")


if __name__ == "__main__":
    main()
