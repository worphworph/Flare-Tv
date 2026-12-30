package dev.dimension.flare.ui.component

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.ui.focus.FocusRequester

/** TV-only presentation and remote behavior; never alters the platform data layer. */
public val LocalTvNavigation: ProvidableCompositionLocal<Boolean> = staticCompositionLocalOf { false }

/** The active TV navigation rail item, used for deterministic return from the feed. */
public val LocalTvRailFocus: ProvidableCompositionLocal<FocusRequester?> = staticCompositionLocalOf { null }
