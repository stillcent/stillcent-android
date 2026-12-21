package com.stillcent.ui.smsprocessing

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stillcent.data.db.entity.SmsProcessingTraceEventEntity
import com.stillcent.ui.theme.AppTypography
import com.stillcent.ui.theme.DirectionBRadii
import com.stillcent.ui.theme.StillCentTheme
import java.util.Locale

@Composable
fun DecisionTraceTimeline(
    events: List<SmsProcessingTraceEventEntity>,
    modifier: Modifier = Modifier
) {
    val colors = StillCentTheme.colors
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "DECISION TRACE",
            color = colors.inkMuted,
            style = AppTypography.eyebrowBold,
            modifier = Modifier.semantics { heading() }
        )
        if (events.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = colors.surfaceRecessed,
                shape = RoundedCornerShape(DirectionBRadii.row),
                border = BorderStroke(DirectionBRadii.hairline, colors.rule),
                tonalElevation = 0.dp,
                shadowElevation = 0.dp
            ) {
                Text(
                    text = "No trace events recorded for this entry.",
                    color = colors.inkMuted,
                    style = AppTypography.monoBody.copy(fontSize = 11.sp),
                    modifier = Modifier.padding(12.dp)
                )
            }
            return@Column
        }
        events.sortedBy { it.sequence }.forEach { event ->
            val statusLower = event.status.lowercase(Locale.ROOT)
            val badgeFg = when {
                statusLower.contains("fail") || statusLower.contains("error") || statusLower.contains("reject") || statusLower.contains("block") -> colors.vermilion
                statusLower.contains("review") || statusLower.contains("warn") || statusLower.contains("ambig") || statusLower.contains("pend") -> colors.amber
                else -> colors.green
            }
            val badgeBg = when {
                statusLower.contains("fail") || statusLower.contains("error") || statusLower.contains("reject") || statusLower.contains("block") -> colors.vermilionSoft
                statusLower.contains("review") || statusLower.contains("warn") || statusLower.contains("ambig") || statusLower.contains("pend") -> colors.amberSoft
                else -> colors.greenSoft
            }.compositeOver(colors.surfaceRecessed)

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = colors.surfaceRecessed,
                shape = RoundedCornerShape(DirectionBRadii.row),
                border = BorderStroke(DirectionBRadii.hairline, colors.rule),
                tonalElevation = 0.dp,
                shadowElevation = 0.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .background(colors.surface, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${event.sequence + 1}",
                            color = colors.inkPrimary,
                            style = AppTypography.monoBody.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = event.stage.replace('_', ' ')
                                    .replaceFirstChar { it.uppercase() },
                                color = colors.inkPrimary,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .background(badgeBg, RoundedCornerShape(DirectionBRadii.chip))
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = event.status.replace('_', ' ').uppercase(Locale.ROOT),
                                    color = badgeFg,
                                    style = AppTypography.eyebrowBold.copy(fontSize = 9.sp)
                                )
                            }
                        }
                        if (event.reasonCodesJson.isNotBlank() && event.reasonCodesJson != "[]") {
                            Text(
                                text = event.reasonCodesJson,
                                color = colors.inkMuted,
                                style = AppTypography.monoBody.copy(fontSize = 11.sp, lineHeight = 15.sp)
                            )
                        }
                    }
                }
            }
        }
    }
}
