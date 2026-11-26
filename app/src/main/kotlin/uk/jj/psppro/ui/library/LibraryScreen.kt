package uk.jj.psppro.ui.library

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import uk.jj.psppro.data.AppSettings
import uk.jj.psppro.data.Game
import uk.jj.psppro.data.LibraryState
import uk.jj.psppro.data.formatWhen
import uk.jj.psppro.ui.components.Chip
import uk.jj.psppro.ui.components.GlassButton
import uk.jj.psppro.ui.components.PrimaryButton
import uk.jj.psppro.ui.components.WaveBackground
import uk.jj.psppro.ui.components.glass
import uk.jj.psppro.ui.components.pressScale
import uk.jj.psppro.ui.theme.LocalAccent
import uk.jj.psppro.ui.theme.Outfit
import uk.jj.psppro.ui.theme.Pal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LibraryActions(
    val play: (Game) -> Unit,
    val resume: (Game) -> Unit = play,
    val openSettings: (Game) -> Unit = {},
    val toggleFavourite: (Game) -> Unit,
    val showDetails: (Game) -> Unit,
    val chooseFolder: () -> Unit,
    val setView: (String) -> Unit,
    val playWithFriend: ((Game) -> Unit)? = null,
)

enum class Shelf(val label: String) { ALL("All games"), FAVOURITES("Favourites"), RECENT("Recently played") }

@Composable
fun LibraryScreen(state: LibraryState, settings: AppSettings, actions: LibraryActions, places: Map<String, Long> = emptyMap()) {
    val accent = LocalAccent.current
    var shelf by rememberSaveable { mutableStateOf(Shelf.ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }

    val shown = remember(state.games, shelf, query) {
        val base = when (shelf) {
            Shelf.ALL -> state.games
            Shelf.FAVOURITES -> state.games.filter { it.favourite }
            Shelf.RECENT -> state.games.filter { it.lastPlayed > 0 }.sortedByDescending { it.lastPlayed }
        }
        val q = query.trim()
        if (q.isEmpty()) base else base.filter {
            it.displayTitle.contains(q, true) || it.discId.contains(q, true) || it.fileName.contains(q, true)
        }
    }
    val lastPlayed = remember(state.games) { state.games.filter { it.lastPlayed > 0 }.maxByOrNull { it.lastPlayed } }

    var focused by remember { mutableStateOf<Game?>(null) }
    Box(Modifier.fillMaxSize()) {
        WaveBackground(accent, animate = settings.animatedBackground)
        val art = focused?.let { f -> shown.firstOrNull { it.key == f.key } }
        if (settings.libraryView == AppSettings.VIEW_WAVES && art != null) BackgroundArt(art, settings.animatedBackground)
        val context = androidx.compose.ui.platform.LocalContext.current
        val musicGame = if (settings.previewMusic && settings.libraryView == AppSettings.VIEW_WAVES) art else null
        LaunchedEffect(musicGame?.key) { PreviewMusic.play(context, musicGame) }
        androidx.compose.runtime.DisposableEffect(Unit) { onDispose { PreviewMusic.stop() } }
        val resumeOrPlay: (Game) -> Unit = { g -> if (places.containsKey(g.key)) actions.resume(g) else actions.play(g) }
        val noFolder = settings.gamesFolder.isBlank()
        when {
            noFolder -> EmptyLibrary(onChoose = actions.chooseFolder, folderMissing = false)
            state.folderMissing && state.games.isEmpty() -> EmptyLibrary(onChoose = actions.chooseFolder, folderMissing = true)
            state.loaded && state.games.isEmpty() && !state.scanning -> NoGamesFound(settings.gamesFolderName, state.notPsp, actions.chooseFolder)
            else -> Column(Modifier.fillMaxSize()) {
                TopBar(
                    view = settings.libraryView,
                    searching = searching,
                    query = query,
                    onQuery = { query = it },
                    onSearch = { searching = !searching; if (!searching) query = "" },
                    onView = { actions.setView(if (settings.libraryView == AppSettings.VIEW_WAVES) AppSettings.VIEW_GRID else AppSettings.VIEW_WAVES) },
                )
                ShelfRow(shelf, state) { shelf = it }
                ScanBar(state)
                Crossfade(settings.libraryView, modifier = Modifier.weight(1f), animationSpec = tween(350), label = "view") { view ->
                    if (shown.isEmpty()) {
                        EmptyShelf(shelf, query)
                    } else if (view == AppSettings.VIEW_GRID) {
                        GridLibrary(shown, if (shelf == Shelf.ALL && query.isBlank()) lastPlayed else null, actions, resumeOrPlay)
                    } else {
                        WavesLibrary(shown, if (shelf == Shelf.ALL && query.isBlank()) lastPlayed else null, actions, resumeOrPlay) { focused = it }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBar(
    view: String,
    searching: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    onSearch: () -> Unit,
    onView: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AnimatedContent(searching, label = "search", modifier = Modifier.weight(1f)) { s ->
            if (s) {
                val fr = remember { FocusRequester() }
                LaunchedEffect(Unit) { fr.requestFocus() }
                Row(
                    Modifier.fillMaxWidth().height(44.dp).glass(RoundedCornerShape(50)).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Search, null, tint = Pal.Muted, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text("Search your games", color = Pal.Faint, fontSize = 15.sp)
                        BasicTextField(
                            query, onQuery,
                            singleLine = true,
                            textStyle = TextStyle(color = Pal.Text, fontSize = 15.sp, fontFamily = Outfit),
                            cursorBrush = SolidColor(LocalAccent.current.glow),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            modifier = Modifier.fillMaxWidth().focusRequester(fr)
                        )
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MiniWordmark()
                    Spacer(Modifier.weight(1f))
                    Clock()
                }
            }
        }
        Spacer(Modifier.width(6.dp))
        GlassButton(null, if (searching) Icons.Rounded.Close else Icons.Rounded.Search, onSearch, height = 44.dp, contentDescription = "Search")
        Spacer(Modifier.width(6.dp))
        GlassButton(
            null, if (view == AppSettings.VIEW_WAVES) Icons.Rounded.GridView else Icons.Rounded.Waves, onView, height = 44.dp,
            contentDescription = if (view == AppSettings.VIEW_WAVES) "Show as grid" else "Show as waves"
        )
    }
}

@Composable
fun MiniWordmark() {
    val accent = LocalAccent.current
    Row(verticalAlignment = Alignment.Bottom) {
        Text("PSP", color = Pal.Text, fontFamily = Outfit, fontWeight = FontWeight(300), fontSize = 22.sp, letterSpacing = 3.sp)
        Text(
            "Pro",
            style = TextStyle(brush = androidx.compose.ui.graphics.Brush.linearGradient(listOf(accent.glow, accent.main, Pal.Violet))),
            fontFamily = Outfit, fontWeight = FontWeight(800), fontSize = 22.sp
        )
    }
}

@Composable
private fun Clock() {
    val now by produceState(System.currentTimeMillis()) {
        while (true) { value = System.currentTimeMillis(); delay(15_000) }
    }
    Column(horizontalAlignment = Alignment.End) {
        Text(SimpleDateFormat("HH:mm", Locale.UK).format(Date(now)), color = Pal.Text, fontWeight = FontWeight(600), fontSize = 16.sp)
        Text(SimpleDateFormat("EEE d MMM", Locale.UK).format(Date(now)), color = Pal.Muted, fontSize = 11.sp)
    }
}

@Composable
private fun ShelfRow(shelf: Shelf, state: LibraryState, onShelf: (Shelf) -> Unit) {
    LazyRow(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
    ) {
        item { Chip("${Shelf.ALL.label} · ${state.games.size}", shelf == Shelf.ALL, { onShelf(Shelf.ALL) }, Icons.Rounded.SportsEsports) }
        item { Chip(Shelf.FAVOURITES.label, shelf == Shelf.FAVOURITES, { onShelf(Shelf.FAVOURITES) }, Icons.Rounded.Favorite) }
        item { Chip(Shelf.RECENT.label, shelf == Shelf.RECENT, { onShelf(Shelf.RECENT) }, Icons.Rounded.History) }
    }
}

@Composable
private fun ScanBar(state: LibraryState) {
    AnimatedVisibility(state.scanning, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        val p = state.progress
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)) {
            Text(
                if (p == null) "Looking for games…" else "Reading ${p.done + 1} of ${p.total} · ${p.current}",
                color = Pal.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            val accent = LocalAccent.current
            if (p == null || p.total == 0) {
                LinearProgressIndicator(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)), color = accent.glow, trackColor = Color(0x22FFFFFF))
            } else {
                LinearProgressIndicator(
                    progress = { (p.done + 1f) / p.total },
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
                    color = accent.glow, trackColor = Color(0x22FFFFFF), drawStopIndicator = {}
                )
            }
        }
    }
}

@Composable
private fun EmptyShelf(shelf: Shelf, query: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                when (shelf) { Shelf.FAVOURITES -> Icons.Rounded.Favorite; Shelf.RECENT -> Icons.Rounded.History; else -> Icons.Rounded.Search },
                null, tint = Pal.Muted, modifier = Modifier.size(40.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                when {
                    query.isNotBlank() -> "No games match “$query”"
                    shelf == Shelf.FAVOURITES -> "No favourites yet"
                    else -> "Nothing played yet"
                },
                color = Pal.Text, fontSize = 18.sp, fontWeight = FontWeight(600)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                when {
                    query.isNotBlank() -> "Try part of the title or the disc ID."
                    shelf == Shelf.FAVOURITES -> "Tap the heart on any game to keep it here."
                    else -> "Games you play will show here, newest first."
                },
                color = Pal.Muted, fontSize = 14.sp
            )
        }
    }
}

/** First run: invite the user to pick their games folder. */
@Composable
fun EmptyLibrary(onChoose: () -> Unit, folderMissing: Boolean) {
    Box(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.fillMaxWidth().glass(RoundedCornerShape(28.dp), strong = true).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MiniWordmark()
            Spacer(Modifier.height(20.dp))
            Text(
                if (folderMissing) "Your games folder can't be reached" else "Add your games",
                color = Pal.Text, fontSize = 24.sp, fontWeight = FontWeight(700)
            )
            Spacer(Modifier.height(10.dp))
            Text(
                if (folderMissing)
                    "The folder may have been moved, renamed or is on a card that isn't in the phone. Choose it again to carry on."
                else
                    "Choose the folder where your PSP game files are kept (ISO, CSO, CHD or PBP). PSPPro plays them where they are — nothing is copied and nothing is uploaded.",
                color = Pal.Muted, fontSize = 15.sp, lineHeight = 21.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(Modifier.height(24.dp))
            PrimaryButton(if (folderMissing) "Choose folder again" else "Choose games folder", Icons.Rounded.FolderOpen, onChoose, Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
            Text(
                "PSPPro doesn't come with games. Use copies of games you own, or homebrew.",
                color = Pal.Faint, fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

@Composable
private fun NoGamesFound(folderName: String, notPsp: List<String>, onChoose: () -> Unit) {
    Box(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.fillMaxWidth().glass(RoundedCornerShape(28.dp), strong = true).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("No PSP games found", color = Pal.Text, fontSize = 22.sp, fontWeight = FontWeight(700))
            Spacer(Modifier.height(10.dp))
            Text(
                buildString {
                    append("Nothing in ")
                    append(if (folderName.isBlank()) "that folder" else "“$folderName”")
                    append(" (or the folders inside it) is a PSP game file.")
                    if (notPsp.isNotEmpty()) append(" ${notPsp.size} file${if (notPsp.size == 1) " is" else "s are"} for other consoles.")
                },
                color = Pal.Muted, fontSize = 15.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(Modifier.height(22.dp))
            PrimaryButton("Choose another folder", Icons.Rounded.FolderOpen, onChoose, Modifier.fillMaxWidth())
        }
    }
}

/** "Continue" card: jump straight back into the last game. */
@Composable
fun ContinueCard(game: Game, onPlay: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val accent = LocalAccent.current
    Row(
        modifier
            .pressScale(interaction, 0.97f)
            .glass(RoundedCornerShape(18.dp), strong = true)
            .clickable(interactionSource = interaction, indication = null, onClick = onPlay)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GameIcon(game, Modifier.width(72.dp).height(40.dp), corner = 8)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f, fill = false)) {
            Text("CONTINUE", color = accent.glow, fontSize = 10.sp, fontWeight = FontWeight(700), letterSpacing = 1.5.sp)
            Text(game.displayTitle, color = Pal.Text, fontSize = 14.sp, fontWeight = FontWeight(600), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(formatWhen(game.lastPlayed), color = Pal.Muted, fontSize = 11.sp)
        }
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(50)).background(accent.main),
            contentAlignment = Alignment.Center
        ) { Icon(Icons.Rounded.PlayArrow, "Continue", tint = Color.White) }
    }
}

@Composable
fun AnimatedDetails(game: Game, content: @Composable (Game) -> Unit) {
    AnimatedContent(
        game,
        transitionSpec = {
            (fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 6 }) togetherWith
                (fadeOut(tween(140)) + slideOutVertically(tween(160)) { -it / 8 })
        },
        contentKey = { it.key },
        label = "details"
    ) { content(it) }
}
