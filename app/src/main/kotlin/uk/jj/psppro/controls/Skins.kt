package uk.jj.psppro.controls

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/** How a controller skin looks. Every piece is drawn on the phone; there are no image files. */
data class Skin(
    val id: String,
    val name: String,
    val body: Color,          // button face
    val bodyLow: Color,       // lower edge of the face gradient
    val rim: Color,           // outline
    val label: Color,         // text on Start/Select/L/R
    val triangle: Color,
    val circle: Color,
    val cross: Color,
    val square: Color,
    val glow: Color,          // light when pressed
    val outlineOnly: Boolean = false,
    val carbon: Boolean = false,
    val gloss: Float = 0.18f,
    val defaultOpacity: Float = 0.85f,
)

object Skins {
    val CLASSIC = Skin(
        "classic", "Classic Black",
        body = Color(0xFF26272D), bodyLow = Color(0xFF141519), rim = Color(0xFF4A4C56), label = Color(0xFFD4D7DE),
        triangle = Color(0xFF3FD3A6), circle = Color(0xFFFF5A6E), cross = Color(0xFF7DB3FF), square = Color(0xFFFF8AD8),
        glow = Color(0xFF6FD3FF),
    )
    val PIANO = Skin(
        "piano", "Piano White",
        body = Color(0xFFFDFDFE), bodyLow = Color(0xFFDDE0E7), rim = Color(0xFFB9BDC9), label = Color(0xFF2A2D35),
        triangle = Color(0xFF2A2D35), circle = Color(0xFF2A2D35), cross = Color(0xFF2A2D35), square = Color(0xFF2A2D35),
        glow = Color(0xFF3D8BFF), gloss = 0.35f,
    )
    val CERAMIC = Skin(
        "ceramic", "Ceramic White",
        body = Color(0xFFF1ECE3), bodyLow = Color(0xFFD8CFC1), rim = Color(0xFFB8AD9C), label = Color(0xFF5A5246),
        triangle = Color(0xFF4FA88E), circle = Color(0xFFC9606B), cross = Color(0xFF6B8CC2), square = Color(0xFFB878A8),
        glow = Color(0xFFFFC98A), gloss = 0.28f,
    )
    val CARBON = Skin(
        "carbon", "Carbon",
        body = Color(0xFF2E2F31), bodyLow = Color(0xFF151617), rim = Color(0xFF65686E), label = Color(0xFFEDEFF3),
        triangle = Color(0xFFEDEFF3), circle = Color(0xFFEDEFF3), cross = Color(0xFFEDEFF3), square = Color(0xFFEDEFF3),
        glow = Color(0xFFFFFFFF), carbon = true,
    )
    val MIDNIGHT = Skin(
        "midnight", "Midnight Blue",
        body = Color(0xFF15295E), bodyLow = Color(0xFF0A1433), rim = Color(0xFF3B5FB8), label = Color(0xFFBFD5FF),
        triangle = Color(0xFF9EC2FF), circle = Color(0xFF9EC2FF), cross = Color(0xFF9EC2FF), square = Color(0xFF9EC2FF),
        glow = Color(0xFF6FD3FF),
    )
    val RACING = Skin(
        "racing", "Racing Red",
        body = Color(0xFFC8182A), bodyLow = Color(0xFF7E0B16), rim = Color(0xFFFF5A68), label = Color(0xFFFFFFFF),
        triangle = Color(0xFFFFFFFF), circle = Color(0xFFFFFFFF), cross = Color(0xFFFFFFFF), square = Color(0xFFFFFFFF),
        glow = Color(0xFFFFD0D5), gloss = 0.25f,
    )
    val MINIMAL = Skin(
        "minimal", "Minimal Outline",
        body = Color(0x14FFFFFF), bodyLow = Color(0x08FFFFFF), rim = Color(0xE6FFFFFF), label = Color(0xFFFFFFFF),
        triangle = Color(0xFFFFFFFF), circle = Color(0xFFFFFFFF), cross = Color(0xFFFFFFFF), square = Color(0xFFFFFFFF),
        glow = Color(0xFFFFFFFF), outlineOnly = true, gloss = 0f, defaultOpacity = 0.75f,
    )
    val GHOST = Skin(
        "ghost", "Ghost",
        body = Color(0x26FFFFFF), bodyLow = Color(0x14FFFFFF), rim = Color(0x40FFFFFF), label = Color(0x99FFFFFF),
        triangle = Color(0x99FFFFFF), circle = Color(0x99FFFFFF), cross = Color(0x99FFFFFF), square = Color(0x99FFFFFF),
        glow = Color(0xCCFFFFFF), gloss = 0.08f, defaultOpacity = 0.6f,
    )

    val all = listOf(CLASSIC, PIANO, CERAMIC, CARBON, MIDNIGHT, RACING, MINIMAL, GHOST)

    const val CUSTOM_ID = "custom"

    /** A skin in the user's own colour, built from the Classic shape. */
    fun custom(colour: Color): Skin {
        val light = (colour.red * 0.299f + colour.green * 0.587f + colour.blue * 0.114f) > 0.6f
        val ink = if (light) Color(0xFF1E2026) else Color.White
        return Skin(
            CUSTOM_ID, "Your colour",
            body = lerp(colour, Color.White, 0.08f), bodyLow = lerp(colour, Color.Black, 0.45f),
            rim = lerp(colour, Color.White, 0.35f), label = ink,
            triangle = ink, circle = ink, cross = ink, square = ink,
            glow = lerp(colour, Color.White, 0.6f), gloss = 0.22f,
        )
    }

    fun resolve(cfg: ControlsConfig): Skin =
        if (cfg.skin == CUSTOM_ID) custom(Color(cfg.customColour)) else all.firstOrNull { it.id == cfg.skin } ?: CLASSIC
}
