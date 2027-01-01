package com.citymesh.poc.metrics

import com.citymesh.poc.contract.ControlMessage
import com.citymesh.poc.contract.EventType
import com.citymesh.poc.contract.GeoPosition
import com.citymesh.poc.contract.MeshEvent
import com.citymesh.poc.contract.OriginResult
import com.citymesh.poc.contract.PacketType
import com.citymesh.poc.contract.RunConfig
import com.citymesh.poc.contract.RunResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResultTest {
    private fun data(
        event: EventType,
        deltaMs: Long = 0,
        hops: Int = 0,
    ) = MeshEvent(1_000 + deltaMs, event, PacketType.DATA, originId = 2, hops = hops, sentAt = 1_000, queueDepth = 4)

    private fun result(
        sent: Int,
        origins: Map<Int, OriginResult>,
    ) = RunResult(sent, sent, 0, 0, 0, 0, 0, (1..15).map { origins[it] ?: OriginResult() })

    @Test
    fun `collector counts data and starts over at armed`() =
        runTest {
            val collector = ResultCollector(backgroundScope)
            collector.log(data(EventType.SENT))
            collector.log(MeshEvent(1, EventType.PHASE, detail = "ARMED"))
            collector.log(data(EventType.SENT))
            collector.log(data(EventType.RELAYED))
            collector.log(data(EventType.RELAY_CANCELLED))
            (1L..20L).forEach { collector.log(data(EventType.RECEIVED, deltaMs = it, hops = if (it < 5) 1 else 0)) }
            collector.log(MeshEvent(1, EventType.RECEIVED, PacketType.CONTROL, originId = 2, sentAt = 0))
            val result = collector.snapshot()
            assertEquals(1, result.sent)
            assertEquals(0, result.relayed)
            assertEquals(1, result.suppressed)
            assertEquals(4, result.maxQueueDepth)
            assertEquals(OriginResult(20, 5, 10, 19), result.origins[1])
        }

    @Test
    fun `clock that is weeks off gives no latency but still counts`() =
        runTest {
            val collector = ResultCollector(backgroundScope)
            collector.log(data(EventType.RECEIVED, deltaMs = 1_700_000_000_000))
            assertEquals(OriginResult(received = 1), collector.snapshot().origins[1])
        }

    @Test
    fun `summary removes clock errors along the path between phones`() {
        // Phone 2 is 5000 ms ahead of phone 1, phone 3 is 7000 ms behind it. Direct delay is 50 ms.
        // Phones 1 and 3 only hear each other through phone 2, in 200 ms.
        val results =
            mapOf(
                1 to result(10, mapOf(2 to seen(10, -4_950, -4_950), 3 to seen(5, null, 7_200))),
                2 to result(10, mapOf(1 to seen(10, 5_050, 5_050), 3 to seen(10, 12_050, 12_050))),
                3 to result(10, mapOf(1 to seen(10, null, -6_800), 2 to seen(10, -11_950, -11_950))),
            )
        val start = ControlMessage.Start(0, RunConfig.DEFAULT, rosterMask = 0b111)
        val summary = ResultAnalyzer.summarize(7, start, results)
        val latencies = summary.pairs.associate { (it.originId to it.receiverId) to it.p95LatencyMs }
        assertEquals(50L, latencies[1 to 2])
        assertEquals(50L, latencies[2 to 1])
        assertEquals(200L, latencies[1 to 3])
        assertEquals(200L, latencies[3 to 1])
        assertEquals(200L, summary.worstP95Ms)
        assertEquals(100.0 * 55 / 60, summary.deliveryPct!!, 0.001)
        assertEquals(2.0, summary.txPerMessage!!, 0.0)
    }

    @Test
    fun `phone without a result counts as sender only and is named in the file`() {
        val results = mapOf(1 to result(100, mapOf(2 to seen(50, null, 10))))
        val summary = ResultAnalyzer.summarize(7, ControlMessage.Start(0, RunConfig.DEFAULT, 0b11), results)
        assertEquals(listOf(2), summary.missingResultIds)
        assertEquals(50.0, summary.deliveryPct!!, 0.0)
        assertNull(summary.worstP95Ms)
        val text = ResultFormat.text(summary)
        assertTrue("# missingResults=2\n" in text)
        assertTrue("# deliveryPct=50.00\n" in text)
        assertTrue(text.endsWith("2,1,100,50,,,\n"))
    }

    @Test
    fun `resends and the most accurate position are collected and start over at armed`() =
        runTest {
            fun location(detail: String) = MeshEvent(1, EventType.LOCATION, detail = detail)
            val collector = ResultCollector(backgroundScope)
            collector.log(data(EventType.SENT))
            collector.log(data(EventType.RESENT))
            collector.log(location("lat=32.0000000;lon=34.0000000;accM=20;ageMs=5"))
            collector.log(location("lat=32.0000100;lon=-34.0000000;accM=5;ageMs=5"))
            collector.log(location("lat=32.0000200;lon=34.0000000;accM=9;ageMs=5"))
            collector.log(location("unavailable=no_fix"))
            val result = collector.snapshot()
            assertEquals(1, result.sent)
            assertEquals(1, result.resent)
            assertEquals(GeoPosition(320_000_100, -340_000_000, 5), result.position)
            collector.log(MeshEvent(1, EventType.PHASE, detail = "ARMED"))
            assertEquals(0, collector.snapshot().resent)
            assertNull(collector.snapshot().position)
        }

    @Test
    fun `summary counts resends as transmissions and gives the distance`() {
        val phone1 = result(10, mapOf(2 to seen(10, null, 10))).copy(resent = 5, position = GeoPosition(0, 0, 4))
        val phone2 = result(10, mapOf(1 to seen(10, null, 10))).copy(position = GeoPosition(0, 10_000, 6))
        val results = mapOf(1 to phone1, 2 to phone2, 3 to result(10, emptyMap()))
        val summary = ResultAnalyzer.summarize(7, ControlMessage.Start(0, RunConfig.DEFAULT, 0b111), results)
        assertEquals(1 + 35.0 / 30, summary.txPerMessage!!, 0.001)
        val distances = summary.pairs.associate { (it.originId to it.receiverId) to it.distanceM }
        assertEquals(111, distances[1 to 2])
        assertEquals(111, distances[2 to 1])
        assertNull(distances[1 to 3])
        val text = ResultFormat.text(summary)
        assertTrue("# resent=5\n" in text)
        assertTrue(";resent=0;lat=0.0000000;lon=0.0010000;accM=6\n" in text)
        assertTrue(";resent=0;lat=;lon=;accM=\n" in text)
    }

    private fun seen(
        received: Int,
        minDirect: Int?,
        delta: Int,
    ) = OriginResult(received, minDirect, delta, delta)
}
