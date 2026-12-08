package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.UserRole
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.util.TimeAndPrayerUtils

enum class AttendanceChartPeriod {
    DAILY,
    MONTHLY
}

data class AttendanceBarBucket(
    val key: String,
    val shortLabel: String,
    val fullLabel: String,
    val hadir: Int,
    val izin: Int,
    val sakit: Int,
    val alpha: Int
) {
    val total: Int get() = hadir + izin + sakit + alpha
    val attendanceRatePercent: Int
        get() = if (total <= 0) 0 else ((hadir * 100.0) / total).toInt()
}

object AttendanceChartAggregator {
    private val shortMonths = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
        "Jul", "Agt", "Sep", "Okt", "Nov", "Des"
    )

    fun buildDailyBuckets(records: List<AttendanceRecord>, maxDays: Int = 7): List<AttendanceBarBucket> {
        if (records.isEmpty()) return emptyList()
        val grouped = records
            .filter { it.dateKey.isNotBlank() }
            .groupBy { it.dateKey }
            .toSortedMap()

        val recentKeys = grouped.keys.toList().takeLast(maxDays)
        return recentKeys.map { dateKey ->
            val dayRecords = grouped[dateKey].orEmpty()
            AttendanceBarBucket(
                key = dateKey,
                shortLabel = formatShortDay(dateKey),
                fullLabel = TimeAndPrayerUtils.formatReadableDate(dateKey),
                hadir = dayRecords.count { it.status == AttendanceStatus.HADIR.name },
                izin = dayRecords.count { it.status == AttendanceStatus.IZIN.name },
                sakit = dayRecords.count { it.status == AttendanceStatus.SAKIT.name },
                alpha = dayRecords.count { it.status == AttendanceStatus.ALPHA.name }
            )
        }
    }

    fun buildMonthlyBuckets(records: List<AttendanceRecord>, maxMonths: Int = 6): List<AttendanceBarBucket> {
        if (records.isEmpty()) return emptyList()
        val grouped = records
            .mapNotNull { rec ->
                val mk = rec.monthKey.ifBlank { rec.dateKey.take(7) }
                if (mk.isBlank()) null else mk to rec
            }
            .groupBy({ it.first }, { it.second })
            .toSortedMap()

        val recentMonths = grouped.keys.toList().takeLast(maxMonths)
        return recentMonths.map { monthKey ->
            val monthRecords = grouped[monthKey].orEmpty()
            AttendanceBarBucket(
                key = monthKey,
                shortLabel = formatShortMonth(monthKey),
                fullLabel = TimeAndPrayerUtils.formatReadableMonth(monthKey),
                hadir = monthRecords.count { it.status == AttendanceStatus.HADIR.name },
                izin = monthRecords.count { it.status == AttendanceStatus.IZIN.name },
                sakit = monthRecords.count { it.status == AttendanceStatus.SAKIT.name },
                alpha = monthRecords.count { it.status == AttendanceStatus.ALPHA.name }
            )
        }
    }

    private fun formatShortDay(dateKey: String): String {
        val parts = dateKey.split("-")
        return if (parts.size == 3) "${parts[2]}/${parts[1]}" else dateKey.takeLast(5)
    }

    private fun formatShortMonth(monthKey: String): String {
        val parts = monthKey.split("-")
        if (parts.size == 2) {
            val yearShort = parts[0].takeLast(2)
            val monthIdx = (parts[1].toIntOrNull() ?: 1) - 1
            val name = shortMonths.getOrElse(monthIdx) { parts[1] }
            return "$name '$yearShort"
        }
        return monthKey
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AttendanceBarChartCard(
    records: List<AttendanceRecord>,
    role: UserRole,
    classLabel: String,
    modifier: Modifier = Modifier
) {
    var period by remember { mutableStateOf(AttendanceChartPeriod.DAILY) }
    val buckets = remember(records, period) {
        when (period) {
            AttendanceChartPeriod.DAILY -> AttendanceChartAggregator.buildDailyBuckets(records, maxDays = 7)
            AttendanceChartPeriod.MONTHLY -> AttendanceChartAggregator.buildMonthlyBuckets(records, maxMonths = 6)
        }
    }

    var selectedKey by remember(period, buckets) {
        mutableStateOf(buckets.lastOrNull()?.key)
    }
    val selectedBucket = remember(buckets, selectedKey) {
        buckets.firstOrNull { it.key == selectedKey } ?: buckets.lastOrNull()
    }

    val totalHadir = remember(buckets) { buckets.sumOf { it.hadir } }
    val totalIzin = remember(buckets) { buckets.sumOf { it.izin } }
    val totalSakit = remember(buckets) { buckets.sumOf { it.sakit } }
    val totalAlpha = remember(buckets) { buckets.sumOf { it.alpha } }
    val totalAll = totalHadir + totalIzin + totalSakit + totalAlpha
    val overallRate = if (totalAll == 0) 0 else ((totalHadir * 100.0) / totalAll).toInt()

    val hadirColor = StatusSuccess
    val izinColor = MaterialTheme.colorScheme.primary
    val sakitColor = StatusWarning
    val alphaColor = StatusDanger
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("attendance_bar_chart_card"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Daily/Monthly Mode Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.BarChart,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Statistik Kehadiran",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "$classLabel • Panel ${role.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                val chartPeriodOptions = remember {
                    listOf(
                        DropdownOption(AttendanceChartPeriod.DAILY, "Harian"),
                        DropdownOption(AttendanceChartPeriod.MONTHLY, "Bulanan")
                    )
                }
                FilterDropdownField(
                    label = "Periode",
                    selectedLabel = if (period == AttendanceChartPeriod.DAILY) "Harian" else "Bulanan",
                    options = chartPeriodOptions,
                    selectedValue = period,
                    onOptionSelected = { period = it },
                    leadingIcon = null,
                    fieldTestTag = "chart_mode_dropdown",
                    modifier = Modifier.width(138.dp)
                )
            }

            if (buckets.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BarChart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = "Belum Ada Data Grafik Kehadiran",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Grafik batang harian dan bulanan akan tampil otomatis setelah data presensi atau izin tercatat.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                // Aggregate Summary Strip
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ChartSummaryPill("Hadir $totalHadir", hadirColor)
                    ChartSummaryPill("Izin $totalIzin", izinColor)
                    ChartSummaryPill("Sakit $totalSakit", sakitColor)
                    ChartSummaryPill("Alpha $totalAlpha", alphaColor)
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = "$overallRate% Hadir",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                // Stacked Bar Chart with Y-axis + Dashed Gridlines
                val maxBucketTotal = remember(buckets) {
                    (buckets.maxOfOrNull { it.total } ?: 1).coerceAtLeast(1)
                }
                val yTicks = remember(maxBucketTotal) {
                    val mid = (maxBucketTotal + 1) / 2
                    listOf(maxBucketTotal, mid, 0)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    // Y-Axis Labels
                    Column(
                        modifier = Modifier
                            .width(28.dp)
                            .fillMaxHeight()
                            .padding(top = 18.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                        horizontalAlignment = Alignment.End
                    ) {
                        yTicks.forEach { tick ->
                            Text(
                                text = "$tick",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.width(6.dp))

                    // Chart Plot Area
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        // Dashed horizontal gridlines
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(top = 22.dp, bottom = 24.dp)
                        ) {
                            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                            val strokeW = 1.dp.toPx()
                            listOf(0f, 0.5f, 1f).forEach { frac ->
                                val y = size.height * frac
                                drawLine(
                                    color = gridColor,
                                    start = Offset(0f, y),
                                    end = Offset(size.width, y),
                                    strokeWidth = strokeW,
                                    pathEffect = if (frac < 1f) dash else null
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            buckets.forEach { bucket ->
                                val isSelected = selectedBucket?.key == bucket.key
                                val totalRatio by animateFloatAsState(
                                    targetValue = bucket.total.toFloat() / maxBucketTotal.toFloat(),
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    label = "bar_height_${bucket.key}"
                                )

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isSelected) {
                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                            } else {
                                                Color.Transparent
                                            }
                                        )
                                        .clickable { selectedKey = bucket.key }
                                        .semantics {
                                            contentDescription =
                                                "${bucket.fullLabel}: Hadir ${bucket.hadir}, Izin ${bucket.izin}, Sakit ${bucket.sakit}, Alpha ${bucket.alpha}"
                                        }
                                        .testTag("chart_bar_${bucket.key}"),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Bottom
                                ) {
                                    Text(
                                        text = "${bucket.total}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Canvas(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                            .padding(horizontal = 6.dp)
                                    ) {
                                        val barWidth = size.width.coerceIn(10.dp.toPx(), 32.dp.toPx())
                                        val left = (size.width - barWidth) / 2f
                                        val maxBarH = size.height
                                        val totalBarH = (maxBarH * totalRatio).coerceAtLeast(
                                            if (bucket.total > 0) 6.dp.toPx() else 0f
                                        )
                                        if (bucket.total > 0) {
                                            val gap = 1.5.dp.toPx()
                                            val segments = listOf(
                                                bucket.alpha to alphaColor,
                                                bucket.sakit to sakitColor,
                                                bucket.izin to izinColor,
                                                bucket.hadir to hadirColor
                                            ).filter { it.first > 0 }

                                            val totalGaps = gap * (segments.size - 1).coerceAtLeast(0)
                                            val usableH = (totalBarH - totalGaps).coerceAtLeast(4.dp.toPx())
                                            var currentBottom = size.height

                                            segments.forEachIndexed { idx, (count, color) ->
                                                val segH = (usableH * (count.toFloat() / bucket.total.toFloat()))
                                                    .coerceAtLeast(2.dp.toPx())
                                                val top = (currentBottom - segH).coerceAtLeast(0f)
                                                val isTop = idx == segments.lastIndex
                                                drawRoundRect(
                                                    color = color,
                                                    topLeft = Offset(left, top),
                                                    size = Size(barWidth, currentBottom - top),
                                                    cornerRadius = if (isTop) CornerRadius(5.dp.toPx(), 5.dp.toPx()) else CornerRadius.Zero
                                                )
                                                currentBottom = top - gap
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = bucket.shortLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Clip
                                    )
                                    Spacer(Modifier.height(4.dp))
                                }
                            }
                        }
                    }
                }

                // Interactive Tooltip Detail for Selected Bar
                if (selectedBucket != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chart_selected_tooltip")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = selectedBucket.fullLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Hadir ${selectedBucket.attendanceRatePercent}% (${selectedBucket.total} siswa)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "Hadir: ${selectedBucket.hadir} • Izin: ${selectedBucket.izin} • Sakit: ${selectedBucket.sakit} • Alpha: ${selectedBucket.alpha}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Legend Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ChartLegendDot("Hadir", hadirColor)
                    ChartLegendDot("Izin", izinColor)
                    ChartLegendDot("Sakit", sakitColor)
                    ChartLegendDot("Alpha", alphaColor)
                }
            }
        }
    }
}

@Composable
private fun ChartSummaryPill(label: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.13f),
        shape = RoundedCornerShape(50)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = color,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ChartLegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
