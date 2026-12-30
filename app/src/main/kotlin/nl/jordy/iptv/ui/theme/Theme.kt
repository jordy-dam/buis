package nl.jordy.iptv.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.PaddingValues
import nl.jordy.iptv.R
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.tv.material3.LocalContentColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme

/*
 * Neutral greys with one colour of the look, for what's chosen and for what's going on ("NU", time
 * left, progress, reminders), and the heart. Amber for live next to another accent clashed (Jordy,
 * 2026-12-30); Garage keeps its gold. Focus is a hairline or light, see Focus in Tiles.kt. [onLight]
 * covers the few light surfaces ([FocusBar] key hints).
 *
 * A profile picks its [Look]; every colour below reads the active [Palette], so screens never ask.
 */
enum class Look(val label: String) {
    /** The logo's blue. */
    STANDARD("Blauw"),
    /** Night garage: wet concrete, cold strip lights, one hard red and a little gold. */
    GARAGE("Garage"),
    // A profile stores the index: new looks go at the end.
    MAGENTA("Magenta"),
    AMBER("Amber"),
    GREEN("Groen");

    /** The one OK shows after this: the colours first, then Garage with its photo. */
    fun next(): Look = ORDER[(ORDER.indexOf(this) + 1) % ORDER.size]

    companion object {
        private val ORDER = listOf(STANDARD, MAGENTA, AMBER, GREEN, GARAGE)
        fun of(index: Int): Look = entries.getOrElse(index) { STANDARD }
    }
}

/**
 * The car behind Garage's menu screens, picked per profile. Stored as an index: the 911 stays first so
 * profiles that had Garage before the choice keep their car; add new ones at the end.
 */
enum class GarageCar(val label: String, @DrawableRes val photo: Int) {
    PORSCHE("911", R.drawable.garage_car_porsche),
    AUDI("Audi geel", R.drawable.garage_car_audi),
    AUDI_BLUE("Audi blauw", R.drawable.garage_car_audi_blue),
    AUDI_GREY("Audi grijs", R.drawable.garage_car_audi_grey),
    BMW("BMW", R.drawable.garage_car_bmw),
    NISSAN("Skyline", R.drawable.garage_car_nissan),
    NISSAN_BLUE("Skyline blauw", R.drawable.garage_car_nissan_blue),
    SUBARU("Subaru", R.drawable.garage_car_subaru),
    SUBARU_BACK("Subaru achter", R.drawable.garage_car_subaru_back);

    companion object {
        fun of(index: Int): GarageCar = entries.getOrElse(index) { PORSCHE }
    }
}

data class Palette(
    val background: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val brand: Color,
    val brandText: Color,
    val heart: Color,
    /** The heart on the light focus fill. */
    val heartOnLight: Color,
    /** The heart icon inside a [heart]-filled badge. */
    val onHeart: Color,
    val focusBar: Color,
    val focusFill: Color,
    val textPrimary: Color,
    val textOnLight: Color,
    val textSecondary: Color,
    val textSecondaryOnLight: Color,
    val live: Color,
    val liveOnLight: Color,
    /** A photo behind the menu screens (not the player or a detail page), or none. */
    @DrawableRes val backdrop: Int? = null,
    /** Words and icons on [brand]. */
    val onBrand: Color = Color(0xFFF8F9FB),
    /** How solid rows and cards are; below 1 the backdrop shows through them a little. */
    val rowAlpha: Float = 1f,
)

internal val standard = Palette(
    // Vibe: deeper and a touch cooler than BUIS's neutral greys, so pictures and white text stand out.
    background = Color(0xFF090B10),
    surface = Color(0xFF151922),
    surfaceRaised = Color(0xFF212733),
    // The logo's blue, a touch lighter so it holds up on the dark background.
    brand = Color(0xFF2F7DCE),
    brandText = Color(0xFF6FB4FF),
    heart = Color(0xFFE5484D),
    heartOnLight = Color(0xFFE5484D),
    onHeart = Color(0xFFF3F3F1),
    focusBar = Color(0xFFECEBE7),
    focusFill = Color(0xFF3A4354),
    textPrimary = Color(0xFFF8F9FB),
    textOnLight = Color(0xFF131416),
    textSecondary = Color(0xFFB6BDCA),
    textSecondaryOnLight = Color(0xFF5C5F66),
    live = Color(0xFF6FB4FF),
    liveOnLight = Color(0xFF1F5F92),
    // Vibe: rows are glass over the picture, like the player's bar.
    rowAlpha = 0.55f,
)

// Red is the accent here, so the heart is the rims' gold, like live; shape tells them apart (Jordy's
// pick, 2026-10-31: a white heart disappeared in its own white badge).
private val garage = Palette(
    background = Color(0xFF0D0F12),
    surface = Color(0xFF16191D),
    surfaceRaised = Color(0xFF20242A),
    brand = Color(0xFFB3262B),
    brandText = Color(0xFFEE8A8C),
    heart = Color(0xFFD4AE55),
    heartOnLight = Color(0xFF6E5210),
    onHeart = Color(0xFF0D0F12),
    focusBar = Color(0xFFE9EEF2),
    focusFill = Color(0xFF343A43),
    textPrimary = Color(0xFFF1F3F5),
    textOnLight = Color(0xFF0D0F12),
    textSecondary = Color(0xFF9AA1AA),
    textSecondaryOnLight = Color(0xFF59606A),
    live = Color(0xFFD4AE55),
    liveOnLight = Color(0xFF6E5210),
    // The white 911 in the night garage that Garage is named after; the profile's [GarageCar] replaces it.
    backdrop = R.drawable.garage_car_porsche,
    rowAlpha = 0.70f,
)

// The colour looks (Jordy, 2026-12-30): vivid accents on a dark without any colour of its own. Tinting
// the dark, and darkening an accent until white text fits on it, gave brown and moss; a bright accent
// takes dark words instead ([Palette.onBrand]). No accent may take the colour of the heart.
private val neutral = standard.copy(
    background = Color(0xFF090A0C),
    surface = Color(0xFF17191D),
    surfaceRaised = Color(0xFF25282E),
    focusFill = Color(0xFF3E434C),
    textSecondary = Color(0xFFBBBFC7),
)

private val magenta = neutral.copy(
    brand = Color(0xFFD926C0),
    brandText = Color(0xFFFF7AE6),
    live = Color(0xFFFF7AE6),
    liveOnLight = Color(0xFF8E1580),
)

private val amber = neutral.copy(
    brand = Color(0xFFFFA914),
    brandText = Color(0xFFFFBC3D),
    onBrand = Color(0xFF1A1100),
    live = Color(0xFFFFBC3D),
    liveOnLight = Color(0xFF8A5A00),
)

private val green = neutral.copy(
    brand = Color(0xFF14D392),
    brandText = Color(0xFF3FE8AC),
    onBrand = Color(0xFF00170F),
    live = Color(0xFF3FE8AC),
    liveOnLight = Color(0xFF0B6B49),
)

internal fun Look.palette() = when (this) {
    Look.STANDARD -> standard
    Look.MAGENTA -> magenta
    Look.AMBER -> amber
    Look.GREEN -> green
    Look.GARAGE -> garage
}

private val LocalPalette = staticCompositionLocalOf { standard }

val Background: Color @Composable get() = LocalPalette.current.background
val SurfaceColor: Color @Composable get() = LocalPalette.current.surface
val SurfaceRaised: Color @Composable get() = LocalPalette.current.surfaceRaised
/** Rows and cards at rest: [SurfaceColor], see-through in a look with a backdrop. */
val RowSurface: Color @Composable get() = LocalPalette.current.let { it.surface.copy(alpha = it.rowAlpha) }
/**
 * Everything that floats over the picture or a screen: the player bar, its track lists and every
 * pop-up (corner card). One surface, see-through so the picture shows a little; at 60 % text and
 * icons stay readable over the brightest colour bars. Focus on it is the light [FocusBar] fill, not
 * [FocusFill]: a grey step disappears into a translucent grey surface.
 */
val PopupSurface: Color @Composable get() = SurfaceRaised.copy(alpha = 0.60f)
/** The accent: buttons and what's selected. */
val Brand: Color @Composable get() = LocalPalette.current.brand
val OnBrand: Color @Composable get() = LocalPalette.current.onBrand
/** The heart; a darker shade on the focus bar, where a light one disappears. */
val Heart: Color @Composable get() = LocalPalette.current.let { if (onLight()) it.heartOnLight else it.heart }
/** The icon on a [Heart]-filled badge. */
val OnHeart: Color @Composable get() = LocalPalette.current.onHeart
/** The look's photo behind the menu screens, null when it has none. */
val Backdrop: Int? @Composable get() = LocalPalette.current.backdrop
val FocusBar: Color @Composable get() = LocalPalette.current.focusBar
/** The hairline around what has focus: nearly white, with some of the look's colour in it. */
val FocusLine: Color @Composable get() = LocalPalette.current.let { lerp(it.focusBar, it.brandText, 0.45f) }
/** Focus on rows, chips and buttons: one clear step lighter than a row, text stays light (2g, after the white bar). */
val FocusFill: Color @Composable get() = LocalPalette.current.focusFill
/** The accent as text: values in Instellingen, readable on the dark background. */
val BrandText: Color @Composable get() = LocalPalette.current.brandText
val TextPrimary: Color @Composable get() = LocalPalette.current.textPrimary
val TextOnLight: Color @Composable get() = LocalPalette.current.textOnLight

/** True inside the focus bar: the surface switched its content colour to dark. Below any [BrandText], which a chosen row wears. */
@Composable
fun onLight(): Boolean = LocalContentColor.current.luminance() < 0.2f

/** Secondary text that stays readable on the focus bar too. */
val TextSecondary: Color
    @Composable get() = LocalPalette.current.let { if (onLight()) it.textSecondaryOnLight else it.textSecondary }

/** Live things; a darker shade on the focus bar, where the light one disappears. */
val Live: Color
    @Composable get() = LocalPalette.current.let { if (onLight()) it.liveOnLight else it.live }

/** TV overscan safe area. */
val SafeArea = 48.dp

/** One vertical rhythm for every screen of rows, so nothing reads as big and loose. */
object Rows {
    /** Between sections (a header plus its row). */
    val sectionGap = 16.dp
    /** Around a row of tiles: enough room for the 1.1 focus scale, no more. */
    val tilePadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    val tileGap = 16.dp
    /** Posters in a row, on Home and in Zoeken (92 was too small, Jordy 2026-12-29); more would push "Voor jou" off Home. */
    val posterWidth = 124.dp
}

private fun Palette.colors() = darkColorScheme(
    primary = brand,
    onPrimary = onBrand,
    background = background,
    onBackground = textPrimary,
    surface = surface,
    onSurface = textPrimary,
    surfaceVariant = surfaceRaised,
    onSurfaceVariant = textSecondary,
    inverseSurface = focusBar,
    inverseOnSurface = textOnLight,
    border = focusBar,
)

// 10-foot type, below the spec's 16sp body at Jordy's request (2e, 2f, and one more step in 2g as a
// tv test, kept). 12sp is the floor: below that is unreadable from the couch.
private val typography = Typography(
    displaySmall = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.SemiBold),
    headlineMedium = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Medium),
    titleMedium = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodyMedium = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun IptvTheme(look: Look = Look.STANDARD, car: GarageCar = GarageCar.PORSCHE, content: @Composable () -> Unit) {
    val palette = look.palette().let { if (it.backdrop != null) it.copy(backdrop = car.photo) else it }
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = palette.colors(), typography = typography, content = content)
    }
}
