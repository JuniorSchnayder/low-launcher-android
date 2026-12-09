package com.lowlauncher.app.ui.usage

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lowlauncher.app.data.usage.DailyScreenTime
import com.lowlauncher.app.data.usage.DailyUsageInfo
import com.lowlauncher.app.data.usage.formatMinutes
import com.lowlauncher.app.ui.theme.BorderGray
import com.lowlauncher.app.ui.theme.DarkSurface
import com.lowlauncher.app.ui.theme.DarkSurfaceElevated
import com.lowlauncher.app.ui.theme.MutedGray
import com.lowlauncher.app.ui.theme.PureBlack
import com.lowlauncher.app.ui.theme.PureWhite
import com.lowlauncher.app.ui.theme.SoftWhite
import com.lowlauncher.app.ui.theme.SubtleGray
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun UsageHistorySheet(
    usageInfo: DailyUsageInfo,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val localePt = remember { Locale("pt", "BR") }
    val today = remember { LocalDate.now() }
    val todayIso = remember(today) { today.format(DateTimeFormatter.ISO_LOCAL_DATE) }
    val yesterdayIso = remember(today) { today.minusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE) }

    var selectedDateIso by remember(usageInfo.history) {
        mutableStateOf(usageInfo.history.firstOrNull()?.dateIso ?: todayIso)
    }

    val last7Days = remember(usageInfo.history, today) {
        (6 downTo 0).map { offset ->
            val date = today.minusDays(offset.toLong())
            val iso = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
            usageInfo.historyByDate[iso] ?: DailyScreenTime(dateIso = iso, totalMinutes = 0L)
        }
    }

    val avg7DaysMinutes = remember(last7Days) {
        val activeDays = last7Days.filter { it.totalMinutes > 0 }
        if (activeDays.isEmpty()) 0L else activeDays.sumOf { it.totalMinutes } / activeDays.size
    }

    val yesterdayMinutes = usageInfo.historyByDate[yesterdayIso]?.totalMinutes ?: 0L
    val diffVsYesterday = usageInfo.totalScreenTimeMinutes - yesterdayMinutes
    val selectedDay = usageInfo.historyByDate[selectedDateIso]
        ?: usageInfo.history.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(PureBlack.copy(alpha = 0.97f))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Voltar",
                    tint = PureWhite
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Tempo de Tela",
                style = MaterialTheme.typography.titleLarge,
                color = PureWhite
            )
        }

        if (!usageInfo.hasPermission) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(DarkSurface)
                    .clickable {
                        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        context.startActivity(intent)
                    }
                    .padding(18.dp)
            ) {
                Column {
                    Text(
                        text = "Permissão de Uso Necessária",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = PureWhite
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Toque aqui para liberar o acesso aos dados de uso no Android e acompanhar o histórico dos dias anteriores.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SubtleGray
                    )
                }
            }
            return
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Summary Cards: Today + 7-day Average
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SummaryMetricCard(
                        title = "HOJE",
                        value = formatMinutes(usageInfo.totalScreenTimeMinutes),
                        subtitle = when {
                            yesterdayMinutes == 0L -> "sem dado ontem"
                            diffVsYesterday < 0 -> "-${formatMinutes(-diffVsYesterday)} vs ontem"
                            diffVsYesterday > 0 -> "+${formatMinutes(diffVsYesterday)} vs ontem"
                            else -> "igual a ontem"
                        },
                        modifier = Modifier.weight(1f)
                    )
                    SummaryMetricCard(
                        title = "MÉDIA (7 DIAS)",
                        value = formatMinutes(avg7DaysMinutes),
                        subtitle = "${usageInfo.history.size} dias registrados",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 7-Day Minimalist Bar Chart
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(DarkSurface)
                        .padding(16.dp)
                ) {
                    Text(
                        text = "ÚLTIMOS 7 DIAS",
                        style = MaterialTheme.typography.labelSmall,
                        color = SubtleGray
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    val maxMinutes = (last7Days.maxOfOrNull { it.totalMinutes } ?: 1L).coerceAtLeast(1L)
                    val dayOfWeekFmt = remember(localePt) { DateTimeFormatter.ofPattern("EEE", localePt) }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        last7Days.forEach { day ->
                            val isSelected = day.dateIso == selectedDateIso
                            val fraction = (day.totalMinutes.toFloat() / maxMinutes.toFloat()).coerceIn(0.05f, 1f)
                            val dayLabel = day.localDate.format(dayOfWeekFmt)
                                .replace(".", "")
                                .take(3)
                                .replaceFirstChar { it.uppercase() }

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clickable { selectedDateIso = day.dateIso },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom
                            ) {
                                Text(
                                    text = if (day.totalMinutes > 0) formatMinutes(day.totalMinutes) else "-",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = if (isSelected) PureWhite else SubtleGray,
                                    maxLines = 1
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Box(
                                    modifier = Modifier
                                        .width(20.dp)
                                        .weight(1f),
                                    contentAlignment = Alignment.BottomCenter
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .fillMaxHeight(if (day.totalMinutes > 0) fraction else 0.04f)
                                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                            .background(
                                                when {
                                                    isSelected -> PureWhite
                                                    day.totalMinutes > 0 -> MutedGray
                                                    else -> DarkSurfaceElevated
                                                }
                                            )
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = dayLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) PureWhite else SubtleGray,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            // Selected Day Top Apps Breakdown
            if (selectedDay != null) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(DarkSurface)
                            .padding(16.dp)
                    ) {
                        val headerDate = formatFriendlyDate(selectedDay.localDate, today, localePt)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = headerDate.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = SubtleGray
                            )
                            Text(
                                text = selectedDay.formattedDuration,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = PureWhite
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        if (selectedDay.topApps.isEmpty()) {
                            Text(
                                text = "Sem detalhamento de apps registrado para este dia.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = SubtleGray
                            )
                        } else {
                            val topMax = selectedDay.topApps.first().minutes.coerceAtLeast(1L)
                            selectedDay.topApps.forEachIndexed { idx, app ->
                                if (idx > 0) Spacer(modifier = Modifier.height(10.dp))
                                val barFraction = (app.minutes.toFloat() / topMax.toFloat()).coerceIn(0.05f, 1f)
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = app.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = SoftWhite,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = app.formattedDuration,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SubtleGray
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(DarkSurfaceElevated)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(barFraction)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(SoftWhite)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Full History List Header
            item {
                Text(
                    text = "HISTÓRICO DIÁRIO",
                    style = MaterialTheme.typography.labelSmall,
                    color = SubtleGray,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            val overallMax = (usageInfo.history.maxOfOrNull { it.totalMinutes } ?: 1L).coerceAtLeast(1L)

            items(usageInfo.history, key = { it.dateIso }) { day ->
                val isSelected = day.dateIso == selectedDateIso
                val ratio = (day.totalMinutes.toFloat() / overallMax.toFloat()).coerceIn(0f, 1f)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) DarkSurfaceElevated else DarkSurface)
                        .then(
                            if (isSelected) Modifier.border(1.dp, BorderGray, RoundedCornerShape(12.dp))
                            else Modifier
                        )
                        .clickable { selectedDateIso = day.dateIso }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formatFriendlyDate(day.localDate, today, localePt),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (isSelected) PureWhite else SoftWhite
                        )
                        Text(
                            text = day.formattedDuration,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isSelected) PureWhite else SubtleGray
                        )
                    }
                    if (day.totalMinutes > 0) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(PureBlack)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(ratio.coerceAtLeast(0.03f))
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (isSelected) PureWhite else SubtleGray)
                            )
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = DarkSurfaceElevated)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Os dias anteriores são salvos localmente (até 30 dias) para manter seu histórico mesmo após o Android limpar eventos antigos.",
                    style = MaterialTheme.typography.labelSmall,
                    color = SubtleGray,
                    modifier = Modifier.padding(bottom = 24.dp)
                )
            }
        }
    }
}

@Composable
private fun SummaryMetricCard(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(DarkSurface)
            .padding(14.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = SubtleGray
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.SemiBold,
            color = PureWhite
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = SubtleGray,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatFriendlyDate(date: LocalDate, today: LocalDate, locale: Locale): String {
    return when (date) {
        today -> "Hoje"
        today.minusDays(1) -> "Ontem"
        else -> {
            val fmt = DateTimeFormatter.ofPattern("EEE, d 'de' MMM", locale)
            date.format(fmt).replace(".", "").replaceFirstChar { it.uppercase() }
        }
    }
}
