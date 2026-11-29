package com.citymesh.poc.metrics

import com.citymesh.poc.contract.EventSink
import com.citymesh.poc.contract.EventType
import com.citymesh.poc.contract.MeshEvent
import com.citymesh.poc.contract.RunHeader
import com.citymesh.poc.contract.RunLog
import java.io.BufferedWriter
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/**
 * Writes the per-run CSV file (SPEC §8) into [directory] (`getExternalFilesDir(null)/runs`).
 * [log] never blocks: rows go through a channel to one writer coroutine in [scope] (run it on an
 * IO dispatcher). Events while no run is open are not written. Flushes on every STATS event (once
 * a second) and on close. IO errors go to [onError] and never stop the logger.
 */
class EventLogger(
    private val directory: File,
    scope: CoroutineScope,
    private val onError: (IOException) -> Unit,
) : EventSink,
    RunLog {
    private sealed interface Command {
        class Open(
            val header: RunHeader,
        ) : Command

        class Row(
            val event: MeshEvent,
        ) : Command

        data object Close : Command
    }

    private val commands = Channel<Command>(Channel.UNLIMITED)
    private var writer: BufferedWriter? = null

    init {
        scope.launch {
            try {
                for (command in commands) handle(command)
            } finally {
                close()
            }
        }
    }

    override fun openRun(header: RunHeader) {
        commands.trySend(Command.Open(header))
    }

    override fun closeRun() {
        commands.trySend(Command.Close)
    }

    override fun log(event: MeshEvent) {
        commands.trySend(Command.Row(event))
    }

    private fun handle(command: Command) {
        try {
            when (command) {
                is Command.Open -> open(command.header)
                is Command.Row ->
                    writer?.let {
                        it.write(CsvFormat.row(command.event))
                        it.write("\n")
                        if (command.event.event == EventType.STATS) it.flush()
                    }
                Command.Close -> close()
            }
        } catch (e: IOException) {
            onError(e)
        }
    }

    private fun open(header: RunHeader) {
        close()
        directory.mkdirs()
        val file = File(directory, CsvFormat.fileName(header.runId, header.originId))
        val w = file.bufferedWriter(Charsets.UTF_8)
        writer = w
        CsvFormat.headerLines(header).forEach {
            w.write(it)
            w.write("\n")
        }
        w.flush()
    }

    private fun close() {
        val w = writer ?: return
        writer = null
        try {
            w.close()
        } catch (e: IOException) {
            onError(e)
        }
    }
}
