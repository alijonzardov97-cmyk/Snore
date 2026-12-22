package app.snore

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// Всё рисуется в условных единицах: ширина сцены = 390, как в макете. Картинка статичная, батарею не тратит.
private const val W = 390f

private val mint = Color(0xFF27E3B0)
private val violet = Color(0xFF8A5CFF)
private val blue = Color(0xFF1E6C90)

private fun DrawScope.stars(height: Float, count: Int, seed: Int) {
    val r = Random(seed)
    repeat(count) {
        val x = r.nextFloat() * W
        val y = r.nextFloat() * height
        val radius = 0.4f + r.nextFloat() * 0.8f
        drawCircle(Color.White.copy(alpha = 0.3f + r.nextFloat() * 0.6f), radius, Offset(x, y))
    }
}

private fun DrawScope.glow(color: Color, alpha: Float, center: Offset, radius: Float) {
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent), center, radius), radius, center)
}

/** Фон на весь экран. Сцена с горами - только «Сияние» на экране «Сон», остальное - мягкое свечение. */
@Composable
fun SceneBackground(theme: ThemeId, sleep: Boolean) {
    Canvas(Modifier.fillMaxSize()) {
        val k = size.width / W
        val h = size.height / k
        scale(k, k, Offset.Zero) {
            if (theme == ThemeId.SIYANIE && sleep) {
                landscape(h * 0.76f, floatArrayOf(150f, 260f, 190f, 330f, 220f, 280f, 160f), h * 0.50f, moon = true)
            } else {
                drawRect(
                    Brush.verticalGradient(
                        0f to Color(0xFF02040E), 0.58f to Color(0xFF0B1B3E), 0.76f to Color(0xFF123456), 1f to Color(0xFF040A16),
                        startY = 0f, endY = h,
                    ),
                    size = Size(W, h),
                )
                // на экранах с настройками свечение слабее, чтобы читался текст
                val a = if (theme == ThemeId.AURORA) 1f else 0.6f
                glow(mint, 0.45f * a, Offset(60f, 170f), 260f)
                glow(violet, 0.55f * a, Offset(350f, 290f), 270f)
                glow(blue, 0.45f * a, Offset(140f, 640f), 300f)
                stars(h * 0.62f, 60, 7)
            }
        }
    }
}

private fun ridge(y0: Float, y1: Float, rough: Float, r: Random): List<Offset> {
    var points = listOf(Offset(0f, y0), Offset(W, y1))
    var spread = rough
    repeat(6) {
        val next = ArrayList<Offset>()
        next.add(points.first())
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            next.add(Offset((a.x + b.x) / 2, (a.y + b.y) / 2 + (r.nextFloat() * 2 - 1) * spread))
            next.add(b)
        }
        points = next
        spread *= 0.55f
    }
    return points
}

private fun area(points: List<Offset>, base: Float) = Path().apply {
    moveTo(0f, base)
    points.forEach { lineTo(it.x, it.y) }
    lineTo(W, base)
    close()
}

private fun DrawScope.pine(x: Float, y: Float, h: Float) {
    val p = Path()
    p.moveTo(x, y - h)
    for (i in 1..5) {
        val w = h * 0.07f * i + 2
        val yy = y - h + h * i / 6
        p.lineTo(x + w, yy)
        p.lineTo(x + w * 0.45f, yy - 3)
    }
    p.lineTo(x + 2, y)
    p.lineTo(x - 2, y)
    for (i in 5 downTo 1) {
        val w = h * 0.07f * i + 2
        val yy = y - h + h * i / 6
        p.lineTo(x - w * 0.45f, yy - 3)
        p.lineTo(x - w, yy)
    }
    p.close()
    drawPath(p, Color(0xFF02060E))
}

/** Высота сияния в точке x: плавный переход между соседними значениями [amps]. */
private fun ampAt(amps: FloatArray, x: Float): Float {
    val t = x.coerceIn(0f, W) / W * (amps.size - 1)
    val i = t.toInt().coerceAtMost(amps.size - 2)
    val f = (1 - cos((t - i) * PI.toFloat())) / 2
    return amps[i] * (1 - f) + amps[i + 1] * f
}

private fun DrawScope.curtain(amps: FloatArray, horizon: Float) {
    fun bottom(x: Float) = horizon + 26 * sin(x / 61 + 1) + 12 * sin(x / 23)
    var x = -6f
    while (x < W + 6) {
        val h = ampAt(amps, x) * (0.95f + 0.09f * sin(x / 7.3f) + 0.06f * sin(x / 3.1f))
        val y = bottom(x)
        val alpha = 0.27f + 0.09f * sin(x / 5.7f)
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent, 0.35f to Color(0xFF6C6CFF).copy(alpha = alpha),
                0.75f to mint.copy(alpha = alpha * 1.4f), 1f to Color(0xFFC8FFE9).copy(alpha = alpha * 1.6f),
                startY = y - h, endY = y,
            ),
            Offset(x, y - h),
            Size(9f, h),
        )
        x += 3f
    }
}

/** Небо, сияние, горы, лес и озеро. [bottom] - нижний край озера. */
private fun DrawScope.landscape(bottom: Float, amps: FloatArray, horizon: Float, moon: Boolean, lake: Float = 150f) {
    val water = bottom - lake
    val full = size.height / (size.width / W)
    drawRect(Color(0xFF040A16), size = Size(W, full))
    drawRect(
        Brush.verticalGradient(0f to Color(0xFF02040E), 0.7f to Color(0xFF0B1B3E), 1f to Color(0xFF174066), startY = 0f, endY = bottom),
        size = Size(W, bottom),
    )
    stars(water - 90, 200, 8)
    curtain(amps, horizon)
    if (moon) {
        drawCircle(Color(0x1AFFF3D6), 44f, Offset(326f, 96f))
        drawCircle(Color(0xFFFFF3D6), 22f, Offset(326f, 96f))
    }
    val r = Random(8)
    val far = ridge(water - 92, water - 70, 40f, r)
    val near = ridge(water - 40, water - 56, 28f, r)
    drawPath(area(far, water), Color(0xFF1B3358))
    val edge = Path().apply {
        moveTo(far.first().x, far.first().y)
        far.forEach { lineTo(it.x, it.y) }
    }
    drawPath(edge, Color(0x739FD8E8), style = Stroke(1.2f))
    drawPath(area(near, water), Color(0xFF0B172E))
    drawRect(
        Brush.verticalGradient(listOf(Color(0xFF123B5C), Color(0xFF040A16)), startY = water, endY = bottom),
        Offset(0f, water),
        Size(W, lake),
    )
    val colors = listOf(Color(0xFF5CF0C4), Color(0xFF8C7BFF), Color(0xFFBFE9FF))
    repeat((lake / 2).toInt()) {
        val x = r.nextFloat() * 360
        val dy = 4 + r.nextFloat() * (lake - 10)
        val width = 10 + r.nextFloat() * 60
        drawRoundRect(colors[it % 3].copy(alpha = 0.5f * (1 - dy / lake)), Offset(x, water + dy), Size(width, 1.4f), CornerRadius(0.7f))
    }
    for (range in listOf(0..110, 280..390)) {
        for (x in range step 11) pine(x + r.nextFloat() * 8 - 4, water + 6, 26 + r.nextFloat() * 46)
        drawRect(Color(0xFF02060E), Offset(range.first.toFloat(), water), Size((range.last - range.first).toFloat(), 9f))
    }
}

@Composable
private fun HourRow(hours: List<Int>, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth()) {
        hours.forEach { Txt("%02d".format(it), 12, color = LocalPalette.current.muted, modifier = Modifier.weight(1f), align = TextAlign.Center) }
    }
}

/** «Сияние»: высота всполоха - сколько храпели в этот час. */
@Composable
fun AuroraChart(hours: List<Int>, values: List<Int>) {
    val c = LocalPalette.current
    val shape = RoundedCornerShape(24.dp)
    val top = maxOf(values.max(), 1)
    Column(Modifier.fillMaxWidth().clip(shape).border(1.dp, c.border, shape).background(c.bg)) {
        Box(
            Modifier.fillMaxWidth().height(250.dp).drawWithCache {
                val k = size.width / W
                val h = size.height / k
                val horizon = h - 90
                // по краям повторяем крайние значения, чтобы всполох стоял над своим часом
                val heights = values.map { 12f + (horizon - 20) * it / top }
                val amps = (listOf(heights.first()) + heights + heights.last()).toFloatArray()
                onDrawBehind {
                    scale(k, k, Offset.Zero) { landscape(h, amps, horizon, moon = false, lake = 40f) }
                }
            },
        )
        HourRow(hours, Modifier.padding(top = 8.dp))
        Txt(
            "Высота сияния: сколько вы храпели в этот час", 12, color = c.muted,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), align = TextAlign.Center,
        )
    }
}

/** «Аврора»: храп по часам плавной волной. */
@Composable
fun WaveChart(hours: List<Int>, values: List<Int>) {
    val c = LocalPalette.current
    val top = maxOf(values.max(), 1)
    CardBox {
        Txt("Волна ночи", 15, FontWeight.SemiBold)
        Canvas(Modifier.fillMaxWidth().height(130.dp).padding(top = 14.dp)) {
            val step = size.width / values.size
            val points = values.mapIndexed { i, v -> Offset(step * (i + 0.5f), size.height - 4.dp.toPx() - (size.height - 12.dp.toPx()) * v / top) }
            val line = Path().apply {
                moveTo(points.first().x, points.first().y)
                for (i in 1 until points.size) {
                    val a = points[i - 1]
                    val b = points[i]
                    val mid = (a.x + b.x) / 2
                    cubicTo(mid, a.y, mid, b.y, b.x, b.y)
                }
            }
            val fill = Path().apply {
                addPath(line)
                lineTo(points.last().x, size.height)
                lineTo(points.first().x, size.height)
                close()
            }
            drawPath(fill, Brush.verticalGradient(listOf(mint.copy(alpha = 0.7f), Color.Transparent)))
            drawPath(line, c.accent, style = Stroke(3.dp.toPx()))
            val peak = points.minBy { it.y }
            if (values.max() > 0) drawCircle(Color.White, 6.dp.toPx(), peak)
        }
        Spacer(Modifier.height(8.dp))
        HourRow(hours)
    }
}
