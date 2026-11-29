package com.citymesh.poc.contract

/** Called for every received advertisement carrying our Service Data. */
fun interface ReceiveListener {
    /** [bytes] = the Service Data of UUID 0xFFF0; [atMs] = local wall-clock time. */
    fun onReceive(
        bytes: ByteArray,
        rssiDbm: Int,
        atMs: Long,
    )
}
