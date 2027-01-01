package dev.dimension.flare.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp

/** Visible D-pad focus; independent from the selected navigation item's indicator. */
internal fun Modifier.tvMenuFocus(enabled: Boolean): Modifier =
    if (!enabled) this else composed {
        var focused by remember { mutableStateOf(false) }
        val contrast = MaterialTheme.colorScheme.onSurface
        val shape = RoundedCornerShape(10.dp)
        Modifier
            .onFocusChanged { focused = it.hasFocus }
            .then(
                if (focused) {
                    Modifier
                        .background(contrast.copy(alpha = 0.16f), shape)
                        .border(2.dp, contrast, shape)
                } else {
                    Modifier
                },
            )
    }
