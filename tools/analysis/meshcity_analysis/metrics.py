"""Run metrics exactly as defined in docs/SPEC.md §9."""

from __future__ import annotations

import sys
from dataclasses import dataclass

import pandas as pd

from meshcity_analysis.logs import PhoneLog

SUMMARY_COLUMNS = [
    "runId",
    "devices",
    "rateMilliPerSec",
    "burstMs",
    "secondaryPhy",
    "txPower",
    "ttl",
    "k",
    "packetSize",
    "sent",
    "expectedPairs",
    "deliveredPairs",
    "deliveryPct",
    "latencyP50Ms",
    "latencyP95Ms",
    "latencyMaxMs",
    "txPerMessage",
    "suppressionPct",
    "maxQueueDepth",
    "corrupt",
    "advErrors",
    "scanErrors",
]
CONFIG_KEYS = ["rateMilliPerSec", "burstMs", "secondaryPhy", "txPower", "ttl", "k", "packetSize"]


@dataclass(frozen=True)
class RunAnalysis:
    """Everything the report needs for one run."""

    summary: dict[str, object]
    pairs: pd.DataFrame
    """One row per expected pair (originId, seq, receiverId, delivered, latencyMs, hops)."""
    matrix: pd.DataFrame
    """Delivery percent, index = originId, columns = receiverId."""
    stats: pd.DataFrame
    """STATS rows of every phone: phone, localTsMs, queueDepth."""
    unknown_latency_pairs: int


def _rows(log: PhoneLog, event: str, data_only: bool = True) -> pd.DataFrame:
    events = log.events
    selected = events[events["event"] == event]
    if data_only:
        selected = selected[selected["type"] == "DATA"]
    return selected


def analyze(logs: list[PhoneLog]) -> RunAnalysis:
    """Computes every SPEC §9 metric for one run."""
    by_id = {log.origin_id: log for log in logs}
    reference = next((log for log in logs if log.meta.get("meta.coordinator") == "true"), logs[0])
    roster = reference.roster or sorted(by_id)
    offsets = {log.origin_id: log.clock_offset_ms for log in logs}
    missing_files = sorted(set(roster) - set(by_id))
    if missing_files:
        print(f"warning: no log file for roster phones {missing_files}", file=sys.stderr)

    sent_frames = [_rows(log, "SENT")[["originId", "seq", "sentAt"]] for log in logs]
    sent = pd.concat(sent_frames, ignore_index=True).drop_duplicates(["originId", "seq"])
    sent = sent[sent["originId"].isin(roster)]

    received_frames = []
    for log in logs:
        rows = _rows(log, "RECEIVED")[["originId", "seq", "localTsMs", "hops", "lastHopId"]].copy()
        rows["receiverId"] = log.origin_id
        received_frames.append(rows)
    received = pd.concat(received_frames, ignore_index=True).drop_duplicates(
        ["originId", "seq", "receiverId"]
    )

    expected = sent.merge(pd.DataFrame({"receiverId": roster}), how="cross")
    expected = expected[expected["originId"] != expected["receiverId"]]
    pairs = expected.merge(
        received, on=["originId", "seq", "receiverId"], how="left", indicator=True
    )
    pairs["delivered"] = pairs.pop("_merge") == "both"
    off_r = pairs["receiverId"].map(offsets).astype("Float64")
    off_o = pairs["originId"].map(offsets).astype("Float64")
    recv = pairs["localTsMs"].astype("Float64")
    sent_at = pairs["sentAt"].astype("Float64")
    pairs["latencyMs"] = ((recv + off_r) - (sent_at + off_o)).astype(float)
    delivered = pairs[pairs["delivered"]]
    unknown = int(delivered["latencyMs"].isna().sum())
    latencies = delivered["latencyMs"].dropna()

    def relay_count(event: str) -> int:
        rows = pd.concat([_rows(log, event)[["originId", "seq"]] for log in logs])
        return len(rows.merge(sent[["originId", "seq"]], on=["originId", "seq"]))

    relayed = relay_count("RELAYED")
    cancelled = relay_count("RELAY_CANCELLED")
    suppressed = relay_count("SUPPRESSED")
    resent = relay_count("RESENT")
    stats = pd.concat(
        [_rows(log, "STATS", data_only=False).assign(phone=log.origin_id) for log in logs],
        ignore_index=True,
    )[["phone", "localTsMs", "queueDepth"]]

    def count(event: str) -> int:
        return sum(len(_rows(log, event, data_only=False)) for log in logs)

    matrix = (
        pairs.groupby(["originId", "receiverId"])["delivered"].mean().mul(100).unstack()
        if len(pairs)
        else pd.DataFrame()
    )
    summary: dict[str, object] = {
        "runId": int(reference.meta["meta.runId"]),
        "devices": len(roster),
        **{key: _config_value(reference, key) for key in CONFIG_KEYS},
        "sent": len(sent),
        "expectedPairs": len(pairs),
        "deliveredPairs": int(pairs["delivered"].sum()),
        "deliveryPct": round(100 * pairs["delivered"].mean(), 2) if len(pairs) else float("nan"),
        "latencyP50Ms": _quantile(latencies, 0.50),
        "latencyP95Ms": _quantile(latencies, 0.95),
        "latencyMaxMs": float(latencies.max()) if len(latencies) else float("nan"),
        "txPerMessage": round((len(sent) + relayed + resent - cancelled) / len(sent), 3)
        if len(sent)
        else float("nan"),
        "suppressionPct": round(100 * (suppressed + cancelled) / (suppressed + relayed), 2)
        if suppressed + relayed
        else float("nan"),
        "maxQueueDepth": int(stats["queueDepth"].dropna().max())
        if stats["queueDepth"].notna().any()
        else 0,
        "corrupt": count("CORRUPT"),
        "advErrors": count("ADV_ERROR"),
        "scanErrors": count("SCAN_ERROR"),
    }
    return RunAnalysis(summary, pairs, matrix, stats, unknown)


def _config_value(log: PhoneLog, key: str) -> object:
    value = log.meta.get(f"config.{key}", "")
    return int(value) if value.lstrip("-").isdigit() else value


def _quantile(values: pd.Series, q: float) -> float:
    return round(float(values.quantile(q)), 1) if len(values) else float("nan")
