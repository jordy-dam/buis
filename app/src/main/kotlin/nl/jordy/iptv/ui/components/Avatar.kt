package nl.jordy.iptv.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import nl.jordy.iptv.ui.theme.Background
import nl.jordy.iptv.ui.theme.TextPrimary
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.tv.material3.Icon
import nl.jordy.iptv.ui.theme.TextSecondary

/**
 * The built-in avatars, as vivid as the looks' accents (muted ones looked dull next to them), each dark enough for a white figure. A profile stores the
 * index; an out-of-range index (fewer colours in a later version) wraps around.
 */
val AvatarColors = listOf(
    Color(0xFF2F86F6), Color(0xFFEF4A41), Color(0xFF1FA65A), Color(0xFF9A52F5),
    Color(0xFFF09A0A), Color(0xFF0AA5A8), Color(0xFFEE4590), Color(0xFF7C8AA0),
    // Added later, at the end so stored indices keep their colour.
    Color(0xFF5B69F5), Color(0xFF7AAE1C), Color(0xFFFA6A2A), Color(0xFF1C86A8),
)

fun avatarColor(index: Int) = AvatarColors[index.mod(AvatarColors.size)]

/** The same colour as light, for the glow. */
fun Color.lit() = Accent.of(intArrayOf(toArgb()))?.let { Color(it) } ?: Color(0xFFB9C4D6)

/**
 * Coloured circle with a drawn [face] (see [AvatarFaces]) or, for face 0, the name's first letter.
 * No photos and no emoji: emoji ignore the theme.
 */
@Composable
fun AvatarCircle(name: String, avatar: Int, size: Dp, modifier: Modifier = Modifier, symbol: String? = null, face: Int = 0) {
    Box(modifier.size(size).background(avatarColor(avatar), CircleShape), contentAlignment = Alignment.Center) {
        val drawn = AvatarFaces.get(face).takeIf { symbol == null }
        if (drawn != null) {
            Image(drawn, contentDescription = null, colorFilter = ColorFilter.tint(TextPrimary), modifier = Modifier.size(size * 0.82f))
            return@Box
        }
        Text(
            symbol ?: name.trim().take(1).uppercase().ifEmpty { "?" },
            color = TextPrimary,
            fontSize = (size.value * 0.45f).sp,
            style = MaterialTheme.typography.headlineMedium,
        )
    }
}

/**
 * Focusable avatar with the name underneath, for the profile picker. [badge] marks the profile on
 * the circle itself (kids, PIN: upper left) instead of a line of text, so every tile has the same
 * height; the profile's [gadget] sits on the lower right.
 */
@Composable
fun AvatarTile(
    name: String,
    avatar: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 88.dp,
    symbol: String? = null,
    face: Int = 0,
    badge: ImageVector? = null,
    badgeDescription: String? = null,
    gadget: Int = 0,
) {
    var focused by remember { mutableStateOf(false) }
    val glow = avatarColor(avatar).lit()
    Column(Modifier.width(size + 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(size).glow(size / 2, 20.dp, { focused }) { glow }) {
            Surface(
                onClick = onClick,
                modifier = modifier.size(size).onFocusChanged { focused = it.isFocused },
                shape = ClickableSurfaceDefaults.shape(CircleShape),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                colors = ClickableSurfaceDefaults.colors(containerColor = Color.Transparent, focusedContainerColor = Color.Transparent),
            ) { AvatarCircle(name, avatar, size, symbol = symbol, face = face) }
            AvatarMarks(size, avatar, badge, badgeDescription, gadget)
        }
        Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

/**
 * What sits on an avatar's edge, inside a box the avatar's [size]: the [status] (kids, PIN) upper
 * left and the [gadget] lower right, so the two never compete for one spot.
 */
@Composable
fun AvatarMarks(size: Dp, avatar: Int, status: ImageVector? = null, statusDescription: String? = null, gadget: Int = 0) {
    status?.let { AvatarBadge(it, statusDescription, size, avatarColor(avatar), lowerRight = false) }
    AvatarGadgets.get(gadget)?.let { AvatarBadge(it, AvatarGadgets.name(gadget), size, avatarColor(avatar), lowerRight = true) }
}

/** How dark the glass is. */
private const val BADGE_GLASS = 0.5f

/**
 * A small disc on the circle's edge at 45° (where a corner badge would fall off the round avatar), like
 * dark glass over the avatar's colour. Not really see-through: half of it lies outside the circle and would
 * vanish against the page, and the white figure would shine through behind the white mark.
 */
@Composable
private fun AvatarBadge(icon: ImageVector, description: String?, avatar: Dp, colour: Color, lowerRight: Boolean) {
    val badge = avatar * 0.34f
    // The point on the circle at 45°: r ± r·cos 45° from the top left, minus half the badge.
    val at = avatar * (if (lowerRight) 0.854f else 0.146f) - badge / 2
    Box(
        Modifier
            // Above the circle: a focused tv Surface lifts itself (zIndex) and would cover the badge.
            .zIndex(2f)
            .offset(at, at)
            .size(badge)
            .background(lerp(colour, Background, BADGE_GLASS), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = TextPrimary, modifier = Modifier.size(badge * 0.6f))
    }
}
