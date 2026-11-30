# MeshCity analysis tools

```bash
pip install -e "tools/analysis[dev]"
tools/collect_logs.sh logs                              # pull CSVs from every phone over adb
python tools/analysis/analyze_run.py logs/run_0001      # -> report.html, summary.csv
python tools/analysis/analyze_sweep.py logs --p95-limit-ms 10000   # -> logs/sweep.html
```

Metrics are defined in `docs/SPEC.md` §9. Tests use the synthetic logs in `docs/samples/run_0001`.
