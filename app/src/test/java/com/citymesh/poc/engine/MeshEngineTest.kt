package com.citymesh.poc.engine

import com.citymesh.poc.contract.BurstTag
import com.citymesh.poc.contract.ChatContent
import com.citymesh.poc.contract.ControlMessage
import com.citymesh.poc.contract.EventType
import com.citymesh.poc.contract.HelloInfo
import com.citymesh.poc.contract.HelloStatus
import com.citymesh.poc.contract.Packet
import com.citymesh.poc.contract.PacketType
import com.citymesh.poc.contract.ReceivedChat
import com.citymesh.poc.contract.ReceivedControl
import com.citymesh.poc.contract.RunConfig
import com.citymesh.poc.contract.RunPhase
import com.citymesh.poc.packet.ChatPayload
import com.citymesh.poc.packet.ControlPayload
import com.citymesh.poc.packet.DecodeResult
import com.citymesh.poc.packet.HelloPayload
import com.citymesh.poc.packet.PacketCodec
import com.citymesh.poc.packet.PayloadPattern
import kotlin.random.Random
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MeshEngineTest {
    private val radio = FakeRadio()
    private val sink = RecordingSink()
    private val config = RunConfig(jitterMaxMs = 0, packetSize = 24)

    private fun TestScope.engine(): MeshEngine =
        MeshEngine(radio, FakeClock(), Random(1), sink, { MY_ID }, 1, backgroundScope).also {
            it.start()
            it.beginRun(RUN, config)
            runCurrent()
        }

    private fun data(
        originId: Int = 3,
        seq: Long = 42,
        lastHopId: Int = originId,
        ttl: Int = 7,
        runId: Int = RUN,
    ): ByteArray {
        val payload = PayloadPattern.fill(originId, seq, 24 - 19)
        return PacketCodec.encode(Packet(PacketType.DATA, runId, originId, seq, lastHopId, ttl, 0, 1, payload))
    }

    private fun chat(lastHopId: Int = 3): ByteArray {
        val payload = ChatPayload.encode(ChatContent("Dana", "hi"))
        return PacketCodec.encode(Packet(PacketType.CHAT, 0, 3, 9, lastHopId, 7, 0, 1, payload))
    }

    @Test
    fun `chat is delivered once and relayed`() =
        runTest {
            val received = mutableListOf<ReceivedChat>()
            engine().setChatListener { received += it }
            radio.receive(chat(), rssiDbm = -70)
            radio.receive(chat(lastHopId = 4), rssiDbm = -60)
            runCurrent()
            val message = received.single() as ReceivedChat.Message
            assertEquals(ChatContent("Dana", "hi"), message.content)
            assertEquals(-70, message.rssiDbm)
            advanceTimeBy(400)
            runCurrent()
            val relayed = (PacketCodec.decode(radio.sent.single().first, 24) as DecodeResult.Ok).packet
            assertEquals(PacketType.CHAT, relayed.type)
            assertEquals(1, relayed.hops)
        }

    @Test
    fun `own chat is shown at once and its relay is reported`() =
        runTest {
            val received = mutableListOf<ReceivedChat>()
            val engine = engine()
            engine.setChatListener { received += it }
            engine.sendChat(ChatContent("Me", "hello"))
            runCurrent()
            val mine = received.single() as ReceivedChat.Message
            assertTrue(mine.isMine)
            val sent = (PacketCodec.decode(radio.sent.single().first, 24) as DecodeResult.Ok).packet
            radio.receive(PacketCodec.encode(sent.copy(lastHopId = 5, ttl = 6, hops = 1)), rssiDbm = -70)
            runCurrent()
            assertEquals(ReceivedChat.Relayed(PacketType.CHAT, mine.seq, 5, 0), received.last())
            assertEquals(2, received.size)
        }

    @Test
    fun `new data is relayed after the weak signal delay`() =
        runTest {
            engine()
            radio.receive(data(), rssiDbm = -100)
            runCurrent()
            assertEquals(1, sink.ofType(EventType.RECEIVED).size)
            advanceTimeBy(19)
            runCurrent()
            assertTrue(radio.sent.isEmpty())
            advanceTimeBy(2)
            runCurrent()
            val relayed = (PacketCodec.decode(radio.sent.single().first, 24) as DecodeResult.Ok).packet
            assertEquals(6, relayed.ttl)
            assertEquals(1, relayed.hops)
            assertEquals(MY_ID, relayed.lastHopId)
            assertEquals(1, sink.ofType(EventType.RELAYED).size)
        }

    @Test
    fun `strong signal waits the max delay`() =
        runTest {
            engine()
            radio.receive(data(), rssiDbm = -40)
            runCurrent()
            advanceTimeBy(299)
            runCurrent()
            assertTrue(radio.sent.isEmpty())
            advanceTimeBy(2)
            runCurrent()
            assertEquals(1, radio.sent.size)
        }

    @Test
    fun `hearing k other relays suppresses`() =
        runTest {
            engine()
            radio.receive(data(lastHopId = 3), rssiDbm = -40)
            radio.receive(data(lastHopId = 4), rssiDbm = -40)
            radio.receive(data(lastHopId = 4), rssiDbm = -40)
            radio.receive(data(lastHopId = 6), rssiDbm = -40)
            runCurrent()
            advanceTimeBy(400)
            runCurrent()
            assertTrue(radio.sent.isEmpty())
            assertEquals("heard=3", sink.ofType(EventType.SUPPRESSED).single().detail)
            assertEquals(3, sink.ofType(EventType.DUPLICATE).size)
        }

    @Test
    fun `one other relay is not enough with k 2`() =
        runTest {
            engine()
            radio.receive(data(lastHopId = 3), rssiDbm = -40)
            radio.receive(data(lastHopId = 4), rssiDbm = -40)
            runCurrent()
            advanceTimeBy(400)
            runCurrent()
            assertEquals(1, radio.sent.size)
        }

    @Test
    fun `my own relay heard back does not count toward k`() =
        runTest {
            val e = engine()
            e.beginRun(RUN, config.copy(k = 1))
            runCurrent()
            radio.receive(data(lastHopId = 3), rssiDbm = -40)
            radio.receive(data(lastHopId = MY_ID), rssiDbm = -40)
            runCurrent()
            advanceTimeBy(400)
            runCurrent()
            assertEquals(1, radio.sent.size)
        }

    @Test
    fun `queued relay is cancelled once k others are heard`() =
        runTest {
            engine()
            radio.receive(data(lastHopId = 3), rssiDbm = -100)
            runCurrent()
            advanceTimeBy(21)
            runCurrent()
            assertEquals(1, sink.ofType(EventType.RELAYED).size)
            radio.receive(data(lastHopId = 4), rssiDbm = -40)
            runCurrent()
            assertTrue(radio.cancelled.isEmpty())
            radio.receive(data(lastHopId = 6), rssiDbm = -40)
            runCurrent()
            assertEquals(1, radio.cancelled.size)
            assertEquals("heard=3", sink.ofType(EventType.RELAY_CANCELLED).single().detail)
            assertEquals(MY_ID, sink.ofType(EventType.RELAY_CANCELLED).single().lastHopId)
        }

    @Test
    fun `relay already advertising is not reported as cancelled`() =
        runTest {
            engine()
            radio.receive(data(lastHopId = 3), rssiDbm = -100)
            runCurrent()
            advanceTimeBy(21)
            runCurrent()
            radio.startWaiting()
            radio.receive(data(lastHopId = 4), rssiDbm = -40)
            radio.receive(data(lastHopId = 6), rssiDbm = -40)
            radio.receive(data(lastHopId = 7), rssiDbm = -40)
            runCurrent()
            assertTrue(radio.cancelled.isEmpty())
            assertTrue(sink.ofType(EventType.RELAY_CANCELLED).isEmpty())
        }

    @Test
    fun `queued relay below k is not cancelled`() =
        runTest {
            engine()
            radio.receive(data(lastHopId = 3), rssiDbm = -100)
            runCurrent()
            advanceTimeBy(21)
            runCurrent()
            radio.receive(data(lastHopId = 4), rssiDbm = -40)
            runCurrent()
            assertEquals(1, radio.sent.size)
            assertTrue(radio.cancelled.isEmpty())
        }

    @Test
    fun `begin run stops tracking queued relays of the previous run`() =
        runTest {
            val e = engine()
            radio.receive(data(lastHopId = 3), rssiDbm = -100)
            runCurrent()
            advanceTimeBy(21)
            runCurrent()
            e.beginRun(RUN, config)
            runCurrent()
            radio.receive(data(lastHopId = 4), rssiDbm = -40)
            radio.receive(data(lastHopId = 6), rssiDbm = -40)
            runCurrent()
            assertTrue(radio.cancelled.isEmpty())
        }

    @Test
    fun `my own relay heard back does not cancel the queued copy`() =
        runTest {
            val e = engine()
            e.beginRun(RUN, config.copy(k = 1))
            runCurrent()
            radio.receive(data(lastHopId = 3), rssiDbm = -100)
            runCurrent()
            advanceTimeBy(21)
            runCurrent()
            radio.receive(data(lastHopId = MY_ID), rssiDbm = -40)
            runCurrent()
            assertTrue(radio.cancelled.isEmpty())
        }

    @Test
    fun `control relays use the default delay not the run config`() =
        runTest {
            val e = engine()
            e.beginRun(RUN, config.copy(backoffMinMs = 5_000, backoffMaxMs = 5_000))
            runCurrent()
            val join = Packet(PacketType.CONTROL, 5, 1, 1, 1, 7, 0, 1, ControlPayload.encode(JOIN))
            radio.receive(PacketCodec.encode(join), rssiDbm = -100)
            runCurrent()
            advanceTimeBy(100)
            runCurrent()
            assertEquals(1, radio.sent.size)
        }

    @Test
    fun `begin run clears the duplicate filter`() =
        runTest {
            val e = engine()
            radio.receive(data(), rssiDbm = -60)
            runCurrent()
            e.beginRun(RUN, config)
            runCurrent()
            radio.receive(data(), rssiDbm = -60)
            runCurrent()
            assertEquals(2, sink.ofType(EventType.RECEIVED).size)
        }

    @Test
    fun `own packets are ignored`() =
        runTest {
            engine()
            radio.receive(data(originId = MY_ID), rssiDbm = -60)
            runCurrent()
            assertTrue(sink.events.isEmpty())
        }

    /** A run with resending on; 100 ms bursts, so the first wait is 1200 ms. */
    private fun TestScope.resendEngine(
        resendMax: Int = 2,
        ttl: Int = 7,
        minRssi: Int = -127,
    ): MeshEngine =
        engine().also {
            it.beginRun(RUN, config.copy(burstMs = 100, resendMax = resendMax, ttl = ttl, minRssi = minRssi))
            it.sendData(RUN, 1)
            runCurrent()
        }

    private fun TestScope.pass(ms: Long) {
        advanceTimeBy(ms)
        runCurrent()
    }

    private fun repeatOfMine(runId: Int = RUN) = data(originId = MY_ID, seq = 1, lastHopId = 5, ttl = 6, runId = runId)

    @Test
    fun `message nobody repeats is sent again unchanged until resendMax`() =
        runTest {
            resendEngine()
            radio.startWaiting()
            pass(1_199)
            assertEquals(1, radio.sent.size)
            pass(1)
            assertEquals(2, radio.sent.size)
            assertArrayEquals(radio.sent[0].first, radio.sent[1].first)
            assertEquals("attempt=1;waitMs=1200", sink.ofType(EventType.RESENT).single().detail)
            radio.startWaiting()
            pass(2_400)
            radio.startWaiting()
            pass(60_000)
            assertEquals(listOf("attempt=1;waitMs=1200", "attempt=2;waitMs=2400"), resentDetails())
            assertEquals(3, radio.sent.size)
            assertEquals(1, sink.ofType(EventType.SENT).size)
        }

    @Test
    fun `repeat heard in time stops the resend and is logged once`() =
        runTest {
            resendEngine()
            radio.startWaiting()
            runCurrent()
            radio.receive(repeatOfMine(), rssiDbm = -60, atMs = FakeClock().nowMs + 400)
            radio.receive(repeatOfMine(), rssiDbm = -60, atMs = FakeClock().nowMs + 500)
            pass(60_000)
            assertEquals("delayMs=400", sink.ofType(EventType.REPEAT_HEARD).single().detail)
            assertEquals(1, radio.sent.size)
        }

    @Test
    fun `wait starts with the burst and not in the queue`() =
        runTest {
            resendEngine()
            pass(60_000)
            assertEquals(1, radio.sent.size)
            radio.startWaiting()
            pass(1_200)
            assertEquals(2, radio.sent.size)
        }

    @Test
    fun `long queue skips the resend but counts the attempt`() =
        runTest {
            resendEngine()
            radio.startWaiting()
            runCurrent()
            radio.queueDepth = 8
            pass(1_200)
            assertEquals("queue=8", sink.ofType(EventType.RESEND_SKIPPED).single().detail)
            radio.queueDepth = 7
            pass(1_200)
            assertEquals(listOf("attempt=2;waitMs=1200"), resentDetails())
        }

    @Test
    fun `end of the run drops the waits`() =
        runTest {
            val e = resendEngine()
            radio.startWaiting()
            runCurrent()
            e.endRun()
            pass(60_000)
            assertEquals(1, radio.sent.size)
        }

    @Test
    fun `no resend when it is off or nobody may repeat`() =
        runTest {
            resendEngine(resendMax = 0)
            radio.startWaiting()
            radio.receive(repeatOfMine(), rssiDbm = -60)
            pass(60_000)
            resendEngine(ttl = 0)
            radio.startWaiting()
            pass(60_000)
            assertEquals(2, radio.sent.size)
            assertTrue(sink.ofType(EventType.RESENT).isEmpty())
            assertTrue(sink.ofType(EventType.REPEAT_HEARD).isEmpty())
        }

    @Test
    fun `repeat of another run or below minRssi does not count`() =
        runTest {
            resendEngine(minRssi = -70)
            radio.startWaiting()
            runCurrent()
            radio.receive(repeatOfMine(runId = RUN + 1), rssiDbm = -60)
            radio.receive(repeatOfMine(), rssiDbm = -80)
            pass(1_200)
            assertEquals(1, sink.ofType(EventType.RESENT).size)
        }

    @Test
    fun `control chat and hello are never sent again`() =
        runTest {
            val e = resendEngine()
            e.sendControl(RUN, JOIN)
            e.sendHello(RUN, STATUS)
            e.sendChat(ChatContent("Me", "hello"))
            runCurrent()
            radio.startWaiting()
            pass(1_200)
            assertEquals(5, radio.sent.size)
            assertEquals(PacketType.DATA, sink.ofType(EventType.RESENT).single().type)
        }

    @Test
    fun `burst that never starts is not sent again`() =
        runTest {
            resendEngine()
            radio.cancel(BurstTag(PacketType.DATA, MY_ID, 1)) {}
            radio.startWaiting()
            pass(60_000)
            assertEquals(1, radio.sent.size)
        }

    private fun resentDetails() = sink.ofType(EventType.RESENT).map { it.detail }

    @Test
    fun `ttl zero is received but not relayed`() =
        runTest {
            engine()
            radio.receive(data(ttl = 0), rssiDbm = -60)
            runCurrent()
            advanceTimeBy(1_000)
            runCurrent()
            assertEquals(1, sink.ofType(EventType.RECEIVED).size)
            assertEquals(1, sink.ofType(EventType.DROPPED_TTL).size)
            assertTrue(radio.sent.isEmpty())
        }

    @Test
    fun `weak packets are dropped below minRssi`() =
        runTest {
            val e = engine()
            e.beginRun(RUN, config.copy(minRssi = -70))
            runCurrent()
            radio.receive(data(), rssiDbm = -80)
            runCurrent()
            assertEquals(1, sink.ofType(EventType.DROPPED_RSSI).size)
        }

    @Test
    fun `data of another run is dropped`() =
        runTest {
            engine()
            radio.receive(data(runId = RUN + 1), rssiDbm = -60)
            runCurrent()
            assertEquals(1, sink.ofType(EventType.DROPPED_RUN).size)
        }

    @Test
    fun `corrupt bytes are logged`() =
        runTest {
            engine()
            radio.receive(ByteArray(30), rssiDbm = -60)
            runCurrent()
            assertEquals("unknown_type=0", sink.ofType(EventType.CORRUPT).single().detail)
        }

    @Test
    fun `send data builds the pattern and logs SENT`() =
        runTest {
            val e = engine()
            e.sendData(RUN, 9)
            runCurrent()
            val packet = (PacketCodec.decode(radio.sent.single().first, 24) as DecodeResult.Ok).packet
            assertEquals(MY_ID, packet.originId)
            assertEquals(9L, packet.seq)
            assertEquals(7, packet.ttl)
            assertEquals(1, sink.ofType(EventType.SENT).size)
        }

    @Test
    fun `control from coordinator reaches the listener and seq counts across runs`() =
        runTest {
            val e = engine()
            val received = mutableListOf<ReceivedControl>()
            e.setControlListener { received += it }
            val join = Packet(PacketType.CONTROL, 5, 1, 1, 1, 7, 0, 1, ControlPayload.encode(JOIN))
            radio.receive(PacketCodec.encode(join), rssiDbm = -60)
            e.sendHello(5, STATUS)
            e.sendHello(5, STATUS)
            e.sendHello(6, STATUS)
            runCurrent()
            assertEquals(ReceivedControl.Control(5, 1, JOIN, sentAt = 1, receivedAtMs = 0), received.single())
            val seqs = radio.sent.map { (PacketCodec.decode(it.first, 220) as DecodeResult.Ok).packet.seq }
            assertEquals(listOf(1_764_441_600L, 1_764_441_601L, 1_764_441_602L), seqs)
        }

    @Test
    fun `minRssi does not drop control`() =
        runTest {
            val e = engine()
            e.beginRun(RUN, config.copy(minRssi = -70))
            val received = mutableListOf<ReceivedControl>()
            e.setControlListener { received += it }
            val stop = Packet(PacketType.CONTROL, RUN, 1, 1, 1, 7, 0, 1, ControlPayload.encode(ControlMessage.Stop))
            radio.receive(PacketCodec.encode(stop), rssiDbm = -90)
            runCurrent()
            assertEquals(ControlMessage.Stop, (received.single() as ReceivedControl.Control).message)
        }

    @Test
    fun `end of run drops pending data relays but keeps control relays`() =
        runTest {
            val e = engine()
            val stop = Packet(PacketType.CONTROL, RUN, 1, 1, 1, 7, 0, 1, ControlPayload.encode(ControlMessage.Stop))
            radio.receive(data(), rssiDbm = -40)
            radio.receive(PacketCodec.encode(stop), rssiDbm = -40)
            runCurrent()
            e.endRun()
            advanceTimeBy(500)
            runCurrent()
            assertEquals(1, radio.runResets)
            assertEquals(1, radio.dataClears)
            assertEquals(
                PacketType.CONTROL.code,
                radio.sent
                    .single()
                    .first[0]
                    .toInt(),
            )
        }

    @Test
    fun `hello of another phone with my number reaches the listener`() =
        runTest {
            val e = engine()
            val received = mutableListOf<ReceivedControl>()
            e.setControlListener { received += it }
            val payload = HelloPayload.encode(HelloInfo(radio.capabilities, 4, 1, STATUS))
            val hello = Packet(PacketType.HELLO, 0, MY_ID, 1, MY_ID, 7, 0, 1, payload)
            radio.receive(PacketCodec.encode(hello), rssiDbm = -60)
            advanceTimeBy(500)
            runCurrent()
            assertEquals(MY_ID, received.single().originId)
            assertTrue(radio.sent.isEmpty())
        }

    @Test
    fun `stats are logged every second`() =
        runTest {
            engine()
            advanceTimeBy(3_001)
            runCurrent()
            assertEquals(3, sink.ofType(EventType.STATS).size)
        }

    private companion object {
        const val MY_ID = 2
        const val RUN = 1
        val JOIN = ControlMessage.Join(heardMask = 0, stoppedRunId = 0)
        val STATUS = HelloStatus(RunPhase.IDLE, 50, 0, 9, "x")
    }
}
