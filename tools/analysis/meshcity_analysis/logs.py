"""Reading the per-phone CSV log files of one run (docs/SPEC.md §8)."""

from __future__ import annotations

import io
from dataclasses import dataclass
from pathlib import Path

import pandas as pd

COLUMNS = [
    "localTsMs",
    "event",
    "type",
    "originId",
    "seq",
    "lastHopId",
    "ttl",
    "hops",
    "rssi",
    "sentAt",
    "queueDepth",
    "detail",
]
INT_COLUMNS = [
    "localTsMs",
    "originId",
    "seq",
    "lastHopId",
    "ttl",
    "hops",
    "rssi",
    "sentAt",
    "queueDepth",
]


@dataclass(frozen=True)
class PhoneLog:
    """One phone's log: header values and the event rows."""

    origin_id: int
    meta: dict[str, str]
    events: pd.DataFrame

    @property
    def clock_offset_ms(self) -> int | None:
        """SNTP offset of this phone, or None if unknown (docs/SPEC.md §7.3)."""
        value = self.meta.get("meta.clockOffsetMs", "null")
        return None if value == "null" else int(value)

    @property
    def roster(self) -> list[int]:
        """Origin ids taking part in the run."""
        value = self.meta.get("roster", "")
        return [int(x) for x in value.split(",") if x]


def read_phone_log(path: Path) -> PhoneLog:
    """Reads one `run_XXXX_phone_YY.csv` file."""
    meta: dict[str, str] = {}
    body: list[str] = []
    for line in path.read_text(encoding="utf-8").splitlines():
        if line.startswith("# "):
            key, _, value = line[2:].partition("=")
            meta[key] = value
        else:
            body.append(line)
    events = pd.read_csv(io.StringIO("\n".join(body)), dtype={"detail": "string", "type": "string"})
    for column in COLUMNS:
        if column not in events.columns:
            events[column] = pd.NA
    for column in INT_COLUMNS:
        events[column] = pd.to_numeric(events[column], errors="coerce").astype("Int64")
    return PhoneLog(origin_id=int(meta["meta.originId"]), meta=meta, events=events[COLUMNS])


def read_run(folder: Path) -> list[PhoneLog]:
    """Reads every phone log of one run folder, sorted by origin id."""
    paths = sorted(folder.glob("run_*_phone_*.csv"))
    if not paths:
        raise FileNotFoundError(f"no run_*_phone_*.csv files in {folder}")
    return sorted((read_phone_log(p) for p in paths), key=lambda log: log.origin_id)
