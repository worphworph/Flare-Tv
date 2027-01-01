@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package dev.dimension.flare.ui.component.status

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import dev.dimension.flare.ui.component.DateTimeText
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import kotlin.time.TimeSource
import kotlin.time.TimeMark
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.CirclePlay
import dev.dimension.flare.data.model.VideoAutoplay
import dev.dimension.flare.ui.component.AvatarComponent
import dev.dimension.flare.ui.component.FAIcon
import dev.dimension.flare.ui.component.LocalTimelineAppearance
import dev.dimension.flare.ui.component.LocalGlobalAppearance
import dev.dimension.flare.ui.component.LocalPostLineSpacing
import dev.dimension.flare.ui.component.LocalTvPostParagraphSpacing
import dev.dimension.flare.ui.component.postLineHeight
import dev.dimension.flare.ui.component.MediaVideoBadge
import dev.dimension.flare.ui.component.NetworkImage
import dev.dimension.flare.ui.component.platform.LocalWifiState
import dev.dimension.flare.ui.component.platform.PlatformText
import dev.dimension.flare.ui.component.platform.PlatformVideoPlayer
import dev.dimension.flare.ui.model.ClickContext
import dev.dimension.flare.ui.model.TranslationDisplayState
import dev.dimension.flare.ui.model.UiMedia
import dev.dimension.flare.ui.model.UiTimelineV2
import dev.dimension.flare.ui.strings.ComposeUiString
import dev.dimension.flare.ui.strings.composeString
import dev.dimension.flare.ui.theme.PlatformTheme
import kotlinx.coroutines.delay

// Only supplied by the dedicated diagnostic fixture; no polling or logging in the normal feed.
public val LocalTvCardWorkObserver: androidx.compose.runtime.ProvidableCompositionLocal<((String, String, Long) -> Unit)?> = compositionLocalOf { null }

public enum class TvPostZone { Whole, Text, Media }

public fun tvPostZoneAfterHorizontal(zone: TvPostZone, right: Boolean, hasMedia: Boolean): TvPostZone? =
    if (!hasMedia) null
    else if (right) if (zone == TvPostZone.Media) null else TvPostZone.Media
    else if (zone == TvPostZone.Text) null else TvPostZone.Text

@Composable
internal fun TvSplitTimelineCard(item: UiTimelineV2.TimelinePostItem, requester: FocusRequester, modifier: Modifier = Modifier) {
    val observer = LocalTvCardWorkObserver.current
    val key = item.stableItemKey
    if (observer != null) SideEffect { observer(key, "card-compose", 0L) }
    val appearance = LocalTimelineAppearance.current
    val fontSizeDelta = LocalGlobalAppearance.current.fontSizeDiff
    val mediaScale = LocalGlobalAppearance.current.tvMediaScale.coerceIn(0.5f,1.3f)
    val baseTextStyle = PlatformTheme.typography.postBody
    val textStyle = baseTextStyle.copy(lineHeight = baseTextStyle.postLineHeight(LocalPostLineSpacing.current))
    val post = item.displayPost
    val uri = LocalUriHandler.current
    val navigation = LocalTvGridNavigation.current
    val single = !LocalMultipleColumns.current
    var focused by remember(item.stableItemKey) { mutableStateOf(false) }
    var zone by remember(item.stableItemKey) { mutableStateOf(TvPostZone.Whole) }
    var horizontalHeld by remember(item.stableItemKey) { mutableStateOf<Key?>(null) }
    var okDown by remember(item.stableItemKey) { mutableStateOf<TimeMark?>(null) }
    val actionFocus = remember(item.stableItemKey) { FocusRequester() }
    var footerActive by remember(item.stableItemKey) { mutableStateOf(false) }
    val hasFooter = post.hasVisiblePostActions(appearance, isDetail = false)
    LaunchedEffect(footerActive) {
        if (footerActive) {
            withFrameNanos { }
            if (!runCatching { actionFocus.requestFocus() }.getOrDefault(false)) footerActive = false
        }
    }
    val warning = post.contentWarning?.original?.innerText.orEmpty()
    val warningHidden = warning.isNotBlank() && !appearance.expandContentWarning
    val body = remember(post.content, post.card, post.translationDisplayState, appearance.aiConfig.showOriginalWithTranslation, warningHidden, warning) {
        if (warningHidden) warning
        else post.content.visiblePostText(post.translationDisplayState == TranslationDisplayState.Translated, appearance.aiConfig.showOriginalWithTranslation)
            .joinToString("\n") { it.innerText }.ifBlank { post.card?.title.orEmpty() }
    }
    val mediaAllowed = TvLanePolicy.showCompactMedia(appearance.showMedia, warningHidden, post.sensitive, appearance.showSensitiveContent)
    val mediaIndex = if (mediaAllowed) post.images.indexOfFirst {
        (it !is UiMedia.Image || !it.sensitive || appearance.showSensitiveContent) && (it.preview != null || it is UiMedia.Video)
    } else -1
    val media = post.images.getOrNull(mediaIndex)
    val video = media as? UiMedia.Video
    // Only an actual video preview depends on whether the timeline is scrolling.
    // Reading this changing local for text and still images invalidates every visible card.
    val scrolling = if (video != null) LocalIsScrollingInProgress.current else false
    val wifi = LocalWifiState.current
    val autoplay = appearance.videoAutoplay == VideoAutoplay.ALWAYS || (appearance.videoAutoplay == VideoAutoplay.WIFI && wifi)
    var previewReady by remember(item.stableItemKey, media?.url) { mutableStateOf(false) }
    if (video != null) {
        LaunchedEffect(focused, zone, scrolling, autoplay, video.url) {
            previewReady = false
            if (focused && zone != TvPostZone.Text && !scrolling && autoplay) {
                delay(500L)
                previewReady = true
            }
        }
    }
    val openPost = { post.onClicked.invoke(ClickContext(launcher = uri::openUri)) }
    val openMedia = { post.openMedia(mediaIndex, uri::openUri) }
    val openPostLabel = composeString(ComposeUiString.status_open_post)
    val mediaLabel = composeString(if (video != null) ComposeUiString.media_play_video else ComposeUiString.show_media)
    val shape = RoundedCornerShape(LocalGlobalAppearance.current.tvCornerRadius.coerceIn(0f,24f).dp)
    val fraction = media?.let { TvLanePolicy.mediaColumnFraction(it.carouselAspectRatio, fontSizeDelta) } ?: 0f
    val viewportHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val textCap = (viewportHeight * 0.70f).coerceAtLeast(120.dp)
    val highlight = PlatformTheme.colorScheme.primary
    val selectedColor = if (focused && zone == TvPostZone.Whole) highlight else PlatformTheme.colorScheme.outline.copy(alpha = .30f)
    Box(modifier = modifier.fillMaxWidth().focusRequester(requester)
        .onFocusChanged {
            focused = it.isFocused
            if (focused) { navigation?.onFocused(item.stableItemKey); footerActive = false }
            if (!it.hasFocus) { zone = TvPostZone.Whole; horizontalHeld = null; footerActive = false; okDown = null }
        }
        .onPreviewKeyEvent { event ->
            if (footerActive && !focused) {
                // Subsequent OK reaches the real action button, never the opening long press.
                if (event.key == Key.DirectionUp || event.key == Key.DirectionDown || event.key == Key.Back) {
                    if (event.type == KeyEventType.KeyDown) {
                        requester.requestFocus()
                        footerActive = false
                    }
                    true
                } else false
            } else when (event.key) {
                Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                    when (event.type) {
                        KeyEventType.KeyDown -> { if (okDown == null) okDown = TimeSource.Monotonic.markNow(); true }
                        KeyEventType.KeyUp -> {
                            val held = okDown
                            okDown = null
                            if (held != null) {
                                if (tvPostPressOpensFooter(held.elapsedNow().inWholeMilliseconds, hasFooter)) footerActive = true
                                else if (zone == TvPostZone.Media && media != null) openMedia() else openPost()
                            }
                            true
                        }
                        else -> false
                    }
                }
                Key.DirectionUp, Key.DirectionDown -> {
                    if (event.type == KeyEventType.KeyDown) zone = TvPostZone.Whole
                    navigation?.handleKey(item.stableItemKey, event.key, event.type) == true
                }
                Key.DirectionLeft, Key.DirectionRight -> {
                    if (event.type == KeyEventType.KeyUp) {
                        if (horizontalHeld == event.key) horizontalHeld = null
                        true
                    } else if (event.type == KeyEventType.KeyDown) {
                        if (horizontalHeld == event.key) true else {
                            horizontalHeld = event.key
                            val next = tvPostZoneAfterHorizontal(zone, event.key == Key.DirectionRight, media != null)
                            if (next != null) { zone = next; true }
                            else navigation?.handleKey(item.stableItemKey, event.key, event.type) == true
                        }
                    } else false
                }
                else -> false
            }
        }
        .semantics { stateDescription = when (zone) { TvPostZone.Whole -> openPostLabel; TvPostZone.Text -> openPostLabel; TvPostZone.Media -> mediaLabel } }
        .clip(shape).background(PlatformTheme.colorScheme.card)
        .drawBehind {
            if (focused && zone != TvPostZone.Whole) {
                val split = size.width * (1f - fraction)
                val tint = highlight.copy(alpha = 0.16f)
                if (zone == TvPostZone.Text) drawRect(tint, size = Size(split, size.height))
                else drawRect(tint, topLeft = Offset(split, 0f), size = Size(size.width - split, size.height))
            }
        }
        .border(if (focused && zone == TvPostZone.Whole) 2.dp else 1.dp, selectedColor, shape)
        .combinedClickable(onClickLabel = if (zone == TvPostZone.Media && media != null) mediaLabel else openPostLabel,
            onClick = { if (zone == TvPostZone.Media && media != null) openMedia() else openPost() })
        .padding(8.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val textShape = RoundedCornerShape(8.dp)
            TvBalancedPreviewLayout(
                modifier = Modifier.fillMaxWidth(),
                fraction = fraction,
                mediaRatio = media?.let { TvLanePolicy.previewAspectRatio(it.carouselAspectRatio) },
                defaultMediaHeight = (if (single) 225.dp else 170.dp) * mediaScale,
                textOnlyCap = textCap,
                observer = observer,
                observerKey = key,
                header = {
                if (observer != null) SideEffect { observer(key, "header-compose", 0L) }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        post.user?.avatar?.let { AvatarComponent(data = it, contentDescription = null, size = 26.dp) }
                        PlatformText(post.user?.name?.innerText.orEmpty().ifBlank { post.user?.handle?.display.orEmpty() }, modifier = Modifier.weight(1f), style = PlatformTheme.typography.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        DateTimeText(post.createdAt, color = StatusComponentDefaults.secondaryColor, style = PlatformTheme.typography.caption, maxLines = 1)
                    }
                    val subtitle = listOfNotNull(post.user?.handle?.display?.takeIf { it.isNotBlank() }, item.presentation.message?.user?.name?.innerText?.let { "↻ $it" }).joinToString(" · ")
                    if (subtitle.isNotBlank()) PlatformText(subtitle, color = StatusComponentDefaults.secondaryColor, style = PlatformTheme.typography.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                },
                text = { cap, preferred ->
                    if (observer != null) SideEffect { observer(key, "text-compose", 0L) }
                    TvParagraphPreview(body, textStyle, LocalTvPostParagraphSpacing.current, cap, Modifier.fillMaxWidth(), preferred)
                },
                mediaContent = {
                    if (observer != null) SideEffect { observer(key, "media-compose", 0L) }
                    if (media != null) {
                        Box(Modifier.fillMaxSize().clip(textShape).background(Color.Black)) {
                            val preview = media.preview
                            NetworkImage(preview, media.description, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                            if (video != null) {
                                if (previewReady && focused && zone != TvPostZone.Text && !scrolling && autoplay) {
                                    PlatformVideoPlayer(media = video, contentDescription = media.description, modifier = Modifier.fillMaxSize(), muted = true, contentScale = ContentScale.Fit,
                                        loadingPlaceholder = { NetworkImage(preview, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) },
                                        errorContent = { NetworkImage(preview, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) })
                                } else {
                                    MediaVideoBadge(Modifier.align(Alignment.Center)) { FAIcon(FontAwesomeIcons.Solid.CirclePlay, mediaLabel, Modifier.size(36.dp), tint = Color.White) }
                                }
                                TvVideoDuration.format(video.durationMillis)?.let { duration ->
                                    MediaVideoBadge(Modifier.align(Alignment.BottomEnd)) { PlatformText(duration, color = Color.White, style = PlatformTheme.typography.caption, maxLines = 1) }
                                }
                            }
                            if (post.images.size > 1) {
                                MediaVideoBadge(Modifier.align(Alignment.TopEnd)) { PlatformText("${mediaIndex + 1}/${post.images.size}", color = Color.White, style = PlatformTheme.typography.caption) }
                            }
                        }
                    }
                },
            )
            if (hasFooter) {
                StatusActions(post.actions, modifier = Modifier.fillMaxWidth(), tvFooterEnabled = footerActive, firstActionFocus = actionFocus)
            }
        }
    }
}

public fun tvPostPressOpensFooter(heldMillis: Long, hasFooter: Boolean): Boolean = hasFooter && heldMillis >= 500

/** Height of media determines the preview budget; allow a modest amount for a complete paragraph.
 *  A brief post must not shrink its media to a line or emoji. */
public fun tvBalancedMediaHeight(base: Int, textHeight: Int, maximum: Int): Int {
    if (base <= 0 || maximum <= 0) return 0
    val lower = (base * .88f).roundToInt()
    val upper = (base * 1.15f).roundToInt()
    return (if (textHeight in lower..upper) textHeight else base).coerceAtMost(maximum)
}

@Composable
private fun TvBalancedPreviewLayout(
    modifier: Modifier,
    fraction: Float,
    mediaRatio: Float?,
    defaultMediaHeight: Dp,
    textOnlyCap: Dp,
    observer: ((String, String, Long) -> Unit)?,
    observerKey: String,
    header: @Composable () -> Unit,
    text: @Composable (Dp, Dp?) -> Unit,
    mediaContent: @Composable () -> Unit,
) {
    SubcomposeLayout(modifier) { constraints ->
        val started = if (observer != null) TimeSource.Monotonic.markNow() else null
        val width = constraints.maxWidth
        val gap = if (mediaRatio == null) 0 else 8.dp.roundToPx()
        val padding = 4.dp.roundToPx()
        val mediaColumnWidth = ((width - gap) * fraction).roundToInt().coerceAtLeast(0)
        val textColumnWidth = (width - gap - mediaColumnWidth).coerceAtLeast(1)
        val textWidth = (textColumnWidth - 2 * padding).coerceAtLeast(1)
        val headerPlace = subcompose("header", header).single().measure(Constraints.fixedWidth(textWidth))
        val textStart = padding + headerPlace.height + 3.dp.roundToPx()
        val ratio = mediaRatio ?: 1f
        val maxMediaHeight = ((mediaColumnWidth - 4.dp.roundToPx()).coerceAtLeast(0) / ratio).roundToInt()
        val baseMedia = if (mediaRatio != null) minOf(defaultMediaHeight.roundToPx(), maxMediaHeight) else 0
        val preferredCap = (baseMedia + 2.dp.roundToPx() - textStart).coerceAtLeast(0)
        val budget = if (mediaRatio == null) textOnlyCap.roundToPx()
            else ((baseMedia * 1.15f).roundToInt() + 2.dp.roundToPx() - textStart).coerceAtLeast(38.dp.roundToPx())
        val textPlace = if (budget > 0) subcompose("text") {
            text(budget.toDp(), preferredCap.toDp().takeIf { mediaRatio != null })
        }.single().measure(Constraints(0, textWidth, 0, budget)) else null
        val leftHeight = textStart + (textPlace?.height ?: 0) + padding
        val mediaHeight = tvBalancedMediaHeight(baseMedia, leftHeight - 4.dp.roundToPx(), maxMediaHeight)
        val mediaWidth = (mediaHeight * ratio).roundToInt().coerceAtMost(mediaColumnWidth)
        val mediaPlace = if (mediaRatio != null && mediaWidth > 0 && mediaHeight > 0) subcompose("media", mediaContent)
            .single().measure(Constraints.fixed(mediaWidth, mediaHeight)) else null
        val contentHeight = maxOf(leftHeight, (mediaPlace?.height ?: 0) + 4.dp.roundToPx())
        if (started != null) observer?.invoke(observerKey, "layout", started.elapsedNow().inWholeNanoseconds)
        layout(width, contentHeight.coerceIn(constraints.minHeight, constraints.maxHeight)) {
            headerPlace.placeRelative(padding, padding)
            textPlace?.placeRelative(padding, textStart)
            mediaPlace?.placeRelative(textColumnWidth + gap + (mediaColumnWidth - mediaWidth) / 2, 2.dp.roundToPx())
        }
    }
}
