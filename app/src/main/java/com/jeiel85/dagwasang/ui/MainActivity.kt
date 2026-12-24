package com.jeiel85.dagwasang.ui

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import com.jeiel85.dagwasang.core.Serving
import com.jeiel85.dagwasang.core.Table
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

class MainActivity : ComponentActivity() {
    private lateinit var sound: Sound
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sound = Sound(this)
        val sp = getSharedPreferences("play", Context.MODE_PRIVATE)
        setContent {
            var number by remember { mutableIntStateOf(sp.getInt("table", 1)) }
            var album by rememberSaveable { mutableStateOf(false) }
            var on by remember { mutableStateOf(sp.getBoolean("sound", true)) }
            val serving = remember(number) { Serving(Table(number), sp.getString("log", "").orEmpty()) }
            val hour = if (album) MATS[0] else serving.table.mat
            sound.on = on
            LaunchedEffect(hour) { (if (hour.ground.luminance() < .4f) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0)).let { enableEdgeToEdge(it, it) } }
            MaterialTheme(lightColorScheme(primary = hour.ink, surface = hour.ground, onSurface = hour.ink)) {
                Box(Modifier.fillMaxSize().background(hour.ground)) {
                    if (album) Album(if (serving.done) number else number - 1, hour) { album = false }
                    else key(number) {
                        Play(serving, sound, on, { on = !on; sp.edit { putBoolean("sound", on) } }, { sp.edit { putString("log", it) } }, { album = true }) {
                            sp.edit { putInt("table", number + 1); putString("log", "") }; number++
                        }
                    }
                }
            }
        }
    }
    override fun onDestroy() { sound.release(); super.onDestroy() }
}

private val WORDS = listOf("셋이 모이면 한 접시가 돼요.", "덮인 것은 기다리면 드러나요.", "천천히 골라도 차는 식지 않아요.", "하나씩 덜어 내니 상이 환해졌어요.", "오늘도 한 상, 곱게 차렸어요.")
/** How long a sweet takes from the table to the tray, in seconds. */
private const val FLY = .22f

private class Fly(var at: Offset, val speed: Offset, var life: Float, val size: Float, val beat: Float)
/** A sweet on its way from the table to place [to] on the tray. */
private class Hop(val sweet: Int, val kind: Int, val from: Offset, val to: Float, var done: Float = 0f)
/** One of a three that leaves the tray once the third, the one [landing], has come down after [wait]. */
private class Pop(val kind: Int, val slot: Float, var wait: Float, val landing: Boolean, var done: Float = 0f)

@Composable
private fun Play(serving: Serving, sound: Sound, soundOn: Boolean, setSound: () -> Unit, save: (String) -> Unit, album: () -> Unit, next: () -> Unit) {
    val table = serving.table; val mat = table.mat
    val haptic = LocalHapticFeedback.current
    var version by remember { mutableIntStateOf(0) }
    var time by remember { mutableFloatStateOf(0f) }
    var finished by remember { mutableStateOf(serving.done) }
    // How long ago the last three was served: the tray goes, and the plates are set down one after another.
    var laid by remember { mutableFloatStateOf(if (serving.done) 99f else 0f) }
    // A sweet that was touched while another lies on it, and how far its shake has run.
    var shaken by remember { mutableIntStateOf(-1) }
    var shake by remember { mutableFloatStateOf(1f) }
    // Where each sweet on the tray is drawn, in places: it slides to where it belongs, after waiting for a three beside it to leave.
    val shown = remember { HashMap<Int, Float>().also { serving.tray.forEachIndexed { k, s -> it[s] = k.toFloat() } } }
    var hold by remember { mutableFloatStateOf(0f) }
    val hops = remember { ArrayList<Hop>() }
    val pops = remember { ArrayList<Pop>() }
    val flies = remember { ArrayList<Fly>() }

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val px = LocalDensity.current.density
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        val wide = w > h; val bar = 60 * px; val gap = 20 * px
        val area = if (wide) Rect(gap, bar, w * .58f, h - bar) else Rect(gap, bar + gap / 2, w - gap, h - bar - 104 * px)
        val low = if (wide) Rect(w * .6f, h / 2 - 60 * px, w - gap / 2, h / 2 + 60 * px) else Rect(gap / 2, h - bar - 96 * px, w - gap / 2, h - bar - 4 * px)
        val board = remember(w, h) { Board(table, area, low, 88 * px) }

        /** What follows a change: a sweet taken from [from], or with null one put back. */
        fun changed(from: Offset?) {
            version++; save(serving.log)
            val i = serving.last
            if (from != null && i != null) {
                val kind = table.sweets[i].kind
                // With a third on its way the two before it wait in their places, also one that was itself still on its way.
                if (serving.three) hops.removeAll { it.kind == kind }
                hops += Hop(i, kind, from, serving.slot.toFloat())
                if (serving.three) {
                    // The two that waited stay where they are until the third lands beside them; then all three go.
                    for (k in 0..2) pops += Pop(kind, (serving.slot - k).toFloat(), FLY, k == 0)
                    hold = FLY; sound.place(serving.served); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                } else sound.tok(.28f)
            } else { hops.clear(); pops.clear(); hold = 0f; sound.tok(.18f) }
            shown.keys.retainAll(serving.tray.toSet())
            serving.tray.forEachIndexed { k, s -> if (s !in shown) shown[s] = k.toFloat() }
            if (serving.done && !finished) { finished = true; sound.bowl(); haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
        }

        LaunchedEffect(w, h) {
            var last = 0L
            while (true) withFrameNanos { t ->
                val dt = if (last == 0L) 0f else ((t - last) / 1e9f).coerceAtMost(.04f); last = t; time += dt
                if (shake < 1f) shake = (shake + dt / .35f).coerceAtMost(1f)
                hops.removeAll { it.done += dt / FLY; it.done >= 1f }
                pops.removeAll { if (it.wait > 0f) it.wait -= dt else it.done += dt / .3f; it.done >= 1f }
                if (hold > 0f) hold -= dt
                else for (e in shown.entries) { val k = serving.tray.indexOf(e.key); if (k >= 0) e.setValue(e.value + (k - e.value) * (dt * 16f).coerceAtMost(1f)) }
                if (finished) laid += dt
                flies.removeAll { f -> f.at += f.speed * dt; f.life -= dt * .14f; f.life <= 0 }
                if (finished && flies.size < 26 && Random.nextFloat() < dt * 5) flies += Fly(Offset(Random.nextFloat() * w, h * (.2f + Random.nextFloat() * .6f)), Offset((Random.nextFloat() - .5f) * 30 * px, -(8 + Random.nextFloat() * 22) * px), 1f, (1.6f + Random.nextFloat() * 2) * px, Random.nextFloat() * 6f)
            }
        }

        val told = when {
            version < 0 -> ""
            finished -> "${table.number}번째 다과상, 다식을 모두 대접했어요"
            else -> "다식 ${serving.left}개가 남았어요. 소반에는 " + if (serving.tray.isEmpty()) "아무것도 없어요" else serving.tray.joinToString(", ") { NAMES[table.sweets[it].kind] } + " 다식이 있어요"
        }
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = told }.pointerInput(w, h) {
            awaitEachGesture {
                val down = awaitFirstDown(); if (finished) return@awaitEachGesture
                down.consume(); var far = false
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    // A touch that the system takes away comes as a lift already used up: that is no tap.
                    if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop || !change.pressed && change.isConsumed) far = true
                    change.consume()
                    if (!change.pressed) break
                }
                if (far) return@awaitEachGesture
                val i = board.sweetAt(down.position) { serving.gone(it) } ?: return@awaitEachGesture
                // A sweet under another, or one more than the tray holds, only shakes its head.
                if (serving.take(i)) changed(board.at(i)) else { shaken = i; shake = 0f; sound.tok(.12f) }
            }
        }) {
            time; version
            if (laid < .4f) tray(board, mat) else feast(table, area.center, area.width, area.height, laid - .4f)
            for (i in table.sweets.indices) if (!serving.gone(i)) {
                val aside = if (i == shaken && shake < 1f) Offset(sin(shake * 19f) * (1 - shake) * board.side * .05f, 0f) else Offset.Zero
                piece(table.sweets[i].kind, board.at(i) + aside, board.side, !serving.bare(i))
            }
            for (s in serving.tray) if (hops.none { it.sweet == s }) piece(table.sweets[s].kind, board.slot(shown[s] ?: 0f), board.place)
            for (p in pops) {
                val at = board.slot(p.slot)
                if (p.wait > 0f) { if (!p.landing) piece(p.kind, at, board.place) }
                else scale(1f + p.done * .3f, at + Offset(board.place / 2, board.place / 2)) { piece(p.kind, at, board.place, alpha = 1f - p.done) }
            }
            // Up a little, across, and down onto its place, growing smaller on the way.
            for (hop in hops) {
                val p = hop.done; val ease = p * p * (3 - 2 * p); val to = board.slot(hop.to)
                piece(hop.kind, Offset(hop.from.x + (to.x - hop.from.x) * ease, hop.from.y + (to.y - hop.from.y) * ease - board.side * .3f * sin(p * 3.14159f)), board.side + (board.place - board.side) * ease)
            }
            for (f in flies) { val a = (f.life * 3).coerceAtMost(1f) * (.5f + .5f * sin(time * 4f + f.beat)); drawCircle(Color(0xFFFFD98A).copy(alpha = .25f * a), f.size * 3.2f, f.at); drawCircle(Color(0xFFFFF6DC).copy(alpha = a), f.size, f.at) }
        }
        // For a screen reader every sweet that can be taken is a thing of its own, with its name.
        if (version >= 0 && !finished) for (i in table.sweets.indices) if (serving.bare(i)) {
            val at = board.at(i)
            Box(Modifier.align(androidx.compose.ui.AbsoluteAlignment.TopLeft).absoluteOffset { IntOffset(at.x.roundToInt(), at.y.roundToInt()) }.size((board.side / px).dp).semantics {
                contentDescription = "${NAMES[table.sweets[i].kind]} 다식"
                onClick("소반에 올리기") { if (serving.take(i)) changed(board.at(i)); true }
            })
        }
        Row(Modifier.fillMaxWidth().height(60.dp).padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${table.number}번째 다과상", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = mat.ink)
            Text(if (version >= 0) "${serving.left}개 남음 · ${mat.name}" else "", Modifier.weight(1f).padding(start = 10.dp), color = mat.ink, fontSize = 14.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Tool(if (soundOn) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff, if (soundOn) "소리 끄기" else "소리 켜기", mat.ink, setSound)
            Tool(Icons.Outlined.GridView, "차려 낸 다과상 보기", mat.ink, album)
        }
        if (!finished) Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(60.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (version >= 0 && serving.stuck) "소반이 가득 찼어요. 되돌려서 다시 골라 보세요" else if (table.number < 3) "덮이지 않은 다식을 눌러 소반에 올려요. 같은 것 셋이 모이면 손님상에 나가요" else if (table.number < 6) "소반은 일곱 칸이에요. 가득 차기 전에 셋을 맞춰 주세요" else "", Modifier.weight(1f).padding(start = 4.dp), color = mat.ink)
            Tool(Icons.AutoMirrored.Outlined.Undo, "하나 되돌리기", mat.ink) { if (serving.undo()) changed(null) }
            Tool(Icons.Outlined.Lightbulb, "하나 올려 주기", mat.ink) {
                val before = serving.picks
                if (serving.hint()) changed(serving.last?.takeIf { serving.picks > before }?.let { board.at(it) })
            }
        }
        AnimatedVisibility(finished, Modifier.align(if (wide) Alignment.CenterEnd else Alignment.BottomCenter).fillMaxWidth(if (wide) .42f else 1f), enter = slideInVertically { it / 2 } + fadeIn()) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp)) {
                Text("다식 ${table.sweets.size}개를\n모두 대접했어요", color = mat.ink, fontSize = 30.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold)
                Text(WORDS[table.number % WORDS.size], Modifier.padding(top = 8.dp, bottom = 20.dp), color = mat.ink, fontSize = 16.sp)
                Button(next, Modifier.widthIn(max = 360.dp).fillMaxWidth().height(56.dp), shape = RoundedCornerShape(28.dp), colors = ButtonDefaults.buttonColors(mat.ink, mat.ground)) { Text("다음 다과상으로", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun Tool(icon: ImageVector, name: String, ink: Color, onClick: () -> Unit) = IconButton(onClick) { Icon(icon, name, tint = ink) }

@Composable
private fun Album(done: Int, hour: Mat, back: () -> Unit) {
    BackHandler(onBack = back)
    LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.fillMaxSize(), contentPadding = WindowInsets.safeDrawing.add(WindowInsets(16.dp, 0.dp, 16.dp, 24.dp)).asPaddingValues(), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(bottom = 8.dp)) {
                IconButton(back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "뒤로", tint = hour.ink) }
                Text(if (done == 0) "아직 차려 낸 상이\n없어요" else "차려 낸 다과상\n${done}상", fontSize = 28.sp, lineHeight = 37.sp, fontWeight = FontWeight.Bold, color = hour.ink)
            }
        }
        items(done) { k ->
            val i = done - k
            // Drawn once and off the main thread, so that scrolling only moves pictures.
            val card by produceState<Pair<Table, ImageBitmap>?>(null, i) { value = withContext(Dispatchers.Default) { Table(i).let { it to portrait(it) } } }
            val light = card?.first?.mat ?: hour
            Column(Modifier.clip(RoundedCornerShape(20.dp)).background(if (card == null) hour.ink.copy(alpha = .08f) else lerpGround(light))) {
                Canvas(Modifier.fillMaxWidth().aspectRatio(1f).semantics { contentDescription = "${i}번째 다과상" }) {
                    card?.let { drawImage(it.second, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Medium) }
                }
                Text("${i}번째 · ${light.name}", Modifier.padding(start = 14.dp, bottom = 12.dp), color = if (card == null) hour.ink else light.ink, fontSize = 14.sp)
            }
        }
    }
}

/** A card is a little apart from the page it lies on, also when both have the same light. */
private fun lerpGround(hour: Mat) = androidx.compose.ui.graphics.lerp(hour.ground, hour.ink, .07f)
