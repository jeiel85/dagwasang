package com.jeiel85.dagwasang.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.jeiel85.dagwasang.core.Table
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** What a table is served from. */
class Mat(val name: String, ground: Long, ink: Long, tray: Long) { val ground = Color(ground); val ink = Color(ink); val tray = Color(tray) }
val MATS = listOf(Mat("나무 소반", 0xFFF3E6D0, 0xFF4A3524, 0xFFB98A5E), Mat("옻칠 소반", 0xFF2A1D1F, 0xFFF3E3D3, 0xFF7A2E2E), Mat("백자 쟁반", 0xFFE7EDF0, 0xFF2F3B45, 0xFFFAFCFC), Mat("대나무 채반", 0xFFE5ECD9, 0xFF2F3D28, 0xFFB3BE84))
val Table.mat get() = MATS[(number - 1) % MATS.size]
/** What each kind of sweet is made with. */
val NAMES = listOf("송화", "흑임자", "오미자", "녹차", "콩", "계피", "자색고구마", "청치자", "쌀", "팥", "쑥", "단호박")
private val DOUGH = listOf(0xFFE9C25A, 0xFF4A4541, 0xFFE58CA0, 0xFF8DB36B, 0xFFE3CFA4, 0xFFB9713F, 0xFF8E6FC2, 0xFF5E9BC9, 0xFFF4F1E8, 0xFFA8463A, 0xFF3F8F84, 0xFFF29B54).map { Color(it) }
/** How much higher a layer lies than the one below it, in sides of a sweet. */
private const val RISE = .07f

/** Where the sweets of a table lie in [area], and where the tray stands in [low]. The same for the screen and the touches. */
class Board(val table: Table, area: Rect, low: Rect, most: Float) {
    /** The side of a sweet on the table. A split screen can leave no room at all; the sweets are then small, never of no size. */
    val side = minOf(area.width / (table.wide / 2f), area.height / (table.tall / 2f + 3 * RISE), most).coerceAtLeast(4f)
    private val left = area.center.x - table.wide * side / 4
    private val top = area.center.y - table.tall * side / 4 + 1.5f * RISE * side
    /** The side of a place on the tray. */
    val place = minOf(low.width / (Table.SLOTS + .4f), low.height / 1.36f, most * .8f).coerceAtLeast(3f)
    val tray = Rect(low.center.x - place * (Table.SLOTS + .4f) / 2, low.center.y - place * .68f, low.center.x + place * (Table.SLOTS + .4f) / 2, low.center.y + place * .68f)

    /** The left top corner of sweet [i]. */
    fun at(i: Int) = table.sweets[i].let { Offset(left + it.x * side / 2, top + it.y * side / 2 - it.layer * RISE * side) }
    /** The left top corner of place [k] on the tray; between two places while a sweet slides. */
    fun slot(k: Float) = Offset(tray.left + place * (.2f + k), tray.top + place * .18f)
    /** The sweet seen at [p]: of those that overlap there, the one on top. */
    fun sweetAt(p: Offset, gone: (Int) -> Boolean) = table.sweets.indices.lastOrNull { i -> !gone(i) && at(i).let { p.x >= it.x && p.x < it.x + side && p.y >= it.y && p.y < it.y + side } }
}

/** One sweet as it came out of its mould. The dough tells the kind and so does the pattern, for eyes that do not tell colours apart. */
fun DrawScope.sweet(kind: Int, at: Offset, r: Float, alpha: Float = 1f) {
    if (r <= 0f) return   // a window with no room at all: a shading of no size cannot be made
    val c = DOUGH[kind]
    val ink = (if (c.luminance() < .2f) lerp(c, Color.White, .4f) else lerp(c, Color.Black, .3f)).copy(alpha = alpha)
    val w = r * .09f; val line = Stroke(w)
    drawCircle(Color.Black.copy(alpha = .16f * alpha), r, at + Offset(0f, r * .09f))
    drawCircle(Brush.radialGradient(listOf(lerp(c, Color.White, .3f), c, lerp(c, Color.Black, .14f)), at - Offset(r * .3f, r * .35f), r * 1.6f), r, at, alpha)
    drawCircle(ink, r * .86f, at, style = Stroke(r * .06f))
    fun ring(q: Float) = drawCircle(ink, r * q, at, style = line)
    fun dot(q: Float, far: Float = 0f, turn: Float = 0f) { val a = Math.toRadians(turn - 90.0); drawCircle(ink, r * q, at + Offset(cos(a).toFloat(), sin(a).toFloat()) * (r * far)) }
    fun leaves(n: Int, far: Float, long: Float, wide: Float, turn: Float = 0f) { for (k in 0 until n) rotate(turn + 360f * k / n, at) { drawOval(ink, Offset(at.x - r * wide / 2, at.y - r * (far + long / 2)), Size(r * wide, r * long), style = line) } }
    when (kind) {
        0 -> { leaves(6, .42f, .46f, .3f); dot(.12f) }
        1 -> { ring(.6f); ring(.34f); dot(.1f) }
        2 -> { for (k in 0 until 5) dot(.19f, .42f, 72f * k); dot(.09f) }
        3 -> { leaves(4, .38f, .58f, .28f, 45f); dot(.08f) }
        4 -> for (d in listOf(-.22f, .22f)) { drawLine(ink, at + Offset(r * d, -r * .58f), at + Offset(r * d, r * .58f), w); drawLine(ink, at + Offset(-r * .58f, r * d), at + Offset(r * .58f, r * d), w) }
        5 -> for (k in 0 until 3) rotate(120f * k, at) { drawArc(ink, 90f, 180f, false, at + Offset(-r * .3f, -r * .64f), Size(r * .6f, r * .64f), style = line) }
        6 -> for (turn in listOf(0f, 45f)) rotate(turn, at) { drawRect(ink, at - Offset(r * .42f, r * .42f), Size(r * .84f, r * .84f), style = line) }
        7 -> for (j in -1..1) {
            val y = at.y + j * r * .32f
            drawArc(ink, 180f, 180f, false, Offset(at.x - r * .56f, y - r * .14f), Size(r * .56f, r * .28f), style = line)
            drawArc(ink, 0f, 180f, false, Offset(at.x, y - r * .14f), Size(r * .56f, r * .28f), style = line)
        }
        8 -> { rotate(45f, at) { drawRect(ink, at - Offset(r * .4f, r * .4f), Size(r * .8f, r * .8f), style = line) }; dot(.13f) }
        9 -> { for (k in 0 until 3) dot(.2f, .34f, 120f * k) }
        10 -> { for (k in 0 until 12) rotate(30f * k, at) { drawLine(ink, at - Offset(0f, r * .42f), at - Offset(0f, r * .68f), w) }; dot(.2f) }
        else -> for (k in 0 until 4) { val a = Math.toRadians(90.0 * k); drawCircle(ink, r * .3f, at + Offset(cos(a).toFloat(), sin(a).toFloat()) * (r * .3f), style = line) }
    }
}

/** A sweet on its paper, with its left top corner [at]: as it lies on the table and on the tray. One that lies under another is in its shade. */
fun DrawScope.piece(kind: Int, at: Offset, s: Float, shaded: Boolean = false, alpha: Float = 1f) {
    val round = CornerRadius(s * .2f)
    drawRoundRect(Color.Black.copy(alpha = .2f * alpha), at + Offset(s * .04f, s * .08f), Size(s * .92f, s * .92f), round)
    drawRoundRect(Color(0xFFD8C6A2).copy(alpha = alpha), at + Offset(s * .03f, s * .05f), Size(s * .94f, s * .93f), round)
    drawRoundRect(Color(0xFFFBF4E4).copy(alpha = alpha), at + Offset(s * .03f, s * .02f), Size(s * .94f, s * .9f), round)
    sweet(kind, at + Offset(s * .5f, s * .47f), s * .34f, alpha)
    if (shaded) drawRoundRect(Color(0xFF3A2C20).copy(alpha = .42f), at + Offset(s * .03f, s * .02f), Size(s * .94f, s * .96f), round)
}

/** The tray with its seven places. */
fun DrawScope.tray(board: Board, mat: Mat) {
    val p = board.place; val r = board.tray
    drawRoundRect(Color.Black.copy(alpha = .16f), r.topLeft + Offset(0f, p * .08f), r.size, CornerRadius(p * .3f))
    drawRoundRect(lerp(mat.tray, Color.Black, .24f), r.topLeft, r.size, CornerRadius(p * .3f))
    drawRoundRect(mat.tray, r.topLeft + Offset(p * .06f, p * .05f), Size(r.width - p * .12f, r.height - p * .14f), CornerRadius(p * .26f))
    for (k in 0 until Table.SLOTS) drawRoundRect(lerp(mat.tray, Color.Black, .1f), board.slot(k.toFloat()) + Offset(p * .05f, p * .05f), Size(p * .9f, p * .9f), CornerRadius(p * .2f))
}

/** The table as it was served, a plate of three for every kind, around [mid]. As [laid] grows from 0, the plates are set down one after another. */
fun DrawScope.feast(table: Table, mid: Offset, width: Float, height: Float, laid: Float = 99f) {
    val n = table.kinds; val cols = ceil(sqrt(n.toFloat())).toInt(); val rows = (n + cols - 1) / cols
    val d = minOf(width / cols, height / rows)
    for (k in 0 until n) {
        val q = ((laid - k * .1f) / .45f).coerceIn(0f, 1f); if (q == 0f) continue
        val inRow = if (k / cols == rows - 1) n - cols * (rows - 1) else cols
        val at = mid + Offset((k % cols - (inRow - 1) / 2f) * d, (k / cols - (rows - 1) / 2f) * d)
        val r = d * .44f * (1 - (1 - q) * (1 - q))
        drawCircle(Color.Black.copy(alpha = .16f), r, at + Offset(0f, r * .07f))
        drawCircle(Color(0xFFFDFBF5), r, at)
        drawCircle(Color(0xFFD5DADD), r * .97f, at, style = Stroke(r * .04f))
        drawCircle(Color(0xFFE6E9EA), r * .8f, at, style = Stroke(r * .03f))
        for (j in 0 until 3) { val a = Math.toRadians(-90.0 + 120 * j); sweet(k, at + Offset(cos(a).toFloat(), sin(a).toFloat()) * (r * .39f), r * .33f) }
    }
}

/** A served table as a picture, for the album. */
fun portrait(table: Table, side: Int = 420) = ImageBitmap(side, side).also {
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(it), Size(side.toFloat(), side.toFloat())) { feast(table, center, side * .92f, side * .92f) }
}
