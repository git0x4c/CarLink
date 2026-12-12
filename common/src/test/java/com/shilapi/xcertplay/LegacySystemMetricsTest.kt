package com.shilapi.xcertplay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacySystemMetricsTest {
    @Test
    fun parsesProcStatEvenWhenProcessNameContainsSpacesAndParens() {
        val sample = "1234 (carplay (legacy) app) S 1 1234 1234 0 -1 4194304 100 0 0 0 250 150 0 0 20 0 12 0"
        assertEquals(400L, LegacySystemMetrics.parseProcStatTicks(sample))
    }

    @Test
    fun computesCpuPercentAndEmitsRedactionSafePerfSysLine() {
        var ticks = 100L
        var gc = 10
        var clockNs = 1_000_000_000L
        val metrics = LegacySystemMetrics(
            target = null,
            readProcStat = { "99 (app) S 1 1 1 0 0 0 0 0 0 0 $ticks 0 0 0 20 0 1 0" },
            readGcCount = { gc },
            readHeapMb = { 28L to 96L },
            coresProvider = { 4 },
            nanoTime = { clockNs },
        )
        // First sample establishes baseline
        val first = metrics.sampleLine()
        assertNotNull(first)
        assertTrue(first!!.contains("heapUsedMb=28 heapMaxMb=96"))

        // 10 seconds later, 100 ticks (1000ms CPU) across 4 cores = 2.5% total CPU, +3 GCs
        clockNs += 10_000_000_000L
        ticks = 200L
        gc = 13
        val second = metrics.sampleLine()!!
        assertTrue("expected gcDelta=3 in: $second", second.contains("gcDelta=3"))
        assertTrue("expected appCpuPct=2.5 in: $second", second.contains("appCpuPct=2.5"))
        assertEquals(second, DiagnosticRedactor.redact(second))
    }
}
