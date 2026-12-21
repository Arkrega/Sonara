package com.sonara.music.ui.component.glass

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sonara.music.constants.VisualizerStyle
import com.sonara.music.playback.audio.AudioSpectrumBus
import com.sonara.music.ui.theme.LocalRegaColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun LiquidGlassVisualizer(
    isPlaying: Boolean,
    isVisible: Boolean,
    barColor: Color,
    modifier: Modifier = Modifier,
    style: VisualizerStyle = VisualizerStyle.BARS,
) {
    DisposableEffect(isPlaying, isVisible) {
        val active = isPlaying && isVisible
        AudioSpectrumBus.isActive = active
        if (!active) {
            AudioSpectrumBus.clear()
        }
        onDispose {
            AudioSpectrumBus.isActive = false
            AudioSpectrumBus.clear()
        }
    }

    val bars by AudioSpectrumBus.bars.collectAsStateWithLifecycle()
    val liquidGlassEnabled = LocalLiquidGlassEnabled.current
    val regaColors = LocalRegaColors.current
    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(38.dp)
                .clip(shape)
                .then(
                    if (liquidGlassEnabled) {
                        Modifier
                            .border(
                                width = 1.dp,
                                brush =
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.24f),
                                            barColor.copy(alpha = 0.14f),
                                        ),
                                    ),
                                shape = shape,
                            )
                    } else {
                        Modifier.border(
                            width = 0.75.dp,
                            color = regaColors.borderSubtle,
                            shape = shape,
                        )
                    },
                )
                .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Canvas(
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer(),
        ) {
            val count = bars.size
            if (count == 0) return@Canvas
            val widthPx = size.width
            val heightPx = size.height
            val gap = 3.dp.toPx()
            val totalGap = gap * (count - 1)
            val barWidth = ((widthPx - totalGap) / count).coerceAtLeast(2f)
            val corner = CornerRadius(barWidth * 0.5f, barWidth * 0.5f)
            val minBarHeight = 2.5.dp.toPx()
            val centerY = heightPx * 0.5f
            val brush =
                Brush.verticalGradient(
                    colors =
                        listOf(
                            barColor.copy(alpha = 0.92f),
                            barColor.copy(alpha = 0.42f),
                        ),
                )

            fun levelAt(index: Int): Float = bars[index.coerceIn(0, count - 1)].coerceIn(0f, 1f)

            fun drawCenteredBar(x: Float, w: Float, level: Float) {
                val h = minBarHeight + (heightPx - minBarHeight) * level.coerceIn(0f, 1f)
                drawRoundRect(
                    brush = brush,
                    topLeft = Offset(x, centerY - h * 0.5f),
                    size = Size(w, h),
                    cornerRadius = corner,
                )
            }

            when (style) {
                VisualizerStyle.BARS -> {
                    val halfCenter = (count - 1) * 0.5f
                    for (i in 0 until count) {
                        val mirrorIdx = abs(i - halfCenter).toInt().coerceIn(0, count - 1)
                        val level = maxOf(bars[i], bars[mirrorIdx] * 0.45f).coerceIn(0f, 1f)
                        drawCenteredBar(i * (barWidth + gap), barWidth, level)
                    }
                }

                VisualizerStyle.MIRROR -> {
                    // Low frequencies in the middle, high frequencies mirrored outwards.
                    val half = count / 2
                    for (i in 0 until count) {
                        val freqIdx =
                            if (i < half) (half - 1 - i) else (i - half).coerceAtMost(count - half - 1)
                        val level = levelAt(freqIdx)
                        drawCenteredBar(i * (barWidth + gap), barWidth, level)
                    }
                }

                VisualizerStyle.WAVE -> {
                    val segments = 64
                    val halfHeight = (heightPx * 0.5f - 1.dp.toPx()).coerceAtLeast(1f)
                    val points = ArrayList<Offset>(segments + 1)
                    for (i in 0..segments) {
                        val t = i.toFloat() / segments
                        val pos = t * (count - 1)
                        val lo = pos.toInt().coerceIn(0, count - 1)
                        val hi = (lo + 1).coerceAtMost(count - 1)
                        val frac = pos - lo
                        val envelope = (bars[lo] * (1f - frac) + bars[hi] * frac).coerceIn(0f, 1f)
                        val phase = t * (2f * PI.toFloat()) * 2.25f
                        val y = centerY + sin(phase) * envelope * halfHeight * 0.9f
                        points.add(Offset(t * widthPx, y.coerceIn(0f, heightPx)))
                    }

                    val path = Path()
                    val first = points.first()
                    val last = points.last()
                    path.moveTo(first.x, first.y)
                    for (i in 1 until points.size - 1) {
                        val current = points[i]
                        val next = points[i + 1]
                        path.quadraticTo(
                            current.x,
                            current.y,
                            (current.x + next.x) * 0.5f,
                            (current.y + next.y) * 0.5f,
                        )
                    }
                    path.lineTo(last.x, last.y)

                    drawPath(
                        path = path,
                        color = barColor.copy(alpha = 0.22f),
                        style = Stroke(
                            width = 6.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                    drawPath(
                        path = path,
                        color = barColor.copy(alpha = 0.94f),
                        style = Stroke(
                            width = 1.8.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }

                VisualizerStyle.PULSE -> {
                    val center = Offset(widthPx * 0.5f, centerY)
                    val maxRadius = (heightPx * 0.5f - 1.dp.toPx()).coerceAtLeast(2f)
                    val third = (count / 3).coerceAtLeast(1)

                    fun bandAverage(start: Int, endExclusive: Int): Float {
                        var sum = 0f
                        var n = 0
                        for (i in start until endExclusive.coerceAtMost(count)) {
                            sum += levelAt(i)
                            n++
                        }
                        return if (n == 0) 0f else (sum / n).coerceIn(0f, 1f)
                    }

                    val low = bandAverage(0, third)
                    val mid = bandAverage(third, third * 2)
                    val high = bandAverage(third * 2, count)

                    val rings =
                        listOf(
                            Triple(mid, 1f, 0.55f),
                            Triple(high, 0.74f, 0.35f),
                            Triple(low, 0.48f, 0.25f),
                        )
                    for ((level, scale, alpha) in rings) {
                        val radius = maxRadius * scale * (0.38f + 0.62f * level)
                        drawCircle(
                            color = barColor.copy(alpha = alpha * 0.9f),
                            radius = radius,
                            center = center,
                            style = Stroke(width = 1.4.dp.toPx()),
                        )
                    }
                    drawCircle(
                        color = barColor.copy(alpha = 0.35f + 0.55f * low),
                        radius = 2.2.dp.toPx() + maxRadius * 0.34f * low,
                        center = center,
                    )
                }
            }
        }
    }
}
