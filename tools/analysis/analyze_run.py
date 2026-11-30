"""Analyzes one run folder: writes report.html and summary.csv (docs/SPEC.md §9)."""

from __future__ import annotations

import argparse
from pathlib import Path

import pandas as pd

from meshcity_analysis.logs import read_run
from meshcity_analysis.metrics import SUMMARY_COLUMNS, analyze
from meshcity_analysis.report import write_run_report


def main() -> None:
    """Command-line entry point."""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("run_folder", type=Path, help="folder with run_XXXX_phone_YY.csv files")
    args = parser.parse_args()
    analysis = analyze(read_run(args.run_folder))
    pd.DataFrame([analysis.summary], columns=SUMMARY_COLUMNS).to_csv(
        args.run_folder / "summary.csv", index=False
    )
    write_run_report(analysis, args.run_folder / "report.html")
    s = analysis.summary
    print(
        f"run {s['runId']}: {s['deliveredPairs']}/{s['expectedPairs']} delivered "
        f"({s['deliveryPct']} %), p95 {s['latencyP95Ms']} ms"
    )


if __name__ == "__main__":
    main()
