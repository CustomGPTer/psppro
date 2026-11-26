package uk.jj.psppro.ui.lock

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uk.jj.psppro.lock.AppLock
import uk.jj.psppro.ui.components.GlassButton
import uk.jj.psppro.ui.components.pressScale
import uk.jj.psppro.ui.library.MiniWordmark
import uk.jj.psppro.ui.theme.LocalAccent
import uk.jj.psppro.ui.theme.Pal

/** What the lock screens need from their activity. */
class LockActions(
    val check: (String) -> AppLock.Check,
    val waitSeconds: () -> Int,
    val pinLength: Int,
    val biometric: (() -> Unit)?,
    val unlocked: () -> Unit,
)

/** The full-screen lock shown when PSPPro opens or comes back after being away. */
@Composable
fun LockScreen(actions: LockActions) {
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var wait by remember { mutableIntStateOf(actions.waitSeconds()) }
    var checking by remember { mutableStateOf(false) }
    val shake = remember { Animatable(0f) }
    BackHandler { /* stays locked */ }
    LaunchedEffect(Unit) { actions.biometric?.invoke() }
    LaunchedEffect(wait) { if (wait > 0) { delay(1000); wait = actions.waitSeconds() } }

    fun submit(p: String) {
        if (checking || p.length < AppLock.MIN_PIN) return
        checking = true
        scope.launch {
            val r = withContext(Dispatchers.Default) { actions.check(p) }
            checking = false
            when (r) {
                AppLock.Check.Ok -> actions.unlocked()
                is AppLock.Check.Wrong -> {
                    message = if (r.triesLeft <= 2) "Wrong PIN · ${r.triesLeft} ${if (r.triesLeft == 1) "try" else "tries"} before a wait" else "Wrong PIN"
                    pin = ""
                    shake.animateTo(0f, keyframes { durationMillis = 420; -18f at 60; 16f at 130; -12f at 200; 8f at 270; -4f at 340 })
                }
                is AppLock.Check.Wait -> { pin = ""; message = null; wait = r.seconds }
            }
        }
    }

    LockFrame(top = {
        LockHeader(Icons.Rounded.Lock, "PSPPro is locked", when {
            wait > 0 -> "Too many wrong PINs. Try again in ${formatWait(wait)}."
            message != null -> message!!
            else -> "Enter your PIN"
        }, warn = wait > 0 || message != null)
        Spacer(Modifier.height(22.dp))
        Dots(pin.length, actions.pinLength.takeIf { it > 0 } ?: maxOf(pin.length, AppLock.MIN_PIN), Modifier.graphicsLayer { translationX = shake.value.dp.toPx() })
    }) { key ->
        PinPad(
            key = key,
            enabled = wait == 0 && !checking,
            onDigit = { d ->
                if (pin.length < AppLock.MAX_PIN) {
                    pin += d; message = null
                    if (actions.pinLength > 0 && pin.length == actions.pinLength) submit(pin)
                }
            },
            onBack = { pin = pin.dropLast(1) },
            leftKey = if (actions.biometric != null) ({ actions.biometric.invoke() }) else if (actions.pinLength == 0) ({ submit(pin) }) else null,
            leftIcon = if (actions.biometric != null) Icons.Rounded.Fingerprint else null,
        )
    }
}

/** Two steps: choose a PIN, then type it again. */
@Composable
fun PinSetupScreen(onDone: (String) -> Unit, onCancel: () -> Unit) {
    var first by remember { mutableStateOf<String?>(null) }
    var pin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    BackHandler { if (first != null) { first = null; pin = ""; message = null } else onCancel() }

    LockFrame(onClose = onCancel, top = {
        LockHeader(
            Icons.Rounded.Lock,
            if (first == null) "Choose a PIN" else "Type it again",
            message ?: if (first == null) "${AppLock.MIN_PIN} to ${AppLock.MAX_PIN} numbers. You'll need it to open PSPPro." else "Just to be sure",
            warn = message != null,
        )
        Spacer(Modifier.height(22.dp))
        Dots(pin.length, first?.length ?: maxOf(pin.length, AppLock.MIN_PIN), Modifier.graphicsLayer { translationX = shake.value.dp.toPx() })
    }) { key ->
        PinPad(
            key = key,
            enabled = true,
            onDigit = { d ->
                if (pin.length < AppLock.MAX_PIN) {
                    pin += d; message = null
                    val f = first
                    if (f != null && pin.length == f.length) {
                        if (pin == f) onDone(pin) else scope.launch {
                            message = "Those didn't match. Start again."
                            first = null; pin = ""
                            shake.animateTo(0f, keyframes { durationMillis = 420; -18f at 60; 16f at 130; -12f at 200; 8f at 270; -4f at 340 })
                        }
                    }
                }
            },
            onBack = { pin = pin.dropLast(1) },
            leftKey = if (first == null && pin.length >= AppLock.MIN_PIN) ({ first = pin; pin = "" }) else null,
            leftLabel = "Next",
        )
    }
}

fun formatWait(secs: Int) = if (secs >= 60) "${(secs + 59) / 60} min" else "$secs s"

@Composable
private fun LockFrame(onClose: (() -> Unit)? = null, top: @Composable () -> Unit, pad: @Composable (Dp) -> Unit) {
    val accent = LocalAccent.current
    val t = rememberInfiniteTransition(label = "lock")
    val drift by t.animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Reverse), label = "d")
    Box(
        Modifier.fillMaxSize().background(Pal.Void)
            .clickable(remember { MutableInteractionSource() }, null) { }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c1 = Offset(size.width * (0.2f + 0.6f * drift), size.height * 0.18f)
            val c2 = Offset(size.width * (0.8f - 0.5f * drift), size.height * 0.95f)
            val r = maxOf(size.width, size.height) * 0.7f
            drawCircle(Brush.radialGradient(listOf(accent.main.copy(alpha = 0.32f), Color.Transparent), center = c1, radius = r), radius = r, center = c1)
            drawCircle(Brush.radialGradient(listOf(Pal.Violet.copy(alpha = 0.16f), Color.Transparent), center = c2, radius = r), radius = r, center = c2)
        }
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
            val wide = maxWidth > maxHeight && maxHeight < 560.dp
            val tall = maxHeight > 640.dp
            if (wide) {
                // Landscape (the game screen): words on the left, keys on the right.
                val key = minOf(68.dp, (maxHeight - 32.dp - 36.dp) / 4)
                Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.widthIn(max = 320.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        MiniWordmark(); Spacer(Modifier.height(18.dp)); top()
                    }
                    Spacer(Modifier.width(48.dp))
                    pad(key)
                }
            } else {
                val key = minOf(76.dp, (minOf(maxWidth, 380.dp) - 48.dp - 40.dp) / 3, (maxHeight - 330.dp) / 4)
                Column(
                    Modifier.widthIn(max = 380.dp).padding(horizontal = 24.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (tall) { MiniWordmark(); Spacer(Modifier.height(28.dp)) }
                    top()
                    Spacer(Modifier.height(30.dp))
                    pad(key)
                }
            }
            if (onClose != null) {
                GlassButton(null, Icons.AutoMirrored.Rounded.ArrowBack, onClose, Modifier.align(Alignment.TopStart).padding(14.dp), height = 44.dp, contentDescription = "Back")
            }
        }
    }
}

@Composable
private fun LockHeader(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, warn: Boolean) {
    val accent = LocalAccent.current
    Box(
        Modifier.size(58.dp).clip(CircleShape)
            .background(Brush.linearGradient(listOf(accent.main.copy(alpha = 0.5f), accent.deep)))
            .border(1.dp, Color(0x40FFFFFF), CircleShape),
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(26.dp)) }
    Spacer(Modifier.height(16.dp))
    Text(title, color = Pal.Text, fontSize = 22.sp, fontWeight = FontWeight(700))
    Spacer(Modifier.height(6.dp))
    Text(subtitle, color = if (warn) Pal.Danger else Pal.Muted, fontSize = 14.sp, textAlign = TextAlign.Center, lineHeight = 20.sp)
}

@Composable
private fun Dots(filled: Int, total: Int, modifier: Modifier) {
    val accent = LocalAccent.current
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(total.coerceIn(AppLock.MIN_PIN, AppLock.MAX_PIN)) { i ->
            val on = i < filled
            val s by animateFloatAsState(if (on) 1f else 0.0f, spring(dampingRatio = 0.45f, stiffness = 600f), label = "dot")
            Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(14.dp).clip(CircleShape).border(1.5.dp, if (on) accent.glow else Color(0x55FFFFFF), CircleShape))
                Box(Modifier.size(14.dp).graphicsLayer { scaleX = s; scaleY = s }.clip(CircleShape).background(Brush.linearGradient(listOf(accent.glow, accent.main))))
            }
        }
    }
}

@Composable
private fun PinPad(
    key: Dp,
    enabled: Boolean,
    onDigit: (Char) -> Unit,
    onBack: () -> Unit,
    leftKey: (() -> Unit)?,
    leftIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    leftLabel: String? = null,
) {
    run {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.graphicsLayer { alpha = if (enabled) 1f else 0.35f }) {
            listOf("123", "456", "789").forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    row.forEach { d -> Key(key, enabled, { onDigit(d) }) { Text(d.toString(), color = Pal.Text, fontSize = 28.sp, fontWeight = FontWeight(500)) } }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                if (leftKey != null) Key(key, enabled, leftKey, plain = leftIcon == null) {
                    if (leftIcon != null) Icon(leftIcon, "Use fingerprint", tint = LocalAccent.current.glow, modifier = Modifier.size(30.dp))
                    else Text(leftLabel ?: "OK", color = LocalAccent.current.glow, fontSize = 17.sp, fontWeight = FontWeight(700))
                } else Spacer(Modifier.size(key))
                Key(key, enabled, { onDigit('0') }) { Text("0", color = Pal.Text, fontSize = 28.sp, fontWeight = FontWeight(500)) }
                Key(key, enabled, onBack, plain = true) { Icon(Icons.AutoMirrored.Rounded.Backspace, "Delete", tint = Pal.Muted, modifier = Modifier.size(26.dp)) }
            }
        }
    }
}

@Composable
private fun Key(size: Dp, enabled: Boolean, onClick: () -> Unit, plain: Boolean = false, content: @Composable () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier.size(size)
            .pressScale(interaction, 0.9f)
            .clip(CircleShape)
            .then(if (plain) Modifier else Modifier.background(Brush.verticalGradient(listOf(Color(0x1FFFFFFF), Color(0x0DFFFFFF)))).border(1.dp, Color(0x26FFFFFF), CircleShape))
            .clickable(interaction, null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { content() }
}
