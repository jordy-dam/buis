package nl.jordy.iptv.ui.components

import nl.jordy.iptv.ui.theme.FocusLine
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Alignment
import androidx.tv.material3.LocalTextStyle
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import nl.jordy.iptv.ui.theme.FocusBar
import nl.jordy.iptv.ui.theme.FocusFill
import nl.jordy.iptv.ui.theme.SurfaceColor
import nl.jordy.iptv.ui.theme.SurfaceRaised
import nl.jordy.iptv.ui.theme.TextPrimary
import nl.jordy.iptv.ui.theme.TextOnLight
import nl.jordy.iptv.ui.theme.TextSecondary

/**
 * Text field for the d-pad. Focus lands on the field itself, so its input connection is open and
 * text typed on a phone (Google TV app, Home Assistant) or sent with `adb input text` arrives. The
 * keyboard only opens on OK, and while it's closed the d-pad moves focus: otherwise moving down
 * through the form pops the keyboard at every field and traps the d-pad. It never opens by itself:
 * while Gboard is on screen, the tv drops text sent from a phone (tested on the TCL, 2026-11-01).
 */
@Composable
fun TvTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: () -> Unit = {},
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)

    Column(modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = TextSecondary, modifier = Modifier.padding(bottom = 4.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .background(SurfaceColor, shape)
                .border(1.dp, if (focused) FocusLine else SurfaceRaised, shape)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextPrimary),
                cursorBrush = SolidColor(TextPrimary),
                visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(
                    keyboardType = keyboardType,
                    imeAction = imeAction,
                    autoCorrectEnabled = false,
                ),
                keyboardActions = KeyboardActions(onAny = {
                    keyboard?.hide()
                    onImeAction()
                }),
                modifier = Modifier
                    .fillMaxWidth()
                    // The String BasicTextField ignores showKeyboardOnFocus: starting its input session
                    // queues "show". A hide queued in the same frame cancels it before anything draws.
                    .onFocusChanged {
                        focused = it.isFocused
                        if (it.isFocused) keyboard?.hide()
                    }
                    // While the keyboard is open it takes these keys itself; we only see them once it's closed.
                    .onPreviewKeyEvent { e ->
                        if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (e.key) {
                            Key.DirectionUp -> focusManager.moveFocus(FocusDirection.Up)
                            Key.DirectionDown -> focusManager.moveFocus(FocusDirection.Down)
                            Key.DirectionLeft -> focusManager.moveFocus(FocusDirection.Left)
                            Key.DirectionRight -> focusManager.moveFocus(FocusDirection.Right)
                            Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { keyboard?.show(); true }
                            else -> false
                        }
                    },
            )
        }
    }
}

/**
 * The choices of a pop-up and the player bar are one size bigger than buttons on a screen: they're
 * read from the couch over a picture. [PrimaryButton] and [IconButton] take `large` for them.
 */
val ChoiceSize = 48.dp

/** A 20sp line, its text centred in it (not sitting on the line's proportional baseline). */
private val LargeLabel
    @Composable get() = MaterialTheme.typography.titleMedium.copy(
        lineHeight = 20.sp,
        lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
            androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
            androidx.compose.ui.text.style.LineHeightStyle.Trim.None,
        ),
    )

/** 14 + the 20dp [LargeLabel] line + 14 = [ChoiceSize]. */
private val LargePadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 14.dp)

/**
 * Looks the same as [SecondaryButton]: a coloured button next to the focused one read as a second
 * focus, so only focus (the light fill) says where you are. Primary is where focus starts.
 */
@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, large: Boolean = false) =
    OutlineButton(text, onClick, modifier, enabled, large)

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, large: Boolean = false) =
    OutlineButton(text, onClick, modifier, enabled = true, large = large)

/**
 * One base for both buttons so they have identical height: with mismatched heights the taller
 * button counts as "below" the other, and d-pad Down jumps sideways to it.
 */
@Composable
private fun OutlineButton(text: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean, large: Boolean) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        // Taller by padding, not by height(): the button lays its content row at the top, so a
        // fixed height would leave the label sitting high.
        contentPadding = if (large) LargePadding else ButtonDefaults.ContentPadding,
        scale = ButtonDefaults.scale(focusedScale = Focus.SCALE),
        border = ButtonDefaults.border(
            border = Border(BorderStroke(1.dp, TextSecondary), shape = CircleShape),
            focusedBorder = Border.None,
        ),
        colors = ButtonDefaults.colors(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            contentColor = TextPrimary,
            // Buttons always focus light, on a screen and over the picture; rows keep [FocusFill].
            focusedContainerColor = FocusBar,
            focusedContentColor = TextOnLight,
            disabledContainerColor = androidx.compose.ui.graphics.Color.Transparent,
            disabledContentColor = TextSecondary,
        ),
    ) { Text(text, style = if (large) LargeLabel else LocalTextStyle.current) }
}

/**
 * A round button with only an icon, for secondary actions everyone recognises (restart, close,
 * settings). Same height as [PrimaryButton] so d-pad Left/Right stays on one row; [label] is read
 * out by accessibility services.
 */
@Composable
fun IconButton(
    imageVector: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * A colour that means something (the heart for a favourite); default follows the button. Read inside
     * the button, so it can pick its shade for the light focus fill.
     */
    tint: (@Composable () -> androidx.compose.ui.graphics.Color)? = null,
    /** [ChoiceSize], for pop-ups and the player bar. */
    large: Boolean = false,
    /** A filled button (the check when seen): this colour instead of the outline, a dark icon on it. */
    fill: (@Composable () -> androidx.compose.ui.graphics.Color)? = null,
) {
    val icon = if (large) 26.dp else 20.dp
    val filled = fill?.invoke()
    Button(
        onClick = onClick,
        // Square, so the circle is a circle; as high as PrimaryButton of the same size.
        modifier = modifier.size(if (large) ChoiceSize else 40.dp),
        shape = ButtonDefaults.shape(CircleShape),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
        scale = ButtonDefaults.scale(focusedScale = Focus.SCALE),
        border = ButtonDefaults.border(
            border = if (filled != null) Border.None else Border(BorderStroke(1.dp, TextSecondary), shape = CircleShape),
            focusedBorder = Border.None,
        ),
        colors = ButtonDefaults.colors(
            containerColor = filled ?: androidx.compose.ui.graphics.Color.Transparent,
            contentColor = if (filled != null) androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.85f) else TextPrimary,
            focusedContainerColor = FocusBar,
            focusedContentColor = TextOnLight,
        ),
    ) {
        // Centred in the whole circle (the button's content row would put it at the start).
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            androidx.tv.material3.Icon(imageVector, contentDescription = label, tint = tint?.invoke() ?: androidx.tv.material3.LocalContentColor.current, modifier = Modifier.size(icon))
        }
    }
}

/**
 * For a dialog opened by a long-press: the OK that opened it is still held, and its repeats and
 * release would land on the dialog's focused button and confirm it at once. Those are swallowed;
 * the dialog reacts from the first fresh key press on.
 */
@Composable
fun Modifier.ignoreHeldKey(): Modifier {
    var armed by remember { mutableStateOf(false) }
    return onPreviewKeyEvent { e ->
        if (armed) return@onPreviewKeyEvent false
        val fresh = e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount == 0
        if (fresh) {
            armed = true
            false
        } else {
            if (e.type == KeyEventType.KeyUp) armed = true
            true
        }
    }
}

/**
 * Holding OK anywhere in here does [onHold], before the focused button sees it: that one acts on release,
 * so the rest of a held press is swallowed. A short press passes untouched. Only a press that went down
 * while [enabled] counts, so an OK that was already held when this came up does nothing.
 */
@Composable
fun Modifier.onHoldOk(enabled: () -> Boolean, onHold: () -> Unit): Modifier {
    // Not read while drawing, so plain flags: 0 is down in here, 1 is held.
    val press = remember { booleanArrayOf(false, false) }
    return onPreviewKeyEvent { e ->
        val code = e.nativeKeyEvent.keyCode
        if (code != android.view.KeyEvent.KEYCODE_DPAD_CENTER && code != android.view.KeyEvent.KEYCODE_ENTER) return@onPreviewKeyEvent false
        when {
            e.type == KeyEventType.KeyUp -> press[1].also { press.fill(false) }
            e.nativeKeyEvent.repeatCount == 0 -> { press[0] = enabled(); press[1] = false; false }
            press[1] -> true
            press[0] && enabled() -> { press[1] = true; onHold(); true }
            else -> false
        }
    }
}

/** Next to the heart on film and series details: seen or not. Filled with the accent when seen, like the check on posters. */
@Composable
fun WatchedButton(watched: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) = IconButton(
    androidx.compose.material.icons.Icons.Filled.Check,
    if (watched) "Gezien" else "Markeren als gezien",
    onToggle,
    modifier,
    fill = if (watched) ({ nl.jordy.iptv.ui.theme.Live }) else null,
)

/** The heart: outlined to add, filled in the heart colour when it's a favourite. */
@Composable
fun FavoriteButton(favorite: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) = IconButton(
    if (favorite) androidx.compose.material.icons.Icons.Filled.Favorite else androidx.compose.material.icons.Icons.Filled.FavoriteBorder,
    if (favorite) "In favorieten" else "Favoriet",
    onToggle,
    modifier,
    tint = if (favorite) ({ nl.jordy.iptv.ui.theme.Heart }) else null,
)

/**
 * Rating a film for "Voor jou" as one button next to the heart: it shows the thumb given, gold for
 * leuk and superleuk (red is the heart's: favoriet), grey for niks (an empty
 * thumb when none), OK opens a small row of niks / leuk / superleuk under it. Picking the lit one
 * again takes it back ([onVote] with null); Back closes the row.
 */
@Composable
fun RatingButton(vote: Int?, onVote: (Int?) -> Unit, modifier: Modifier = Modifier) {
    val taste = nl.jordy.iptv.data.repo.Taste
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton(
            when (vote) {
                taste.DISLIKE -> androidx.compose.material.icons.Icons.Filled.ThumbDown
                taste.LIKE -> androidx.compose.material.icons.Icons.Filled.ThumbUp
                taste.SUPER -> androidx.compose.material.icons.Icons.Filled.Whatshot
                else -> androidx.compose.material.icons.Icons.Outlined.ThumbUp
            },
            when (vote) {
                taste.DISLIKE -> "Niks voor mij"
                taste.LIKE -> "Leuk"
                taste.SUPER -> "Superleuk"
                else -> "Beoordelen"
            },
            { open = true },
            fill = when (vote) {
                taste.DISLIKE -> ({ nl.jordy.iptv.ui.theme.TextSecondary })
                taste.LIKE -> ({ nl.jordy.iptv.ui.theme.Live })
                taste.SUPER -> ({ nl.jordy.iptv.ui.theme.Live })
                else -> null
            },
        )
        if (open) {
            val below = with(androidx.compose.ui.platform.LocalDensity.current) { 58.dp.roundToPx() }
            androidx.compose.ui.window.Popup(
                offset = androidx.compose.ui.unit.IntOffset(-12, below),
                onDismissRequest = { open = false },
                properties = androidx.compose.ui.window.PopupProperties(focusable = true),
            ) {
                val focus = remember { androidx.compose.ui.focus.FocusRequester() }
                androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                Box(Modifier.background(nl.jordy.iptv.ui.theme.SurfaceColor, RoundedCornerShape(16.dp)).padding(12.dp)) {
                    RatingButtons(vote, { onVote(it); open = false }, focus = focus)
                }
            }
        }
    }
}

/**
 * Niks, leuk, superleuk for a film, for "Voor jou": the one given is filled; pressing it again takes
 * it back ([onVote] with null). [vote] is a [nl.jordy.iptv.data.repo.Taste] value or null.
 */
@Composable
fun RatingButtons(vote: Int?, onVote: (Int?) -> Unit, modifier: Modifier = Modifier, large: Boolean = false, focus: androidx.compose.ui.focus.FocusRequester? = null) {
    val taste = nl.jordy.iptv.data.repo.Taste
    fun pick(v: Int) = onVote(if (vote == v) null else v)
    // Focus lands on the thumb given, else on leuk.
    fun at(v: Int) = if (focus != null && (vote ?: taste.LIKE) == v) Modifier.focusRequester(focus) else Modifier
    androidx.compose.foundation.layout.Row(modifier, horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
        IconButton(
            androidx.compose.material.icons.Icons.Filled.ThumbDown, if (vote == taste.DISLIKE) "Niks voor mij · gegeven" else "Niks voor mij",
            { pick(taste.DISLIKE) }, at(taste.DISLIKE), large = large, fill = if (vote == taste.DISLIKE) ({ nl.jordy.iptv.ui.theme.TextSecondary }) else null,
        )
        IconButton(
            androidx.compose.material.icons.Icons.Filled.ThumbUp, if (vote == taste.LIKE) "Leuk · gegeven" else "Leuk",
            { pick(taste.LIKE) }, at(taste.LIKE), large = large, fill = if (vote == taste.LIKE) ({ nl.jordy.iptv.ui.theme.Live }) else null,
        )
        IconButton(
            androidx.compose.material.icons.Icons.Filled.Whatshot, if (vote == taste.SUPER) "Superleuk · gegeven" else "Superleuk",
            { pick(taste.SUPER) }, at(taste.SUPER), large = large, fill = if (vote == taste.SUPER) ({ nl.jordy.iptv.ui.theme.Live }) else null,
        )
    }
}
