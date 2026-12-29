package com.citymesh.poc.service

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.citymesh.poc.MeshApp
import com.citymesh.poc.contract.RunControllerApi
import com.citymesh.poc.contract.RunState
import com.citymesh.poc.ui.RunPlan

/**
 * Lets a computer connected by USB control the coordinator (SPEC §7.6). The manifest requires the
 * DUMP permission from the sender: adb has it, other apps on the phone cannot get it. The answer
 * is the broadcast's result data, which `am broadcast` prints.
 */
class AdbReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val controller = (context.applicationContext as MeshApp).graph?.runController
        val answer = if (controller == null) null else handle(controller, intent)
        resultCode = if (answer == null) Activity.RESULT_CANCELED else Activity.RESULT_OK
        resultData = answer ?: if (controller == null) "error=mesh_not_running" else "error=bad_command"
    }

    private fun handle(
        controller: RunControllerApi,
        intent: Intent,
    ): String? {
        when (intent.getStringExtra("cmd")) {
            "status" -> return describe(controller.state.value)
            "start" ->
                controller.startRuns(
                    listOf(RunPlan.parse(intent.getStringExtra("run").orEmpty()) ?: return null),
                )
            "skip" -> controller.startWithoutMissing()
            "stop" -> controller.stopRuns()
            "include", "exclude" -> {
                val phone = intent.getStringExtra("phone")?.toIntOrNull() ?: return null
                controller.setExpected(phone, intent.getStringExtra("cmd") == "include")
            }
            else -> return null
        }
        return "ok"
    }

    private fun describe(state: RunState): String {
        fun ids(list: List<Int>) = list.joinToString(",")
        val expected = state.phones.filter { it.isExpected }
        return listOf(
            "coordinator" to state.isCoordinator,
            "active" to state.isSessionActive,
            "phase" to state.phase.name,
            "runId" to (state.runId ?: ""),
            "waiting" to ids(state.waitingForIds),
            "phones" to ids(state.phones.filter { !it.isMissing }.map { it.originId }),
            "expected" to ids(expected.map { it.originId }),
            "missing" to ids(expected.filter { it.isMissing }.map { it.originId }),
            "blocking" to ids(expected.filter { it.isBlocking }.map { it.originId }),
            "minBattery" to (expected.mapNotNull { it.batteryPct }.minOrNull() ?: ""),
            "lastResult" to (state.lastSummary?.runId ?: ""),
        ).joinToString(" ") { (key, value) -> "$key=$value" }
    }
}
