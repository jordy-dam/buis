package nl.jordy.iptv.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.tv.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import nl.jordy.iptv.ui.theme.Brand
import nl.jordy.iptv.ui.theme.OnBrand
import nl.jordy.iptv.ui.theme.TextPrimary

/** A pill-shaped choice: filters above a grid. */
@Composable
fun Chip(text: String, selected: Boolean, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null, /** An arrow after the text: OK folds out more. */ unfolds: Boolean = false, /** A suggestion among others instead of a filter: roomier, with a thin line around it. */ large: Boolean = false, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.then(if (onLongClick != null) Modifier.onMenuKey(onLongClick) else Modifier),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(50)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = if (selected) Focus.bar(Brand, OnBrand) else Focus.bar(Color.Transparent),
        border = if (large) Focus.outline(50.dp, resting = true) else Focus.outline(50.dp),
    ) {
        Row(if (large) Modifier.padding(horizontal = 18.dp, vertical = 9.dp) else Modifier.padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text,
                style = (if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge).let { if (selected) it else it.copy(shadow = OverPicture) },
                color = if (selected) Color.Unspecified else TextPrimary,
            )
            if (unfolds) Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp))
        }
    }
}
