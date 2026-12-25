package uk.jj.psppro.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.SendToMobile
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.jj.psppro.BuildConfig
import uk.jj.psppro.data.AppSettings
import uk.jj.psppro.ui.components.Chip
import uk.jj.psppro.ui.components.glass
import uk.jj.psppro.ui.library.MiniWordmark
import uk.jj.psppro.ui.theme.Accents
import uk.jj.psppro.ui.theme.LocalAccent
import uk.jj.psppro.ui.theme.Pal

class SettingsActions(
    val update: (AppSettings) -> Unit,
    val chooseFolder: () -> Unit,
    val rescan: () -> Unit,
    val showLicences: () -> Unit,
    val openController: () -> Unit,
    val openSend: () -> Unit = {},
    /** Turns the lock on (choose a PIN) or off. */
    val setLock: (Boolean) -> Unit = {},
    val changePin: () -> Unit = {},
    val biometricReady: Boolean = false,
    /** Opens a page of PSPPro's website in the browser (PSPPro itself never goes online). */
    val openWeb: (String) -> Unit = {},
)

@Composable
fun SettingsScreen(settings: AppSettings, gameCount: Int, scanning: Boolean, actions: SettingsActions) {
    Column(
        Modifier.fillMaxSize().background(Pal.Void).statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)
    ) {
        Spacer(Modifier.height(14.dp))
        Text("Settings", color = Pal.Text, fontSize = 30.sp, fontWeight = FontWeight(700))
        Spacer(Modifier.height(18.dp))

        Section("Library")
        Group {
            Row(
                icon = Icons.Rounded.Folder,
                title = "Games folder",
                subtitle = if (settings.gamesFolderName.isBlank()) "Not chosen yet" else "${settings.gamesFolderName} · $gameCount game${if (gameCount == 1) "" else "s"}",
                onClick = actions.chooseFolder,
            )
            Divider()
            Row(
                icon = Icons.Rounded.Refresh,
                title = if (scanning) "Looking for games…" else "Look for new games",
                subtitle = "Checks the folder again for games you've added or removed",
                onClick = if (scanning || settings.gamesFolder.isBlank()) null else actions.rescan,
            )
        }

        Section("Controller")
        Group {
            Row(
                icon = Icons.Rounded.SportsEsports,
                title = "On-screen buttons and controllers",
                subtitle = "Skins, size, stick, vibration, layouts and Bluetooth controllers",
                onClick = actions.openController,
            )
        }

        Section("Playing")
        Group {
            Toggle(Icons.Rounded.Bookmark, "Remember where I quit", "Saves the exact moment when you quit a game, so Continue carries on from there.", settings.autoSave) {
                actions.update(settings.copy(autoSave = it))
            }
            Divider()
            Toggle(Icons.Rounded.FastRewind, "Rewind button", "Adds a rewind button to the game screen. Uses a little more memory and battery.", settings.rewind) {
                actions.update(settings.copy(rewind = it))
            }
            Divider()
            Toggle(Icons.Rounded.LibraryMusic, "Game music in the library", "Plays each game's own preview tune quietly when you highlight it. Never on silent or vibrate.", settings.previewMusic) {
                actions.update(settings.copy(previewMusic = it))
            }
        }

        Section("Look")
        Group {
            Column(Modifier.padding(16.dp)) {
                Text("Library style", color = Pal.Text, fontSize = 15.sp, fontWeight = FontWeight(600))
                Spacer(Modifier.height(10.dp))
                androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip("Waves", settings.libraryView == AppSettings.VIEW_WAVES, { actions.update(settings.copy(libraryView = AppSettings.VIEW_WAVES)) }, Icons.Rounded.Waves)
                    Chip("Grid", settings.libraryView == AppSettings.VIEW_GRID, { actions.update(settings.copy(libraryView = AppSettings.VIEW_GRID)) }, Icons.Rounded.GridView)
                }
                Spacer(Modifier.height(18.dp))
                Text("Colour", color = Pal.Text, fontSize = 15.sp, fontWeight = FontWeight(600))
                Spacer(Modifier.height(4.dp))
                Text(Accents[settings.accent.coerceIn(0, Accents.lastIndex)].name, color = Pal.Muted, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(Accents) { i, a ->
                        val sel = i == settings.accent
                        Box(
                            Modifier.size(40.dp).clip(CircleShape)
                                .background(Brush.linearGradient(listOf(a.glow, a.main, a.deep)))
                                .border(if (sel) 2.dp else 1.dp, if (sel) Color.White else Pal.Hairline, CircleShape)
                                .clickable { actions.update(settings.copy(accent = i)) },
                            contentAlignment = Alignment.Center
                        ) { if (sel) Icon(Icons.Rounded.Check, a.name, tint = Color.White, modifier = Modifier.size(20.dp)) }
                    }
                }
            }
            Divider()
            Toggle(Icons.Rounded.Animation, "Moving background", "Slow ribbons of light behind the library. Turn off to save a little battery.", settings.animatedBackground) {
                actions.update(settings.copy(animatedBackground = it))
            }
            Divider()
            Toggle(Icons.Rounded.MusicNote, "Opening sound", "A soft chime when PSPPro opens. Never plays when the phone is on silent or vibrate.", settings.openingSound) {
                actions.update(settings.copy(openingSound = it))
            }
        }

        Section("Privacy and lock")
        Group {
            Toggle(Icons.Rounded.Lock, "App lock", if (settings.lockOn) "PSPPro asks for your PIN when it opens and when you come back to it." else "Ask for a PIN (or your fingerprint) to open PSPPro.", settings.lockOn) {
                actions.setLock(it)
            }
            if (settings.lockOn) {
                if (actions.biometricReady) {
                    Divider()
                    Toggle(Icons.Rounded.Fingerprint, "Fingerprint or face", "Unlock with the phone's own fingerprint or face unlock instead of typing the PIN.", settings.lockFingerprint) {
                        actions.update(settings.copy(lockFingerprint = it))
                    }
                }
                Divider()
                Column(Modifier.padding(start = 56.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)) {
                    Text("Lock again after", color = Pal.Text, fontSize = 15.sp, fontWeight = FontWeight(600))
                    Spacer(Modifier.height(10.dp))
                    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0 to "Straight away", 60 to "1 minute", 300 to "5 minutes").forEach { (secs, label) ->
                            Chip(label, settings.lockAfterSecs == secs, { actions.update(settings.copy(lockAfterSecs = secs)) })
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Away from PSPPro for longer than this, and it locks.", color = Pal.Muted, fontSize = 12.sp)
                }
                Divider()
                Row(Icons.Rounded.Password, "Change PIN", "Choose a new PIN", actions.changePin)
            }
            Divider()
            Row(
                icon = Icons.Rounded.Shield,
                title = "No internet",
                subtitle = "No adverts, accounts, tracking or update checks. PSPPro only ever talks to other phones on the same Wi-Fi or hotspot, for two-phone games and sending the app. The game engine is blocked from reaching the internet.",
                onClick = null,
            )
        }

        Section("Share")
        Group {
            Row(Icons.Rounded.SendToMobile, "Send PSPPro to a friend", "Quick Share, Bluetooth, or a code they scan — no internet needed", actions.openSend)
        }

        Section("About")
        Group {
            Column(Modifier.padding(16.dp)) {
                MiniWordmark()
                Spacer(Modifier.height(6.dp))
                Text("Version ${BuildConfig.VERSION_NAME}", color = Pal.Muted, fontSize = 13.sp)
            }
            Divider()
            Row(Icons.Rounded.SystemUpdate, "Check for a newer version", "Opens the releases page in your browser. PSPPro itself never goes online to check.", { actions.openWeb("releases.html") })
            Divider()
            Row(Icons.Rounded.Public, "Website", "customgpter.github.io/psppro", { actions.openWeb("") })
            Divider()
            Row(Icons.Rounded.Apps, "More free apps", "The same developer's other free, private apps", { actions.openWeb("more-apps.html") })
            Divider()
            Row(Icons.Rounded.Info, "Licences", "Free software (GPL 3.0 or later), built on the PPSSPP engine", actions.showLicences)
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
internal fun Section(title: String) {
    Text(
        title.uppercase(), color = LocalAccent.current.glow, fontSize = 12.sp, fontWeight = FontWeight(700), letterSpacing = 1.5.sp,
        modifier = Modifier.padding(start = 6.dp, top = 18.dp, bottom = 8.dp)
    )
}

@Composable
internal fun Group(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp))) { content() }
}

@Composable
internal fun Divider() = Box(Modifier.fillMaxWidth().padding(start = 56.dp).height(1.dp).background(Pal.Hairline))

@Composable
internal fun Row(icon: ImageVector, title: String, subtitle: String, onClick: (() -> Unit)?) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = LocalAccent.current.glow, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Pal.Text, fontSize = 15.sp, fontWeight = FontWeight(600))
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = Pal.Muted, fontSize = 13.sp, lineHeight = 18.sp)
        }
        if (onClick != null) Icon(Icons.Rounded.ChevronRight, null, tint = Pal.Faint)
    }
}

@Composable
internal fun Toggle(icon: ImageVector, title: String, subtitle: String, value: Boolean, onChange: (Boolean) -> Unit) {
    val accent = LocalAccent.current
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = accent.glow, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Pal.Text, fontSize = 15.sp, fontWeight = FontWeight(600))
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = Pal.Muted, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            value, onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = accent.main, checkedThumbColor = Color.White, uncheckedTrackColor = Color(0x22FFFFFF), uncheckedThumbColor = Pal.Muted, uncheckedBorderColor = Color.Transparent)
        )
    }
}
