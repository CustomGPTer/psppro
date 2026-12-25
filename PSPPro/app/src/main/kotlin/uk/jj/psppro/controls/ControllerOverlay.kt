package uk.jj.psppro.controls

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import uk.jj.psppro.ui.theme.Outfit
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sqrt

/** Where controller input goes: the running game, or nowhere (previews). */
interface PadSink {
    fun buttons(down: Int, up: Int)
    fun analog(x: Float, y: Float)
    fun action(action: Int, pressed: Boolean)
    fun pressedFeedback()
}

object NoPad : PadSink {
    override fun buttons(down: Int, up: Int) {}
    override fun analog(x: Float, y: Float) {}
    override fun action(action: Int, pressed: Boolean) {}
    override fun pressedFeedback() {}
}

/** Base size of each piece in dp (before the size setting and per-piece scale). */
private fun baseSize(p: Part): Size = when (p) {
    Part.DPAD -> Size(152f, 152f)
    Part.STICK -> Size(132f, 132f)
    Part.FACE -> Size(168f, 168f)
    Part.L, Part.R -> Size(108f, 46f)
    Part.SELECT, Part.START -> Size(74f, 32f)
    Part.MENU -> Size(46f, 46f)
    Part.FAST, Part.REWIND -> Size(46f, 46f)
}

private sealed interface Touch {
    data object None : Touch
    data object Dpad : Touch
    data class Stick(val centre: Offset) : Touch
    data object Face : Touch
    data class Button(val part: Part) : Touch
    data class Drag(val part: Part, val grab: Offset) : Touch
}

/**
 * PSPPro's on-screen controller. Multi-touch, slide between D-pad directions and between face
 * buttons, fixed or floating stick. In [editing] mode pieces are dragged instead of pressed.
 */
@Composable
fun ControllerOverlay(
    cfg: ControlsConfig,
    portrait: Boolean,
    sink: PadSink,
    modifier: Modifier = Modifier.fillMaxSize(),
    editing: Boolean = false,
    selected: Part? = null,
    onSelect: (Part?) -> Unit = {},
    onLayoutChange: (Map<Part, Placement>) -> Unit = {},
    hidden: Boolean = false,
    onTouched: () -> Unit = {},
    showFast: Boolean = false,
    showRewind: Boolean = false,
    fastOn: Boolean = false,
) {
    val skin = remember(cfg.skin, cfg.customColour) { Skins.resolve(cfg) }
    val layout = cfg.layout(portrait)
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    var pressed by remember { mutableIntStateOf(0) }
    var stickX by remember { mutableFloatStateOf(0f) }
    var stickY by remember { mutableFloatStateOf(0f) }
    var floatCentre by remember { mutableStateOf<Offset?>(null) }
    val currentLayout = rememberUpdatedState(layout)
    val currentCfg = rememberUpdatedState(cfg)
    val currentSink = rememberUpdatedState(sink)
    val currentEditing = rememberUpdatedState(editing)
    val currentShowFast = rememberUpdatedState(showFast)
    val currentShowRewind = rememberUpdatedState(showRewind)
    val currentOnSelect = rememberUpdatedState(onSelect)
    val currentOnLayout = rememberUpdatedState(onLayoutChange)
    val currentOnTouched = rememberUpdatedState(onTouched)

    BoxWithConstraints(modifier) {
        val w = constraints.maxWidth.toFloat()
        val h = constraints.maxHeight.toFloat()
        val dp = density.density

        fun visibleParts(lay: Map<Part, Placement>) = Part.entries.filter { p ->
            (lay[p]?.visible ?: true) && (p != Part.FAST || currentShowFast.value) && (p != Part.REWIND || currentShowRewind.value)
        }

        fun rectOf(p: Part, lay: Map<Part, Placement>, c: ControlsConfig): Rect {
            val pl = lay[p] ?: return Rect.Zero
            val s = baseSize(p)
            val k = c.size * pl.scale * dp
            val sw = s.width * k
            val sh = s.height * k
            val cx = (pl.x * w).coerceIn(sw / 2f, w - sw / 2f)
            val cy = (pl.y * h).coerceIn(sh / 2f, h - sh / 2f)
            return Rect(cx - sw / 2f, cy - sh / 2f, cx + sw / 2f, cy + sh / 2f)
        }

        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(w, h) {
                    val touches = HashMap<PointerId, Touch>()
                    val masks = HashMap<PointerId, Int>()
                    var lastMask = 0
                    var analogOwner: PointerId? = null
                    awaitPointerEventScope {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val lay = currentLayout.value
                            val c = currentCfg.value
                            val parts = visibleParts(lay)
                            if (ev.type == PointerEventType.Press) currentOnTouched.value()
                            for (ch in ev.changes) {
                                val id = ch.id
                                if (ch.pressed && !ch.previousPressed) {
                                    // New finger: work out what it's on.
                                    val pos = ch.position
                                    val t: Touch = if (currentEditing.value) {
                                        val hit = parts.reversed().firstOrNull { rectOf(it, lay, c).inflate(8 * dp).contains(pos) }
                                        currentOnSelect.value(hit)
                                        if (hit != null) Touch.Drag(hit, pos - rectOf(hit, lay, c).center) else Touch.None
                                    } else {
                                        hitTest(pos, parts, lay, c, ::rectOf, dp)
                                    }
                                    if (t is Touch.Stick && c.floatingStick) floatCentre = t.centre
                                    touches[id] = t
                                    if (t is Touch.Stick) analogOwner = id
                                    ch.consume()
                                }
                                val t = touches[id] ?: continue
                                if (!ch.pressed) {
                                    // Finger lifted.
                                    if (t is Touch.Button && t.part == Part.MENU && rectOf(Part.MENU, lay, c).inflate(16 * dp).contains(ch.position)) {
                                        currentSink.value.action(Psp.ACTION_MENU, true)
                                        currentSink.value.action(Psp.ACTION_MENU, false)
                                    }
                                    if (t is Touch.Button && t.part == Part.FAST) currentSink.value.action(Psp.ACTION_FAST, false)
                                    if (t is Touch.Button && t.part == Part.REWIND) currentSink.value.action(Psp.ACTION_REWIND, false)
                                    if (analogOwner == id) {
                                        analogOwner = null
                                        stickX = 0f; stickY = 0f
                                        floatCentre = null
                                        currentSink.value.analog(0f, 0f)
                                    }
                                    touches.remove(id); masks.remove(id)
                                    ch.consume()
                                    continue
                                }
                                when (t) {
                                    is Touch.Drag -> {
                                        val r = rectOf(t.part, lay, c)
                                        val centre = ch.position - t.grab
                                        val nx = (centre.x / w).coerceIn(0f, 1f)
                                        val ny = (centre.y / h).coerceIn(0f, 1f)
                                        // Snap gently to a 1% grid so things line up.
                                        val sx = (nx * 100f).let { kotlin.math.round(it) / 100f }
                                        val sy = (ny * 100f).let { kotlin.math.round(it) / 100f }
                                        if (r != Rect.Zero) {
                                            val pl = lay.getValue(t.part)
                                            currentOnLayout.value(lay + (t.part to pl.copy(x = sx, y = sy)))
                                        }
                                    }
                                    is Touch.Dpad -> masks[id] = dpadMask(ch.position, rectOf(Part.DPAD, lay, c))
                                    is Touch.Face -> masks[id] = faceMask(ch.position, rectOf(Part.FACE, lay, c))
                                    is Touch.Stick -> {
                                        val r = rectOf(Part.STICK, lay, c)
                                        val centre = if (c.floatingStick) t.centre else r.center
                                        val radius = r.width * 0.42f
                                        var dx = (ch.position.x - centre.x) / radius
                                        var dy = (ch.position.y - centre.y) / radius
                                        val len = sqrt(dx * dx + dy * dy)
                                        if (len > 1f) { dx /= len; dy /= len }
                                        stickX = dx; stickY = dy
                                        currentSink.value.analog(dx, -dy)
                                    }
                                    is Touch.Button -> masks[id] = when (t.part) {
                                        Part.L -> Psp.L; Part.R -> Psp.R; Part.START -> Psp.START; Part.SELECT -> Psp.SELECT
                                        else -> 0
                                    }.also {
                                        if (ch.pressed && !ch.previousPressed) {
                                            if (t.part == Part.FAST) currentSink.value.action(Psp.ACTION_FAST, true)
                                            if (t.part == Part.REWIND) currentSink.value.action(Psp.ACTION_REWIND, true)
                                        }
                                    }
                                    Touch.None -> {}
                                }
                                ch.consume()
                            }
                            if (!currentEditing.value) {
                                var mask = 0
                                masks.values.forEach { mask = mask or it }
                                if (mask != lastMask) {
                                    val down = mask and lastMask.inv()
                                    val up = lastMask and mask.inv()
                                    currentSink.value.buttons(down, up)
                                    if (down != 0) currentSink.value.pressedFeedback()
                                    lastMask = mask
                                    pressed = mask
                                }
                            }
                        }
                    }
                }
        ) {
            if (hidden && !editing) return@Canvas
            val alpha = cfg.opacity.coerceIn(0.15f, 1f)
            for (p in visibleParts(layout)) {
                val r = rectOf(p, layout, cfg)
                if (r == Rect.Zero) continue
                val sel = editing && p == selected
                if (editing) {
                    drawRoundRect(
                        if (sel) Color(0x553D8BFF) else Color(0x22FFFFFF),
                        r.topLeft - Offset(6 * dp, 6 * dp), Size(r.width + 12 * dp, r.height + 12 * dp),
                        CornerRadius(14 * dp),
                    )
                    drawRoundRect(
                        if (sel) Color(0xFF6FD3FF) else Color(0x66FFFFFF),
                        r.topLeft - Offset(6 * dp, 6 * dp), Size(r.width + 12 * dp, r.height + 12 * dp),
                        CornerRadius(14 * dp),
                        style = Stroke(1.5f * dp, pathEffect = if (sel) null else PathEffect.dashPathEffect(floatArrayOf(8f * dp, 6f * dp)))
                    )
                }
                when (p) {
                    Part.DPAD -> drawDpad(r, skin, pressed, alpha, dp)
                    Part.STICK -> {
                        val c = if (cfg.floatingStick && floatCentre != null) floatCentre!! else r.center
                        val a = if (cfg.floatingStick && floatCentre == null && !editing) alpha * 0.45f else alpha
                        drawStick(Rect(c - Offset(r.width / 2, r.height / 2), r.size), skin, stickX, stickY, a, dp)
                    }
                    Part.FACE -> drawFace(r, skin, pressed, alpha, dp)
                    Part.L -> drawShoulder(r, skin, "L", pressed and Psp.L != 0, alpha, dp, measurer, left = true)
                    Part.R -> drawShoulder(r, skin, "R", pressed and Psp.R != 0, alpha, dp, measurer, left = false)
                    Part.SELECT -> drawPill(r, skin, "SELECT", pressed and Psp.SELECT != 0, alpha, dp, measurer)
                    Part.START -> drawPill(r, skin, "START", pressed and Psp.START != 0, alpha, dp, measurer)
                    Part.MENU -> drawMenu(r, skin, alpha, dp)
                    Part.FAST -> drawFast(r, skin, alpha, dp, forward = true, on = fastOn)
                    Part.REWIND -> drawFast(r, skin, alpha, dp, forward = false, on = false)
                }
            }
        }
    }
}

private fun hitTest(
    pos: Offset,
    parts: List<Part>,
    lay: Map<Part, Placement>,
    c: ControlsConfig,
    rectOf: (Part, Map<Part, Placement>, ControlsConfig) -> Rect,
    dp: Float,
): Touch {
    // Small buttons first so they're never swallowed by the bigger zones.
    for (p in listOf(Part.MENU, Part.START, Part.SELECT, Part.L, Part.R, Part.FAST, Part.REWIND)) {
        if (p in parts && rectOf(p, lay, c).inflate(10 * dp).contains(pos)) return Touch.Button(p)
    }
    if (Part.FACE in parts) {
        val r = rectOf(Part.FACE, lay, c)
        if (dist(pos, r.center) < r.width * 0.62f) return Touch.Face
    }
    if (Part.DPAD in parts) {
        val r = rectOf(Part.DPAD, lay, c)
        if (dist(pos, r.center) < r.width * 0.62f) return Touch.Dpad
    }
    if (Part.STICK in parts) {
        val r = rectOf(Part.STICK, lay, c)
        if (c.floatingStick) {
            // Floating: anywhere in the stick's half of the screen, away from the D-pad.
            val zone = r.inflate(r.width * 0.9f)
            if (zone.contains(pos)) return Touch.Stick(pos)
        } else if (dist(pos, r.center) < r.width * 0.7f) return Touch.Stick(r.center)
    }
    return Touch.None
}

private fun dist(a: Offset, b: Offset) = hypot(a.x - b.x, a.y - b.y)

private fun dpadMask(pos: Offset, r: Rect): Int {
    val dx = pos.x - r.center.x
    val dy = pos.y - r.center.y
    if (hypot(dx, dy) < r.width * 0.10f) return 0
    val ang = Math.toDegrees(atan2(-dy, dx).toDouble()).let { if (it < 0) it + 360 else it }
    // 8 directions, each 45°; diagonals press two buttons.
    return when (((ang + 22.5) / 45).toInt() % 8) {
        0 -> Psp.RIGHT
        1 -> Psp.RIGHT or Psp.UP
        2 -> Psp.UP
        3 -> Psp.UP or Psp.LEFT
        4 -> Psp.LEFT
        5 -> Psp.LEFT or Psp.DOWN
        6 -> Psp.DOWN
        else -> Psp.DOWN or Psp.RIGHT
    }
}

private fun faceCentres(r: Rect): List<Pair<Int, Offset>> {
    val o = r.width * 0.31f
    val c = r.center
    return listOf(
        Psp.TRIANGLE to Offset(c.x, c.y - o),
        Psp.CIRCLE to Offset(c.x + o, c.y),
        Psp.CROSS to Offset(c.x, c.y + o),
        Psp.SQUARE to Offset(c.x - o, c.y),
    )
}

private fun faceMask(pos: Offset, r: Rect): Int {
    val centres = faceCentres(r)
    val btnR = r.width * 0.17f
    // Nearest button; if the thumb sits between two, press both (handy for some games).
    val sorted = centres.sortedBy { dist(pos, it.second) }
    val first = sorted[0]
    var mask = first.first
    val d0 = dist(pos, first.second)
    val d1 = dist(pos, sorted[1].second)
    if (d0 > btnR * 0.9f && abs(d1 - d0) < btnR * 0.35f) mask = mask or sorted[1].first
    if (dist(pos, r.center) > r.width * 0.62f) return 0
    return mask
}

// ---------------------------------------------------------------------------------------------
// Drawing

private fun DrawScope.face(skin: Skin, top: Float, bottom: Float, alpha: Float): Brush =
    Brush.verticalGradient(listOf(skin.body.copy(alpha = skin.body.alpha * alpha), skin.bodyLow.copy(alpha = skin.bodyLow.alpha * alpha)), startY = top, endY = bottom)

private fun DrawScope.carbonWeave(path: Path, bounds: Rect, alpha: Float, dp: Float) {
    clipPath(path) {
        val step = 6f * dp
        var y = bounds.top
        var row = 0
        while (y < bounds.bottom) {
            var x = bounds.left + if (row % 2 == 0) 0f else step
            while (x < bounds.right) {
                drawRect(Color.White.copy(alpha = 0.05f * alpha), Offset(x, y), Size(step, step / 2f))
                x += step * 2
            }
            y += step / 2f; row++
        }
    }
}

private fun DrawScope.gloss(path: Path, bounds: Rect, skin: Skin, alpha: Float) {
    if (skin.gloss <= 0f) return
    clipPath(path) {
        drawRect(
            Brush.verticalGradient(
                listOf(Color.White.copy(alpha = skin.gloss * alpha), Color.Transparent),
                startY = bounds.top, endY = bounds.top + bounds.height * 0.55f
            ),
            bounds.topLeft, bounds.size
        )
    }
}

private fun DrawScope.shapeBody(path: Path, bounds: Rect, skin: Skin, alpha: Float, dp: Float, pressedGlow: Boolean = false) {
    // Soft shadow so pieces read over any game.
    if (!skin.outlineOnly) {
        translate(0f, 2.5f * dp) { drawPath(path, Color.Black.copy(alpha = 0.35f * alpha)) }
    }
    drawPath(path, face(skin, bounds.top, bounds.bottom, alpha))
    if (skin.carbon) carbonWeave(path, bounds, alpha, dp)
    gloss(path, bounds, skin, alpha)
    if (pressedGlow) drawPath(path, skin.glow.copy(alpha = 0.35f * alpha))
    drawPath(path, skin.rim.copy(alpha = skin.rim.alpha * alpha), style = Stroke(if (skin.outlineOnly) 2f * dp else 1.2f * dp))
}

private fun DrawScope.drawDpad(r: Rect, skin: Skin, pressed: Int, alpha: Float, dp: Float) {
    val arm = r.width * 0.34f
    val c = r.center
    val half = r.width / 2f
    val rad = arm * 0.22f
    val vertical = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(c.x - arm / 2, c.y - half, c.x + arm / 2, c.y + half), CornerRadius(rad))) }
    val horizontal = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(c.x - half, c.y - arm / 2, c.x + half, c.y + arm / 2), CornerRadius(rad))) }
    val path = Path().apply { op(vertical, horizontal, androidx.compose.ui.graphics.PathOperation.Union) }
    shapeBody(path, r, skin, alpha, dp)
    // Centre dimple
    drawCircle(Color.Black.copy(alpha = 0.18f * alpha), arm * 0.28f, c)
    // Arrows and pressed highlights.
    val dirs = listOf(Psp.UP to Offset(0f, -1f), Psp.DOWN to Offset(0f, 1f), Psp.LEFT to Offset(-1f, 0f), Psp.RIGHT to Offset(1f, 0f))
    for ((bit, d) in dirs) {
        val tip = c + Offset(d.x * half * 0.80f, d.y * half * 0.80f)
        val baseC = c + Offset(d.x * half * 0.56f, d.y * half * 0.56f)
        val on = pressed and bit != 0
        if (on) {
            drawCircle(
                Brush.radialGradient(listOf(skin.glow.copy(alpha = 0.75f * alpha), Color.Transparent), center = c + Offset(d.x * half * 0.62f, d.y * half * 0.62f), radius = arm * 0.9f),
                arm * 0.9f, c + Offset(d.x * half * 0.62f, d.y * half * 0.62f)
            )
        }
        val px = Offset(-d.y, d.x) * (arm * 0.20f)
        val tri = Path().apply {
            moveTo(tip.x, tip.y)
            lineTo(baseC.x + px.x, baseC.y + px.y)
            lineTo(baseC.x - px.x, baseC.y - px.y)
            close()
        }
        drawPath(tri, (if (on) Color.White else skin.label).copy(alpha = (if (on) 1f else 0.75f) * alpha))
    }
}

private fun DrawScope.drawStick(r: Rect, skin: Skin, sx: Float, sy: Float, alpha: Float, dp: Float) {
    val c = r.center
    val baseR = r.width / 2f
    // Well
    drawCircle(Color.Black.copy(alpha = 0.30f * alpha), baseR, c + Offset(0f, 2f * dp))
    drawCircle(
        Brush.radialGradient(listOf(skin.bodyLow.copy(alpha = 0.85f * alpha * skin.bodyLow.alpha), skin.body.copy(alpha = 0.55f * alpha * skin.body.alpha)), c, baseR),
        baseR, c
    )
    drawCircle(skin.rim.copy(alpha = skin.rim.alpha * alpha), baseR, c, style = Stroke(1.2f * dp))
    drawCircle(skin.rim.copy(alpha = 0.35f * alpha), baseR * 0.62f, c, style = Stroke(1f * dp, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f * dp, 5f * dp))))
    // Nub (the PSP's slider-style analogue nub)
    val travel = baseR * 0.42f
    val nc = c + Offset(sx * travel, sy * travel)
    val nubR = baseR * 0.46f
    val moved = sx != 0f || sy != 0f
    if (moved) drawCircle(Brush.radialGradient(listOf(skin.glow.copy(alpha = 0.45f * alpha), Color.Transparent), nc, nubR * 1.8f), nubR * 1.8f, nc)
    drawCircle(Color.Black.copy(alpha = 0.35f * alpha), nubR, nc + Offset(0f, 3f * dp))
    drawCircle(face(skin, nc.y - nubR, nc.y + nubR, alpha), nubR, nc)
    drawCircle(Color.White.copy(alpha = skin.gloss * alpha), nubR * 0.86f, nc - Offset(0f, nubR * 0.18f), style = Stroke(nubR * 0.12f))
    for (k in 1..3) drawCircle(skin.rim.copy(alpha = 0.30f * alpha), nubR * (0.25f * k), nc, style = Stroke(0.8f * dp))
    drawCircle(skin.rim.copy(alpha = skin.rim.alpha * alpha), nubR, nc, style = Stroke(1.2f * dp))
}

private fun DrawScope.drawFace(r: Rect, skin: Skin, pressed: Int, alpha: Float, dp: Float) {
    val btnR = r.width * 0.17f
    for ((bit, c) in faceCentres(r)) {
        val on = pressed and bit != 0
        val rr = if (on) btnR * 0.93f else btnR
        val path = Path().apply { addOval(Rect(c, rr)) }
        val b = Rect(c, rr)
        shapeBody(path, b, skin, alpha, dp, pressedGlow = on)
        if (on) drawCircle(Brush.radialGradient(listOf(skin.glow.copy(alpha = 0.6f * alpha), Color.Transparent), c, btnR * 1.7f), btnR * 1.7f, c)
        val col = when (bit) { Psp.TRIANGLE -> skin.triangle; Psp.CIRCLE -> skin.circle; Psp.CROSS -> skin.cross; else -> skin.square }
            .let { it.copy(alpha = it.alpha * alpha) }
        val s = rr * 0.42f
        val st = Stroke(width = rr * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (bit) {
            Psp.TRIANGLE -> drawPath(Path().apply {
                moveTo(c.x, c.y - s); lineTo(c.x + s * 0.92f, c.y + s * 0.62f); lineTo(c.x - s * 0.92f, c.y + s * 0.62f); close()
            }, col, style = st)
            Psp.CIRCLE -> drawCircle(col, s * 0.85f, c, style = st)
            Psp.CROSS -> {
                drawLine(col, c + Offset(-s * 0.75f, -s * 0.75f), c + Offset(s * 0.75f, s * 0.75f), st.width, StrokeCap.Round)
                drawLine(col, c + Offset(s * 0.75f, -s * 0.75f), c + Offset(-s * 0.75f, s * 0.75f), st.width, StrokeCap.Round)
            }
            else -> drawRoundRect(col, c - Offset(s * 0.72f, s * 0.72f), Size(s * 1.44f, s * 1.44f), CornerRadius(s * 0.12f), style = st)
        }
    }
}

private fun DrawScope.label(text: String, centre: Offset, colour: Color, size: Float, measurer: TextMeasurer) {
    val layout = measurer.measure(text, TextStyle(color = colour, fontSize = (size / density).sp, fontFamily = Outfit, fontWeight = FontWeight(700), letterSpacing = 1.sp))
    drawText(layout, topLeft = centre - Offset(layout.size.width / 2f, layout.size.height / 2f))
}

private fun DrawScope.drawShoulder(r: Rect, skin: Skin, text: String, on: Boolean, alpha: Float, dp: Float, measurer: TextMeasurer, left: Boolean) {
    val rr = r.height * 0.5f
    // Slightly swept shape, like the PSP's shoulder buttons.
    val path = Path().apply {
        val inset = r.height * 0.18f
        if (left) {
            moveTo(r.left + rr, r.top); lineTo(r.right - inset, r.top)
            quadraticTo(r.right, r.top, r.right, r.top + rr); lineTo(r.right - inset * 0.5f, r.bottom - 2)
            lineTo(r.left + rr, r.bottom); quadraticTo(r.left, r.bottom, r.left, r.center.y); quadraticTo(r.left, r.top, r.left + rr, r.top)
        } else {
            moveTo(r.right - rr, r.top); lineTo(r.left + inset, r.top)
            quadraticTo(r.left, r.top, r.left, r.top + rr); lineTo(r.left + inset * 0.5f, r.bottom - 2)
            lineTo(r.right - rr, r.bottom); quadraticTo(r.right, r.bottom, r.right, r.center.y); quadraticTo(r.right, r.top, r.right - rr, r.top)
        }
        close()
    }
    withTransform({ if (on) scale(0.95f, 0.95f, r.center) }) {
        shapeBody(path, r, skin, alpha, dp, pressedGlow = on)
        label(text, r.center, (if (on) Color.White else skin.label).copy(alpha = alpha), r.height * 0.44f, measurer)
    }
}

private fun DrawScope.drawPill(r: Rect, skin: Skin, text: String, on: Boolean, alpha: Float, dp: Float, measurer: TextMeasurer) {
    val path = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(r, CornerRadius(r.height / 2f))) }
    withTransform({ if (on) scale(0.94f, 0.94f, r.center) }) {
        shapeBody(path, r, skin, alpha, dp, pressedGlow = on)
        label(text, r.center, (if (on) Color.White else skin.label).copy(alpha = alpha), r.height * 0.36f, measurer)
    }
}

private fun DrawScope.drawMenu(r: Rect, skin: Skin, alpha: Float, dp: Float) {
    val c = r.center
    val rad = min(r.width, r.height) / 2f
    val path = Path().apply { addOval(Rect(c, rad)) }
    shapeBody(path, r, skin, alpha * 0.9f, dp)
    val col = skin.label.copy(alpha = alpha)
    val lw = rad * 0.10f
    for (k in -1..1) {
        val y = c.y + k * rad * 0.28f
        drawLine(col, Offset(c.x - rad * 0.38f, y), Offset(c.x + rad * 0.38f, y), lw, StrokeCap.Round)
    }
}

private fun DrawScope.drawFast(r: Rect, skin: Skin, alpha: Float, dp: Float, forward: Boolean, on: Boolean) {
    val c = r.center
    val rad = min(r.width, r.height) / 2f
    val path = Path().apply { addOval(Rect(c, rad)) }
    shapeBody(path, r, skin, alpha * 0.9f, dp, pressedGlow = on)
    if (on) drawCircle(Brush.radialGradient(listOf(skin.glow.copy(alpha = 0.6f * alpha), Color.Transparent), c, rad * 1.8f), rad * 1.8f, c)
    val col = (if (on) Color.White else skin.label).copy(alpha = alpha)
    val s = rad * 0.30f
    val dir = if (forward) 1f else -1f
    for (k in 0..1) {
        val x0 = c.x + dir * (-s * 1.05f + k * s)
        drawPath(Path().apply { moveTo(x0, c.y - s); lineTo(x0 + dir * s * 1.1f, c.y); lineTo(x0, c.y + s); close() }, col)
    }
}

/** Small picture of a skin: D-pad and face buttons side by side. */
@Composable
fun SkinPreview(skin: Skin, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    Canvas(modifier) {
        val dp = density.density
        val s = size.height * 0.82f
        val gap = (size.width - s * 2f) / 3f
        drawDpad(Rect(Offset(gap, (size.height - s) / 2f), Size(s, s)), skin, 0, 1f, dp * 0.6f)
        drawFace(Rect(Offset(gap * 2f + s, (size.height - s) / 2f), Size(s, s)), skin, Psp.CROSS, 1f, dp * 0.6f)
    }
}
