"""HTML reports with plotly (docs/SPEC.md §9)."""

from __future__ import annotations

import html
from pathlib import Path

import pandas as pd
import plotly.express as px
import plotly.graph_objects as go

from meshcity_analysis.metrics import RunAnalysis


def _figure_html(figures: list[go.Figure]) -> str:
    parts = []
    for i, figure in enumerate(figures):
        parts.append(
            figure.to_html(full_html=False, include_plotlyjs="inline" if i == 0 else False)
        )
    return "\n".join(parts)


def _page(title: str, body: str) -> str:
    return (
        "<!DOCTYPE html><html><head><meta charset='utf-8'>"
        f"<title>{html.escape(title)}</title>"
        "<style>body{font-family:sans-serif;margin:24px}table{border-collapse:collapse}"
        "td,th{border:1px solid #ccc;padding:4px 8px;text-align:right}</style></head>"
        f"<body><h1>{html.escape(title)}</h1>{body}</body></html>"
    )


def write_run_report(analysis: RunAnalysis, path: Path) -> None:
    """Writes the self-contained report of one run."""
    s = analysis.summary
    summary_table = pd.DataFrame([s]).T.rename(columns={0: "value"}).to_html()
    figures: list[go.Figure] = []
    if not analysis.matrix.empty:
        figures.append(
            px.imshow(
                analysis.matrix,
                text_auto=".0f",
                zmin=0,
                zmax=100,
                color_continuous_scale="RdYlGn",
                labels={"x": "receiver", "y": "origin", "color": "delivered %"},
                title="Delivery % by origin (rows) and receiver (columns)",
            )
        )
    delivered = analysis.pairs[analysis.pairs["delivered"]].dropna(subset=["latencyMs"])
    if len(delivered):
        figures.append(px.histogram(delivered, x="latencyMs", nbins=40, title="Latency (ms)"))
        figures.append(
            px.box(delivered, x="hops", y="latencyMs", points="outliers", title="Latency by hops")
        )
    if len(analysis.stats):
        figures.append(
            px.line(
                analysis.stats.sort_values("localTsMs"),
                x="localTsMs",
                y="queueDepth",
                color="phone",
                title="Burst queue depth per phone",
            )
        )
    missing = analysis.pairs[~analysis.pairs["delivered"]][["originId", "seq", "receiverId"]]
    body = (
        f"<h2>Summary</h2>{summary_table}"
        f"<p>Delivered pairs with unknown latency (clock offset missing): "
        f"{analysis.unknown_latency_pairs}</p>"
        f"{_figure_html(figures)}"
        f"<h2>Missing deliveries ({len(missing)})</h2>{missing.to_html(index=False)}"
    )
    path.write_text(_page(f"MeshCity run {s['runId']}", body), encoding="utf-8")


def write_sweep_report(summaries: pd.DataFrame, path: Path, p95_limit_ms: float) -> None:
    """Writes the threshold charts for many runs."""
    data = summaries.copy()
    data["load"] = data["devices"] * data["rateMilliPerSec"] / 1000
    figures: list[go.Figure] = []
    for x, title in [
        ("load", "total load (devices × messages/s per device)"),
        ("burstMs", "burst length (ms)"),
        ("k", "k (suppression threshold)"),
        ("secondaryPhy", "secondary PHY"),
    ]:
        if data[x].nunique() < 2:
            continue
        ordered = data.sort_values(x)
        # Scatter, not lines: several runs can share an x value.
        delivery = px.scatter(ordered, x=x, y="deliveryPct", hover_data=["runId"])
        delivery.add_hline(y=99, line_dash="dash", annotation_text="99 %")
        delivery.update_layout(title=f"Delivery % vs {title}")
        latency = px.scatter(ordered, x=x, y="latencyP95Ms", hover_data=["runId"])
        latency.add_hline(y=p95_limit_ms, line_dash="dash", annotation_text="p95 limit")
        latency.update_layout(title=f"p95 latency (ms) vs {title}")
        figures += [delivery, latency]
    table = data.sort_values("runId").to_html(index=False)
    path.write_text(
        _page("MeshCity sweep", f"{_figure_html(figures)}<h2>All runs</h2>{table}"),
        encoding="utf-8",
    )
