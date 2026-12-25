package uk.jj.psppro.ui.together

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.SendToMobile
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.jj.psppro.data.AppSettings
import uk.jj.psppro.data.PlayerName
import uk.jj.psppro.ui.components.pressScale
import uk.jj.psppro.ui.settings.Divider
import uk.jj.psppro.ui.settings.Group
import uk.jj.psppro.ui.settings.Row as SettingsRow
import uk.jj.psppro.ui.settings.Section
import uk.jj.psppro.ui.theme.LocalAccent
import uk.jj.psppro.ui.theme.Pal

class TogetherActions(
    val host: () -> Unit,
    val join: () -> Unit,
    val send: () -> Unit,
    val setName: (String) -> Unit,
)

/** The "Together" tab: host a game, join a friend's, or send PSPPro to a friend. */
@Composable
fun TogetherScreen(settings: AppSettings, gameCount: Int, actions: TogetherActions) {
    var editName by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().background(Pal.Void).statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)
    ) {
        Spacer(Modifier.height(14.dp))
        Text("Together", color = Pal.Text, fontSize = 30.sp, fontWeight = FontWeight(700))
        Text("Two phones, one game. No internet needed.", color = Pal.Muted, fontSize = 14.sp)
        Spacer(Modifier.height(10.dp))
        LinkIllustration(Modifier.fillMaxWidth().height(150.dp))
        Spacer(Modifier.height(6.dp))

        BigCard(
            Icons.Rounded.WifiTethering, "Host a game",
            if (gameCount == 0) "Add your games first, in the Library tab" else "Your phone starts the game and shows a code for your friend",
            primary = true, onClick = if (gameCount == 0) null else actions.host,
        )
        Spacer(Modifier.height(12.dp))
        BigCard(Icons.Rounded.QrCodeScanner, "Join a friend", "Scan the code on their phone to join their game", primary = false, onClick = actions.join)

        Section("You")
        Group {
            SettingsRow(Icons.Rounded.Badge, "Your name in games", "${settings.nickname} · what the other player sees", onClick = { editName = true })
        }

        Section("Share")
        Group {
            SettingsRow(Icons.Rounded.SendToMobile, "Send PSPPro to a friend", "Straight from your phone by Quick Share, Bluetooth or a code they scan", actions.send)
        }

        Section("How it works")
        Group {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Step(1, "Both phones need PSPPro and the same game.")
                Step(2, "One phone hosts. PSPPro can make a private hotspot, so no Wi-Fi or internet is needed, even on a plane.")
                Step(3, "The other phone scans the host's code and joins.")
                Step(4, "In the game, both choose its multiplayer or Ad Hoc mode.")
            }
        }
        Spacer(Modifier.height(28.dp))
    }
    if (editName) NameDialog(settings.playerName.ifBlank { settings.nickname }, { actions.setName(it); editName = false }, { editName = false })
}

@Composable
private fun Step(n: Int, text: String) {
    val accent = LocalAccent.current
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(accent.main.copy(alpha = 0.25f)).border(1.dp, accent.glow.copy(alpha = 0.5f), CircleShape), contentAlignment = Alignment.Center) {
            Text("$n", color = Pal.Text, fontSize = 13.sp, fontWeight = FontWeight(700))
        }
        Spacer(Modifier.width(12.dp))
        Text(text, color = Pal.Text, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
internal fun BigCard(icon: ImageVector, title: String, subtitle: String, primary: Boolean, onClick: (() -> Unit)?) {
    val accent = LocalAccent.current
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier.fillMaxWidth()
            .pressScale(interaction, 0.98f)
            .clip(shape)
            .background(
                if (primary) Brush.linearGradient(listOf(accent.main.copy(alpha = 0.55f), accent.deep.copy(alpha = 0.9f)))
                else Brush.linearGradient(listOf(Color(0x1FFFFFFF), Color(0x0AFFFFFF)))
            )
            .border(1.dp, if (primary) accent.glow.copy(alpha = 0.45f) else Pal.Hairline, shape)
            .then(if (onClick != null) Modifier.clickable(interaction, null, onClick = onClick) else Modifier)
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(if (primary) Color(0x33FFFFFF) else accent.main.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = if (primary) Color.White else accent.glow, modifier = Modifier.size(28.dp)) }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight(700))
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = if (primary) Color(0xD9FFFFFF) else Pal.Muted, fontSize = 13.sp, lineHeight = 18.sp)
        }
        if (onClick != null) Icon(Icons.Rounded.ChevronRight, null, tint = if (primary) Color.White else Pal.Faint)
    }
}

/** Two phones with light pulsing between them. */
@Composable
internal fun LinkIllustration(modifier: Modifier) {
    val accent = LocalAccent.current
    val t = rememberInfiniteTransition(label = "link")
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "p")
    val glow by t.animateFloat(0.55f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "g")
    Canvas(modifier) {
        val h = size.height
        val pw = h * 0.42f
        val ph = h * 0.78f
        val cy = h / 2
        val left = Offset(size.width * 0.24f, cy)
        val right = Offset(size.width * 0.76f, cy)
        fun phone(c: Offset) {
            val tl = Offset(c.x - pw / 2, c.y - ph / 2)
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF16213F), Color(0xFF0A1022)), startY = tl.y, endY = tl.y + ph), tl, Size(pw, ph), CornerRadius(pw * 0.18f))
            drawRoundRect(accent.glow.copy(alpha = 0.55f * glow), tl, Size(pw, ph), CornerRadius(pw * 0.18f), style = Stroke(1.5.dp.toPx()))
            // Little game screen.
            val sTl = Offset(tl.x + pw * 0.12f, tl.y + ph * 0.14f)
            drawRoundRect(Brush.linearGradient(listOf(accent.main, accent.deep), sTl, Offset(sTl.x + pw * 0.76f, sTl.y + ph * 0.3f)), sTl, Size(pw * 0.76f, ph * 0.3f), CornerRadius(6f))
            drawCircle(Color(0x55FFFFFF), pw * 0.09f, Offset(c.x - pw * 0.18f, c.y + ph * 0.22f))
            drawCircle(Color(0x55FFFFFF), pw * 0.06f, Offset(c.x + pw * 0.2f, c.y + ph * 0.16f))
            drawCircle(Color(0x55FFFFFF), pw * 0.06f, Offset(c.x + pw * 0.2f, c.y + ph * 0.3f))
        }
        // Arcs travelling from one phone to the other.
        val span = right.x - left.x - pw
        for (i in 0 until 3) {
            val f = (p + i / 3f) % 1f
            val x = left.x + pw / 2 + span * f
            val a = (1f - kotlin.math.abs(f - 0.5f) * 2f).coerceIn(0f, 1f)
            val r = h * (0.12f + 0.08f * a)
            drawArc(accent.glow.copy(alpha = 0.85f * a), -40f, 80f, false, Offset(x - r, cy - r), Size(r * 2, r * 2), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        }
        drawLine(Brush.horizontalGradient(listOf(Color.Transparent, accent.glow.copy(alpha = 0.3f), Color.Transparent), left.x, right.x), Offset(left.x + pw / 2, cy), Offset(right.x - pw / 2, cy), 1.dp.toPx())
        phone(left); phone(right)
    }
}

@Composable
private fun NameDialog(initial: String, onSave: (String) -> Unit, onCancel: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val clean = PlayerName.clean(text)
    val accent = LocalAccent.current
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = Pal.Deep,
        title = { Text("Your name in games") },
        text = {
            Column {
                Text("3 to 16 letters or numbers. Other players see this in the game.", color = Pal.Muted, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    text, { text = it.take(16) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accent.glow, unfocusedBorderColor = Pal.Hairline, focusedTextColor = Pal.Text, unfocusedTextColor = Pal.Text, cursorColor = accent.glow),
                    isError = text.isNotBlank() && clean.isEmpty(),
                )
            }
        },
        confirmButton = { TextButton({ onSave(clean) }, enabled = clean.isNotEmpty()) { Text("Save") } },
        dismissButton = { TextButton(onCancel) { Text("Cancel") } },
    )
}
