package com.citymesh.poc.run

import com.citymesh.poc.contract.ChatContent
import com.citymesh.poc.contract.ControlMessage
import com.citymesh.poc.contract.HelloStatus
import com.citymesh.poc.contract.MeshEngineApi
import com.citymesh.poc.contract.ReceivedChat
import com.citymesh.poc.contract.ReceivedControl
import com.citymesh.poc.contract.RunConfig

/** Records every call the run controller makes and passes HELLO and CONTROL on to a [FakeMesh]. */
class FakeEngine(
    private val onHello: (runId: Int, status: HelloStatus) -> Unit = { _, _ -> },
    private val onControl: (runId: Int, message: ControlMessage) -> Unit = { _, _ -> },
) : MeshEngineApi {
    val calls = mutableListOf<String>()
    val controls = mutableListOf<ControlMessage>()
    val dataSeqs = mutableListOf<Long>()
    val configs = mutableListOf<RunConfig>()

    override fun beginRun(
        runId: Int,
        config: RunConfig,
    ) {
        calls += "beginRun $runId"
        configs += config
    }

    override fun endRun() {
        calls += "endRun"
    }

    override fun sendData(
        runId: Int,
        seq: Long,
    ) {
        dataSeqs += seq
    }

    override fun sendHello(
        runId: Int,
        status: HelloStatus,
    ) {
        calls += "hello $runId"
        onHello(runId, status)
    }

    override fun sendControl(
        runId: Int,
        message: ControlMessage,
    ) {
        controls += message
        onControl(runId, message)
    }

    override fun sendChat(content: ChatContent) = Unit

    override fun setChatListener(listener: (ReceivedChat) -> Unit) = Unit

    override fun setControlListener(listener: (ReceivedControl) -> Unit) = Unit
}
