package com.citymesh.poc.radio

import android.bluetooth.BluetoothAdapter
import android.os.Handler
import android.os.HandlerThread
import com.citymesh.poc.contract.BurstParams
import com.citymesh.poc.contract.BurstTag
import com.citymesh.poc.contract.Capabilities
import com.citymesh.poc.contract.Clock
import com.citymesh.poc.contract.EventSink
import com.citymesh.poc.contract.EventType
import com.citymesh.poc.contract.MeshEvent
import com.citymesh.poc.contract.Radio
import com.citymesh.poc.contract.ReceiveListener

/**
 * [Radio] on the Android BLE API. All queue and advertiser work runs on one [HandlerThread];
 * public calls only post to it. Logs BURST_START, BURST_END, ADV_ERROR and SCAN_ERROR.
 * See SPEC §6.
 *
 * Requires Bluetooth to be on when constructed (the advertiser and scanner are null otherwise);
 * MeshService checks this before building the radio.
 */
class BleRadio(
    adapter: BluetoothAdapter,
    private val clock: Clock,
    private val eventSink: EventSink,
) : Radio {
    private val thread = HandlerThread("MeshCity-radio").apply { start() }
    private val handler = Handler(thread.looper)
    private val advertiser =
        BleAdvertiser(requireNotNull(adapter.bluetoothLeAdvertiser) { "Bluetooth is off" }, handler)
    private val scanner =
        BleScanner(requireNotNull(adapter.bluetoothLeScanner) { "Bluetooth is off" }, handler, clock) { detail ->
            log(EventType.SCAN_ERROR, detail = detail)
        }
    private val queue = BurstQueue(::startBurst)
    private var onBurstStarted: (BurstTag) -> Unit = {}

    override val capabilities: Capabilities = CapabilityProbe.probe(adapter)

    @Volatile
    override var queueDepth: Int = 0
        private set

    @Volatile
    override var activeBursts: Int = 0
        private set

    @Volatile
    override var maxSets: Int = queue.maxSets
        private set

    override fun start(
        listener: ReceiveListener,
        onBurstStarted: (BurstTag) -> Unit,
    ) {
        handler.post {
            this.onBurstStarted = onBurstStarted
            scanner.start(listener)
        }
    }

    override fun enqueue(
        bytes: ByteArray,
        params: BurstParams,
        tag: BurstTag,
    ) {
        val item = BurstItem(bytes.copyOf(), params, tag)
        handler.post {
            queue.enqueue(item)
            publish()
        }
    }

    override fun cancel(
        tag: BurstTag,
        onResult: (removed: Boolean) -> Unit,
    ) {
        handler.post {
            val removed = queue.remove(tag)
            publish()
            onResult(removed)
        }
    }

    override fun clearData() {
        handler.post {
            queue.clearData()
            publish()
        }
    }

    override fun resetForRun() {
        handler.post {
            queue.clearData()
            queue.resetMaxSets()
            publish()
        }
    }

    override fun stop() {
        handler.post {
            scanner.stop()
            advertiser.stopAll()
            queue.clear()
            publish()
            thread.quitSafely()
        }
    }

    private fun startBurst(item: BurstItem) {
        advertiser.start(
            item = item,
            onStart = { outcome -> onStarted(item, outcome) },
            onEnd = {
                log(EventType.BURST_END, item.tag)
                queue.onBurstEnded()
                publish()
            },
        )
    }

    private fun onStarted(
        item: BurstItem,
        outcome: StartOutcome,
    ) {
        queue.onStartResult(item, outcome)
        publish()
        when (outcome) {
            StartOutcome.Started -> {
                log(EventType.BURST_START, item.tag)
                onBurstStarted(item.tag)
            }
            StartOutcome.TooMany -> log(EventType.ADV_ERROR, detail = "too_many maxSets=${queue.maxSets}")
            is StartOutcome.Failed -> log(EventType.ADV_ERROR, item.tag, outcome.detail)
        }
    }

    private fun publish() {
        queueDepth = queue.queueDepth
        activeBursts = queue.active
        maxSets = queue.maxSets
    }

    private fun log(
        event: EventType,
        tag: BurstTag? = null,
        detail: String? = null,
    ) {
        eventSink.log(
            MeshEvent(
                localTsMs = clock.nowMs(),
                event = event,
                type = tag?.type,
                originId = tag?.originId,
                seq = tag?.seq,
                queueDepth = queue.queueDepth,
                detail = detail,
            ),
        )
    }
}
