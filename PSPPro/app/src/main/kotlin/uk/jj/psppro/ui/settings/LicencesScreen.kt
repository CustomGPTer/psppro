package uk.jj.psppro.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.jj.psppro.ui.components.GlassButton
import uk.jj.psppro.ui.theme.Pal

@Composable
fun LicencesScreen(onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val text = remember {
        try { context.assets.open("psppro/LICENCES.txt").bufferedReader().readText() } catch (_: Exception) { "" }
    }
    Column(Modifier.fillMaxSize().background(Pal.Void).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassButton(null, Icons.AutoMirrored.Rounded.ArrowBack, onClose, height = 44.dp, contentDescription = "Back")
            Spacer(Modifier.width(12.dp))
            Text("Licences", color = Pal.Text, fontSize = 22.sp, fontWeight = FontWeight(700))
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text(text, color = Pal.Muted, fontSize = 13.sp, lineHeight = 19.sp)
            Spacer(Modifier.height(24.dp))
        }
    }
}
