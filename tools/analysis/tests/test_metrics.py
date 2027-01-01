"""Tests against the synthetic logs in docs/samples/run_0001 (see its README)."""

from __future__ import annotations

import math
from pathlib import Path

import pandas as pd

from meshcity_analysis.logs import read_run
from meshcity_analysis.metrics import SUMMARY_COLUMNS, analyze
from meshcity_analysis.report import write_run_report, write_sweep_report

SAMPLE = Path(__file__).resolve().parents[3] / "docs" / "samples" / "run_0001"


def test_delivery_counts_match_the_sample_readme() -> None:
    s = analyze(read_run(SAMPLE)).summary
    assert s["devices"] == 3
    assert s["sent"] == 9
    assert s["expectedPairs"] == 18
    assert s["deliveredPairs"] == 17
    assert s["deliveryPct"] == 94.44


def test_the_one_missing_pair_is_origin_1_seq_2_at_phone_3() -> None:
    pairs = analyze(read_run(SAMPLE)).pairs
    missing = pairs[~pairs["delivered"]]
    assert missing[["originId", "seq", "receiverId"]].values.tolist() == [[1, 2, 3]]


def test_latency_is_unknown_for_phone_3_pairs() -> None:
    analysis = analyze(read_run(SAMPLE))
    delivered = analysis.pairs[analysis.pairs["delivered"]]
    involves_3 = (delivered["originId"] == 3) | (delivered["receiverId"] == 3)
    assert analysis.unknown_latency_pairs == int(involves_3.sum())
    assert delivered.loc[~involves_3, "latencyMs"].gt(0).all()


def test_costs_match_the_sample() -> None:
    s = analyze(read_run(SAMPLE)).summary
    assert s["txPerMessage"] == 2.0
    assert s["suppressionPct"] == round(100 * 8 / 17, 2)
    assert s["k"] == 1
    assert s["corrupt"] == 0


def test_missing_sent_at_gives_unknown_latency_not_a_crash(tmp_path: Path) -> None:
    for source in SAMPLE.glob("*.csv"):
        text = source.read_text(encoding="utf-8")
        if source.name.endswith("phone_01.csv"):
            lines = text.splitlines()
            index = next(i for i, line in enumerate(lines) if ",SENT," in line)
            cells = lines[index].split(",")
            cells[9] = ""
            lines[index] = ",".join(cells)
            text = "\n".join(lines) + "\n"
        (tmp_path / source.name).write_text(text, encoding="utf-8")
    analysis = analyze(read_run(tmp_path))
    assert analysis.summary["deliveredPairs"] == 17


def test_failure_matrix_shape() -> None:
    matrix = analyze(read_run(SAMPLE)).matrix
    assert abs(matrix.loc[1, 3] - 100 * 2 / 3) < 1e-9
    assert math.isnan(matrix.loc[1, 1])


def test_reports_are_written(tmp_path: Path) -> None:
    analysis = analyze(read_run(SAMPLE))
    write_run_report(analysis, tmp_path / "report.html")
    assert "MeshCity run 1" in (tmp_path / "report.html").read_text(encoding="utf-8")
    second = {**analysis.summary, "runId": 2, "devices": 5, "deliveryPct": 99.5}
    summaries = pd.DataFrame([analysis.summary, second], columns=SUMMARY_COLUMNS)
    write_sweep_report(summaries, tmp_path / "sweep.html", p95_limit_ms=10_000)
    assert "Delivery % vs total load" in (tmp_path / "sweep.html").read_text(encoding="utf-8")


def test_old_logs_without_the_new_parameters_give_the_same_result(tmp_path: Path) -> None:
    for source in SAMPLE.glob("*.csv"):
        lines = source.read_text(encoding="utf-8").splitlines()
        new = ("# config.resendMax=", "# config.gpsLog=")
        old = [line for line in lines if not line.startswith(new)]
        assert len(old) == len(lines) - 2
        (tmp_path / source.name).write_text("\n".join(old) + "\n", encoding="utf-8")
    assert analyze(read_run(tmp_path)).summary == analyze(read_run(SAMPLE)).summary


def test_resends_count_as_transmissions_not_as_sent(tmp_path: Path) -> None:
    for source in SAMPLE.glob("*.csv"):
        text = source.read_text(encoding="utf-8")
        if source.name.endswith("phone_01.csv"):
            lines = text.splitlines()
            index = next(i for i, line in enumerate(lines) if ",SENT,DATA," in line)
            lines.insert(index + 1, lines[index].replace(",SENT,", ",RESENT,", 1))
            lines.append("1764441700000,LOCATION,,,,,,,,,,lat=32.0;lon=34.0;accM=5;ageMs=10")
            text = "\n".join(lines) + "\n"
        (tmp_path / source.name).write_text(text, encoding="utf-8")
    s = analyze(read_run(tmp_path)).summary
    assert s["sent"] == 9
    assert s["txPerMessage"] == round((9 + 9 + 1) / 9, 3)


def test_cancelled_queued_relays_count_as_suppressed_not_sent(tmp_path: Path) -> None:
    for source in SAMPLE.glob("*.csv"):
        text = source.read_text(encoding="utf-8")
        if source.name.endswith("phone_02.csv"):
            lines = text.splitlines()
            index = next(i for i, line in enumerate(lines) if ",RELAYED,DATA," in line)
            lines.insert(index + 1, lines[index].replace(",RELAYED,", ",RELAY_CANCELLED,", 1))
            text = "\n".join(lines) + "\n"
        (tmp_path / source.name).write_text(text, encoding="utf-8")
    s = analyze(read_run(tmp_path)).summary
    assert s["txPerMessage"] == round((9 + 9 - 1) / 9, 3)
    assert s["suppressionPct"] == round(100 * 9 / 17, 2)
