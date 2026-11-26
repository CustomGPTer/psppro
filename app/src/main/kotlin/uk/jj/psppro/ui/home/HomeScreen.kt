package uk.jj.psppro.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import uk.jj.psppro.ui.theme.LocalAccent
import uk.jj.psppro.ui.theme.Pal

class Tab(val label: String, val icon: ImageVector, val selectedIcon: ImageVector, val content: @Composable () -> Unit)

fun libraryTab(content: @Composable () -> Unit) = Tab("Library", Icons.Outlined.SportsEsports, Icons.Rounded.SportsEsports, content)
fun togetherTab(content: @Composable () -> Unit) = Tab("Together", Icons.Outlined.Groups, Icons.Rounded.Groups, content)
fun savesTab(content: @Composable () -> Unit) = Tab("Saves", Icons.Outlined.Save, Icons.Rounded.Save, content)
fun settingsTab(content: @Composable () -> Unit) = Tab("Settings", Icons.Outlined.Settings, Icons.Rounded.Settings, content)

/** Main screen: tabs with a full-width bar docked flat to the bottom edge. */
@Composable
fun HomeScreen(tabs: List<Tab>, start: Int = 0) {
    var current by rememberSaveable { mutableIntStateOf(start) }
    val accent = LocalAccent.current
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            AnimatedContent(
                current,
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
                label = "tab"
            ) { i -> tabs[i.coerceIn(0, tabs.lastIndex)].content() }
        }
        NavigationBar(containerColor = Pal.Bar, tonalElevation = 0.dp) {
            tabs.forEachIndexed { i, t ->
                val sel = i == current
                NavigationBarItem(
                    selected = sel,
                    onClick = { current = i },
                    icon = { Icon(if (sel) t.selectedIcon else t.icon, null) },
                    label = { Text(t.label, fontWeight = if (sel) FontWeight(700) else FontWeight(500)) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Pal.Text,
                        selectedTextColor = Pal.Text,
                        indicatorColor = accent.main.copy(alpha = 0.32f),
                        unselectedIconColor = Pal.Muted,
                        unselectedTextColor = Pal.Muted,
                    )
                )
            }
        }
    }
}
