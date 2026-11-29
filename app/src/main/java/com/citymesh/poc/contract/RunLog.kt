package com.citymesh.poc.contract

/**
 * Opens and closes the per-run CSV file (SPEC §8). Implemented in `metrics/`, called by `run/`:
 * [openRun] at ARMED, [closeRun] at DONE. Events logged while no run is open are not written to
 * a file (they still reach the live counters). Call [openRun] before logging PHASE ARMED and
 * [closeRun] after logging PHASE DONE, so both rows are in the file.
 */
interface RunLog {
    /** Creates the run's file and writes the header lines. */
    fun openRun(header: RunHeader)

    /** Flushes and closes the current file, if any. */
    fun closeRun()
}
