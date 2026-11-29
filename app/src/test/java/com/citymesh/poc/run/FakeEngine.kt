package com.citymesh.poc.run

import com.citymesh.poc.contract.ControlMessage
import com.citymesh.poc.contract.MeshEngineApi
import com.citymesh.poc.contract.ReceivedControl
import com.citymesh.poc.contract.RunConfig

/** Records every call the run controller makes. */
class FakeEngine : MeshEngineApi {
    val calls = mutableListOf<String>()
    val controls = mutableListOf<ControlMessage>()
    val dataSeqs = mutableListOf<Long>()

    override fun beginRun(
        runId: Int,
        config: RunConfig,
    ) {
        calls += "beginRun $runId"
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

    override fun sendHello(runId: Int) {
        calls += "hello $runId"
    }

    override fun sendControl(
        runId: Int,
        message: ControlMessage,
    ) {
        controls += message
    }

    override fun setControlListener(listener: (ReceivedControl) -> Unit) = Unit
}
