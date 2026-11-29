package com.citymesh.poc.engine

import com.citymesh.poc.contract.BurstParams
import com.citymesh.poc.contract.BurstTag
import com.citymesh.poc.contract.Capabilities
import com.citymesh.poc.contract.Radio
import com.citymesh.poc.contract.ReceiveListener

/** Radio that records enqueued bursts and lets tests inject receptions. */
class FakeRadio : Radio {
    val sent = mutableListOf<Pair<ByteArray, BurstParams>>()
    private var listener: ReceiveListener? = null

    override val capabilities = Capabilities(true, true, true, 1650)
    override val queueDepth: Int get() = 0
    override val activeBursts: Int get() = 0
    override val maxSets: Int get() = 4

    override fun start(listener: ReceiveListener) {
        this.listener = listener
    }

    override fun enqueue(
        bytes: ByteArray,
        params: BurstParams,
        tag: BurstTag,
    ) {
        sent += bytes to params
    }

    override fun stop() {
        listener = null
    }

    fun receive(
        bytes: ByteArray,
        rssiDbm: Int,
    ) {
        listener?.onReceive(bytes, rssiDbm, 0)
    }
}
