package com.citymesh.poc.engine

import com.citymesh.poc.contract.BurstParams
import com.citymesh.poc.contract.BurstTag
import com.citymesh.poc.contract.Capabilities
import com.citymesh.poc.contract.Radio
import com.citymesh.poc.contract.ReceiveListener

/**
 * Radio that records enqueued bursts and lets tests inject receptions. Enqueued bursts count as
 * waiting until [startWaiting] is called; [cancel] removes waiting ones and answers at once.
 */
class FakeRadio : Radio {
    val sent = mutableListOf<Pair<ByteArray, BurstParams>>()
    val cancelled = mutableListOf<BurstTag>()
    private val waiting = mutableListOf<BurstTag>()
    private var listener: ReceiveListener? = null
    private var onBurstStarted: (BurstTag) -> Unit = {}

    override val capabilities = Capabilities(true, true, true, 1650)
    override var queueDepth: Int = 0
    override val activeBursts: Int get() = 0
    override val maxSets: Int get() = 4

    override fun start(
        listener: ReceiveListener,
        onBurstStarted: (BurstTag) -> Unit,
    ) {
        this.listener = listener
        this.onBurstStarted = onBurstStarted
    }

    override fun enqueue(
        bytes: ByteArray,
        params: BurstParams,
        tag: BurstTag,
    ) {
        sent += bytes to params
        waiting += tag
    }

    override fun cancel(
        tag: BurstTag,
        onResult: (removed: Boolean) -> Unit,
    ) {
        val removed = waiting.remove(tag)
        if (removed) cancelled += tag
        onResult(removed)
    }

    var dataClears = 0
        private set
    var runResets = 0
        private set

    override fun clearData() {
        dataClears++
    }

    override fun resetForRun() {
        runResets++
    }

    /** Marks every waiting burst as started, so it can no longer be cancelled. */
    fun startWaiting() {
        waiting.toList().also { waiting.clear() }.forEach(onBurstStarted)
    }

    override fun stop() {
        listener = null
    }

    fun receive(
        bytes: ByteArray,
        rssiDbm: Int,
        atMs: Long = 0,
    ) {
        listener?.onReceive(bytes, rssiDbm, atMs)
    }
}
