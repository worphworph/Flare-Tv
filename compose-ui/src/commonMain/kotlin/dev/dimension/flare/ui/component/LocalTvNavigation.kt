package dev.dimension.flare.ui.component

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.ProvidableCompositionLocal

/** TV-only presentation and remote behavior; never alters the platform data layer. */
public val LocalTvNavigation: ProvidableCompositionLocal<Boolean> = staticCompositionLocalOf { false }
