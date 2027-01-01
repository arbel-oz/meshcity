package com.citymesh.poc.contract

/**
 * Compile-time constants of the PoC. Values are binding; see SPEC §1.
 * Per-run parameters live in [RunConfig], not here.
 */
object Constants {
    /** 16-bit Service Data UUID that carries every packet on air. See SPEC §2. */
    const val SERVICE_UUID_16: Int = 0xFFF0

    /** Full 128-bit form of [SERVICE_UUID_16]. */
    const val SERVICE_UUID_STRING: String = "0000FFF0-0000-1000-8000-00805F9B34FB"

    /** Size of the packet header in bytes. See SPEC §3. */
    const val HEADER_SIZE: Int = 19

    /** Largest packet; HELLO and CONTROL are always this size. */
    const val MAX_PACKET_SIZE: Int = 220

    /** Smallest allowed DATA packet. */
    const val MIN_PACKET_SIZE: Int = 24

    /** Advertising interval in 0.625 ms units (160 = 100 ms, Android minimum). */
    const val ADV_INTERVAL_UNITS: Int = 160

    /** Concurrent advertising sets tried first; lowered at runtime. See SPEC §6.2. */
    const val MAX_SETS_START: Int = 4

    /** TTL of HELLO and CONTROL packets. */
    const val CONTROL_TTL: Int = 7

    /** RSSI that maps to the shortest relay delay. See SPEC §5.2. */
    const val RSSI_WEAK_DBM: Int = -100

    /** RSSI that maps to the longest relay delay. See SPEC §5.2. */
    const val RSSI_STRONG_DBM: Int = -40

    /** `minRssi` value meaning "filter off". */
    const val MIN_RSSI_OFF_DBM: Int = -127

    /** How long JOIN waits when no phone was heard before the run. See SPEC §7.1. */
    const val JOIN_WINDOW_SEC: Int = 20

    /** Interval between HELLOs during JOIN. */
    const val HELLO_INTERVAL_SEC: Int = 2

    /** JOIN stays open at least this long, so phones get several clock samples (SPEC §7.3). */
    const val JOIN_MIN_SEC: Int = 6

    /** A participant leaves JOIN when it hears no JOIN for this long. */
    const val JOIN_TIMEOUT_SEC: Int = 30

    /** Interval of repeated JOIN, START and STOP packets. */
    const val CONTROL_REPEAT_SEC: Int = 2

    /** How many times STOP is sent. */
    const val STOP_REPEATS: Int = 10

    /** Pause between two runs of a queue. */
    const val RUN_GAP_SEC: Int = 5

    /** Interval of RESULT_REQUEST (SPEC §7.5). */
    const val RESULT_REQUEST_SEC: Int = 4

    /** The coordinator stops waiting for results after this long. */
    const val RESULT_TIMEOUT_SEC: Int = 90

    /** A phone answers after a random delay up to this, so answers do not collide. */
    const val RESULT_REPLY_MAX_MS: Long = 3_000

    /** A phone sends the same result page at most this often. */
    const val RESULT_RESEND_SEC: Int = 8

    /** Interval between HELLOs in IDLE, ± [PRESENCE_JITTER_PCT] %. */
    const val PRESENCE_INTERVAL_SEC: Int = 10

    /** Jitter of [PRESENCE_INTERVAL_SEC]. */
    const val PRESENCE_JITTER_PCT: Int = 20

    /** A phone not heard for this long outside a run is shown as missing. */
    const val PHONE_MISSING_SEC: Int = 35

    /** Longest phone name in UTF-8 bytes (SPEC §4.2). */
    const val MAX_NAME_BYTES: Int = 24

    /** Longest chat text in UTF-8 bytes: what is left beside the longest name (SPEC §4.5). */
    const val MAX_CHAT_BYTES: Int = 175

    /** Delay from sending START to the run start. */
    const val START_DELAY_SEC: Int = 15

    /** Capacity of the per-run duplicate filter. */
    const val DEDUP_CAPACITY: Int = 65_536

    /** Interval of STATS events. */
    const val STATS_INTERVAL_MS: Long = 1_000

    /** A resend waits at least `burstMs` plus this. See SPEC §5.6. */
    const val RESEND_MARGIN_MS: Long = 300

    /** A resend waits at most this long. */
    const val RESEND_MAX_WAIT_MS: Long = 10_000

    /** With this many bursts waiting, a resend is left out. */
    const val RESEND_MAX_QUEUE: Int = 8

    /** Interval of position fixes and LOCATION events. See SPEC §7.7. */
    const val LOCATION_INTERVAL_SEC: Int = 10

    /** SNTP server used by clock sync. See SPEC §7.3. */
    const val SNTP_HOST: String = "time.google.com"

    /** Highest valid originId; ids are 1..MAX_ORIGIN_ID. */
    const val MAX_ORIGIN_ID: Int = 15
}
