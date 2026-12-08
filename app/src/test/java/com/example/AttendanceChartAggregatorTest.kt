package com.example

import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.ui.components.AttendanceChartAggregator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AttendanceChartAggregatorTest {

    @Test
    fun `empty records return empty daily and monthly buckets`() {
        assertTrue(AttendanceChartAggregator.buildDailyBuckets(emptyList()).isEmpty())
        assertTrue(AttendanceChartAggregator.buildMonthlyBuckets(emptyList()).isEmpty())
    }

    @Test
    fun `buildDailyBuckets groups chronologically and counts all statuses`() {
        val records = listOf(
            AttendanceRecord(id = "1", dateKey = "2026-11-29", monthKey = "2026-11", status = AttendanceStatus.HADIR.name),
            AttendanceRecord(id = "2", dateKey = "2026-11-29", monthKey = "2026-11", status = AttendanceStatus.IZIN.name),
            AttendanceRecord(id = "3", dateKey = "2026-11-28", monthKey = "2026-11", status = AttendanceStatus.SAKIT.name),
            AttendanceRecord(id = "4", dateKey = "2026-11-28", monthKey = "2026-11", status = AttendanceStatus.HADIR.name),
            AttendanceRecord(id = "5", dateKey = "2026-11-28", monthKey = "2026-11", status = AttendanceStatus.ALPHA.name)
        )

        val buckets = AttendanceChartAggregator.buildDailyBuckets(records, maxDays = 7)
        assertEquals(2, buckets.size)

        assertEquals("2026-11-28", buckets[0].key)
        assertEquals("28/11", buckets[0].shortLabel)
        assertEquals(1, buckets[0].hadir)
        assertEquals(0, buckets[0].izin)
        assertEquals(1, buckets[0].sakit)
        assertEquals(1, buckets[0].alpha)
        assertEquals(3, buckets[0].total)
        assertEquals(33, buckets[0].attendanceRatePercent)

        assertEquals("2026-11-29", buckets[1].key)
        assertEquals("29/11", buckets[1].shortLabel)
        assertEquals(1, buckets[1].hadir)
        assertEquals(1, buckets[1].izin)
        assertEquals(2, buckets[1].total)
        assertEquals(50, buckets[1].attendanceRatePercent)
    }

    @Test
    fun `buildMonthlyBuckets aggregates across months and limits to maxMonths`() {
        val records = listOf(
            AttendanceRecord(id = "1", dateKey = "2026-09-10", monthKey = "2026-09", status = AttendanceStatus.HADIR.name),
            AttendanceRecord(id = "2", dateKey = "2026-10-12", monthKey = "2026-10", status = AttendanceStatus.IZIN.name),
            AttendanceRecord(id = "3", dateKey = "2026-11-15", monthKey = "2026-11", status = AttendanceStatus.HADIR.name),
            AttendanceRecord(id = "4", dateKey = "2026-11-16", monthKey = "2026-11", status = AttendanceStatus.HADIR.name)
        )

        val buckets = AttendanceChartAggregator.buildMonthlyBuckets(records, maxMonths = 2)
        assertEquals(2, buckets.size)
        assertEquals("2026-10", buckets[0].key)
        assertEquals("Okt '26", buckets[0].shortLabel)
        assertEquals(1, buckets[0].izin)

        assertEquals("2026-11", buckets[1].key)
        assertEquals("Nov '26", buckets[1].shortLabel)
        assertEquals(2, buckets[1].hadir)
        assertEquals(100, buckets[1].attendanceRatePercent)
    }
}
