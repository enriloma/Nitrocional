package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DaySummary
import com.example.data.model.formatDisplayDateEs
import com.example.ui.theme.FreshLimeAccent
import com.example.ui.theme.Terracotta
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun HistoryScreen(
    weeklySummaries: List<DaySummary>,
    dailyGoalKcal: Int,
    streakDays: Int,
    onSelectDate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeDays = weeklySummaries.filter { it.mealsCount > 0 }
    val weeklyAverage = if (activeDays.isNotEmpty()) {
        (activeDays.sumOf { it.calories } / activeDays.size).roundToInt()
    } else {
        0
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "history_header") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.history_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Comparativa de los últimos 7 días frente a tu objetivo",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item(key = "kpi_row") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HistoryStatCard(
                        label = stringResource(R.string.history_weekly_avg),
                        value = if (weeklyAverage > 0) "$weeklyAverage kcal" else "—",
                        modifier = Modifier.weight(1f)
                    )
                    HistoryStatCard(
                        label = stringResource(R.string.history_streak),
                        value = if (streakDays == 1) "1 día" else "$streakDays días",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item(key = "weekly_chart") {
                WeeklyCaloriesChart(
                    summaries = weeklySummaries,
                    goalKcal = dailyGoalKcal
                )
            }

            item(key = "list_title") {
                Text(
                    text = stringResource(R.string.history_last_7_days),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            items(
                items = weeklySummaries.reversed(),
                key = { it.dateKey }
            ) { day ->
                val isOver = day.calories > dailyGoalKcal
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onSelectDate(day.dateKey) },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = formatDisplayDateEs(day.dateKey),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = when (day.mealsCount) {
                                    0 -> "Sin registros"
                                    1 -> "1 comida · P ${day.proteinG.roundToInt()}g · C ${day.carbsG.roundToInt()}g · G ${day.fatG.roundToInt()}g"
                                    else -> "${day.mealsCount} comidas · P ${day.proteinG.roundToInt()}g · C ${day.carbsG.roundToInt()}g · G ${day.fatG.roundToInt()}g"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "${day.calories.roundToInt()} kcal",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = when {
                                day.mealsCount == 0 -> MaterialTheme.colorScheme.onSurfaceVariant
                                isOver -> Terracotta
                                else -> MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryStatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun WeeklyCaloriesChart(
    summaries: List<DaySummary>,
    goalKcal: Int
) {
    val maxCal = max(
        goalKcal.toDouble() * 1.15,
        (summaries.maxOfOrNull { it.calories } ?: 0.0) * 1.12
    ).coerceAtLeast(1000.0)

    val primaryColor = MaterialTheme.colorScheme.primary
    val overColor = Terracotta
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val goalLineColor = MaterialTheme.colorScheme.outline

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Calorías semanales",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${stringResource(R.string.history_goal_line)}: $goalKcal kcal",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(16.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(168.dp)
            ) {
                val count = summaries.size.coerceAtLeast(1)
                val slotWidth = size.width / count
                val barWidth = (slotWidth * 0.48f).coerceAtLeast(16f)
                val chartHeight = size.height - 8f

                // Línea punteada del objetivo
                val goalY = chartHeight * (1f - (goalKcal.toDouble() / maxCal).toFloat().coerceIn(0f, 1f))
                drawLine(
                    color = goalLineColor,
                    start = Offset(0f, goalY),
                    end = Offset(size.width, goalY),
                    strokeWidth = 3f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
                )

                summaries.forEachIndexed { index, summary ->
                    val centerX = slotWidth * index + slotWidth / 2f
                    val left = centerX - barWidth / 2f

                    // Fondo de barra
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(left, 0f),
                        size = Size(barWidth, chartHeight),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )

                    if (summary.calories > 0.0) {
                        val ratio = (summary.calories / maxCal).toFloat().coerceIn(0.04f, 1f)
                        val barHeight = chartHeight * ratio
                        val color = if (summary.calories > goalKcal) overColor else if (summary.calories >= goalKcal * 0.85) FreshLimeAccent else primaryColor
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(left, chartHeight - barHeight),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                summaries.forEach { day ->
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = day.shortDayLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
