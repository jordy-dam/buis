package nl.jordy.iptv.ui.components

import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import nl.jordy.iptv.ui.theme.BrandText
import androidx.compose.ui.graphics.takeOrElse
import android.content.Context
import coil3.SingletonImageLoader
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.transformations
import coil3.toBitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.request.ImageRequest
import coil3.size.Precision
import nl.jordy.iptv.ui.theme.Background
import nl.jordy.iptv.ui.theme.Live
import nl.jordy.iptv.ui.theme.TextPrimary

/** What a menu screen shows large: the tile under focus, its facts in one place instead of on the tile. */
data class Spotlight(
    val key: String,
    val title: String,
    /** "NPO 1 · 20:00 – 20:55" or "2019 · ★ 7,8 · Drama". */
    val facts: String = "",
    /** What matters right now, in the live colour: "Nog 25 min". */
    val note: String? = null,
    val text: String = "",
    val progress: Float? = null,
    /** A wide picture, shown sharp. */
    val backdropUrl: String? = null,
    /** No wide picture: a poster or logo, only for its colours. */
    val ambientUrl: String? = null,
    /** What the provider has to be asked for (a film's wide picture, a missing plot): only for a tile you stay on. */
    val more: (suspend (Spotlight) -> Spotlight)? = null,
    /** [ambientUrl] is a channel's logo: good for a colour, not to show large. */
    val logo: Boolean = false,
    /** [more] only adds words: whether there is a wide picture is already known. */
    val pictureKnown: Boolean = false,
) {
    /** To show itself when there is no wide picture; null while that may still come, so it doesn't flash by first. */
    val poster: String? get() = ambientUrl.takeIf { !logo && (more == null || pictureKnown) }

    /** With what the provider had to be asked for; also when it gave nothing, that is the end of it. */
    suspend fun complete(): Spotlight = more?.invoke(this)?.copy(more = null) ?: this
}

/** Which tile the screen in view shows large; the shell draws it behind the rail and the screen. A new one per tab. */
@Stable
class SpotlightState {
    var current by mutableStateOf<Spotlight?>(null)
        private set
    private var target by mutableStateOf<Pair<String, suspend () -> Spotlight>?>(null)

    fun show(key: String, load: suspend () -> Spotlight) { target = key to load }

    /** Another list: what was large isn't in it any more. */
    fun clear() { target = null; current = null }

    @Composable
    fun Follow() = LaunchedEffect(target?.first) {
        val (_, load) = target ?: return@LaunchedEffect
        // Holding the arrow down runs past tiles: only the one you stop at is worth a picture.
        if (current != null) delay(SETTLE_MS)
        current = load()
        current?.let { s -> if (s.more != null) { delay(MORE_MS); current = s.complete() } }
        while (true) {
            delay(60_000)
            current = load().complete()
        }
    }

    private companion object {
        const val SETTLE_MS = 180L
        const val MORE_MS = 400L
    }
}

/** The colours of the pictures seen so far, by address; Unspecified for one without a colour of its own. */
object Accents {
    private val known = mutableStateMapOf<String, Color>()

    /** Null until [find] has been there, so a tile never glows in another one's colour. */
    operator fun get(url: String): Color? = known[url]

    /** From a tiny copy; the picture is already on the tv, so this is quick. */
    suspend fun find(context: Context, url: String) {
        if (url in known) return
        val request = ImageRequest.Builder(context).data(url).size(24, 24).precision(Precision.EXACT).allowHardware(false).build()
        val argb = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()?.let { b ->
            val px = IntArray(b.width * b.height)
            b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
            Accent.of(px)
        }
        known[url] = argb?.let { Color(it) } ?: Color.Unspecified
    }
}

/** The glow while this tile has focus, in the colour of [image]. It takes the place of a focus border. */
@Composable
fun Modifier.glowOnFocus(image: String?, corner: Dp = 10.dp): Modifier {
    val context = LocalContext.current
    // For tiles without a picture, or one without a colour of its own.
    val accent = BrandText
    var on by remember { mutableStateOf(false) }
    LaunchedEffect(on, image) {
        if (!on || image == null) return@LaunchedEffect
        // Not for tiles a held arrow only runs past.
        delay(60)
        Accents.find(context, image)
    }
    return zIndex(if (on) 1f else 0f).glow(corner, 14.dp, { on }) { if (image == null) accent else Accents[image]?.takeOrElse { accent } }.onFocusChanged { on = it.isFocused }
}

/** The tile shows large on top of the screen while it has focus. [lit] false: a row in a list, which has its own line. */
@Composable
fun Modifier.spot(key: String, image: String?, corner: Dp = 10.dp, lit: Boolean = true, load: suspend () -> Spotlight): Modifier {
    val spotlight = LocalSpotlight.current
    return (if (lit) glowOnFocus(image, corner) else this).onFocusChanged { if (it.isFocused) spotlight.show(key, load) }
}

/** Clears the large text when [key] (the chosen list or filter) changes, not when the screen opens. */
@Composable
fun ClearSpotlightOn(key: Any?) {
    val spotlight = LocalSpotlight.current
    val seen = remember { arrayOf(key) }
    LaunchedEffect(key) { if (seen[0] != key) { if (seen[0] != null) spotlight.clear(); seen[0] = key } }
}

/** For a list under [SpotlightText]: the row under focus sits [top] below it, instead of halfway the screen. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun rowsUnderText(top: Dp): BringIntoViewSpec {
    val px = with(LocalDensity.current) { top.toPx() }
    return remember(px) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = offset - px
        }
    }
}

val LocalSpotlight = staticCompositionLocalOf { SpotlightState() }

/**
 * The picture behind the menu, so it lies over an image like the player's bar does. A poster or logo is
 * decoded at a few dozen pixels, softened (see [Soften]) and stretched: a blur over the full screen is
 * more than the tv's GPU can afford.
 */
@Composable
fun SpotlightBackdrop(wide: String?, ambient: String?, modifier: Modifier = Modifier, /** Shown on the right without a (working) [wide]: about one series in four has none. */ poster: String? = null, /** Text runs on over the picture, as on the detail screens. */ textOver: Boolean = false) {
    val context = LocalContext.current
    val background = Background
    Box(modifier.fillMaxSize().background(background)) {
        // A picture the provider lists but no longer has: its poster's colours instead, as until it has loaded.
        var loaded by remember { mutableStateOf<String?>(null) }
        var broken by remember(wide) { mutableStateOf(false) }
        if (ambient != null && (wide == null || loaded == null || broken)) AsyncImage(
            model = remember(ambient) { ImageRequest.Builder(context).data(ambient).size(32, 32).precision(Precision.EXACT).allowHardware(false).transformations(Soften).build() },
            contentDescription = null, contentScale = ContentScale.Crop, filterQuality = FilterQuality.High, alpha = 0.55f,
            transform = holdPrevious(), modifier = Modifier.fillMaxSize(),
        )
        if (wide != null && !broken) {
            DisposableEffect(Unit) { onDispose { loaded = null } }
            AsyncImage(
                model = wide, contentDescription = null, contentScale = ContentScale.Crop, transform = holdPrevious(),
                onState = { if (it is AsyncImagePainter.State.Error) broken = true else if (it is AsyncImagePainter.State.Success) loaded = wide },
                modifier = Modifier.align(Alignment.TopEnd).fillMaxWidth(0.78f).fillMaxHeight(0.9f),
            )
        }
        if (poster != null && (wide == null || broken)) AsyncImage(
            model = poster, contentDescription = null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, transform = holdPrevious(),
            modifier = Modifier.align(Alignment.TopEnd).fillMaxWidth(0.42f).fillMaxHeight(0.9f)
                // Runs out into the colours behind it on the left: a poster's edge would stand there as a line.
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.45f to Color.Black), blendMode = BlendMode.DstIn)
                },
        )
        // The same idea as the player's fades: dark where text and tiles are, clear where the picture is.
        Box(
            Modifier.fillMaxSize().background(
                if (textOver) Brush.horizontalGradient(0f to background, 0.3f to background, 0.65f to background.copy(alpha = 0.72f), 1f to background.copy(alpha = 0.15f))
                else Brush.horizontalGradient(*TextFade.map { (x, alpha) -> x to background.copy(alpha = alpha) }.toTypedArray())
            ),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to Color.Transparent, 0.22f to Color.Transparent, 0.4f to background.copy(alpha = 0.4f), 0.7f to background.copy(alpha = 0.72f), 0.88f to background),
            ),
        )
    }
}

/**
 * How dark the picture gets from left to right (place to strength). The words end at [TEXT_END]: up to
 * there they must be readable on a white picture too (snow, a bright sky), see TextFadeTest.
 */
internal val TextFade = listOf(0f to 1f, 0.2f to 1f, 0.45f to 0.8f, TEXT_END to 0.66f, 0.9f to 0.1f, 1f to 0f)
internal const val TEXT_END = 0.68f
/** The story: white like the rest, a hair softer than the line above it. */
internal const val STORY_ALPHA = 0.9f

/** A soft edge for words that lie over a picture where it isn't darkened much, like the filters on the right. */
internal val OverPicture = Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 1f), blurRadius = 6f)

/** No fade between two pictures, but no black flash either: the old one stays until the new one is there. */
@Composable
private fun holdPrevious(): (AsyncImagePainter.State) -> AsyncImagePainter.State {
    val last = remember { arrayOfNulls<Painter>(1) }
    return remember {
        { state ->
            if (state is AsyncImagePainter.State.Success) last[0] = state.painter
            if (state is AsyncImagePainter.State.Loading) state.copy(painter = last[0]) else state
        }
    }
}

/** The words over that picture. Fixed height, so the rows below never move. [compact] above a list of channels: one line of text. */
@Composable
fun SpotlightText(spotlight: Spotlight?, modifier: Modifier = Modifier, compact: Boolean = false) {
    Column(modifier.fillMaxWidth().height(if (compact) 96.dp else 122.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        val s = spotlight ?: return@Column
        Text(s.title, style = MaterialTheme.typography.displaySmall.copy(shadow = OverPicture), color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(600.dp))
        Text(
            androidx.compose.ui.text.buildAnnotatedString {
                s.note?.let {
                    pushStyle(androidx.compose.ui.text.SpanStyle(color = Live, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium))
                    append(it)
                    pop()
                    if (s.facts.isNotEmpty()) append("  ·  ")
                }
                append(s.facts)
            },
            style = MaterialTheme.typography.bodyLarge.copy(shadow = OverPicture, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        s.progress?.let { ProgressBar(it, Modifier.width(260.dp).padding(vertical = 2.dp), thickness = 3.dp) }
        if (s.text.isNotEmpty()) Text(s.text, style = MaterialTheme.typography.bodyLarge.copy(shadow = OverPicture), color = TextPrimary.copy(alpha = STORY_ALPHA), maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(520.dp))
    }
}
