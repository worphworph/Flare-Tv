@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package dev.dimension.flare.ui.component.status

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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

public enum class TvPostZone { Whole, Text, Media }

public fun tvPostZoneAfterHorizontal(zone: TvPostZone, right: Boolean, hasMedia: Boolean): TvPostZone? =
    if (!hasMedia) null
    else if (right) if (zone == TvPostZone.Media) null else TvPostZone.Media
    else if (zone == TvPostZone.Text) null else TvPostZone.Text

@Composable
internal fun TvSplitTimelineCard(item: UiTimelineV2.TimelinePostItem, requester: FocusRequester, modifier: Modifier = Modifier) {
    val appearance = LocalTimelineAppearance.current
    val fontSizeDelta = LocalGlobalAppearance.current.fontSizeDiff
    val baseTextStyle = PlatformTheme.typography.postBody
    val textStyle = baseTextStyle.copy(lineHeight = baseTextStyle.postLineHeight(LocalPostLineSpacing.current))
    val post = item.displayPost
    val uri = LocalUriHandler.current
    val navigation = LocalTvGridNavigation.current
    val scrolling = LocalIsScrollingInProgress.current
    val single = !LocalMultipleColumns.current
    var focused by remember(item.stableItemKey) { mutableStateOf(false) }
    var zone by remember(item.stableItemKey) { mutableStateOf(TvPostZone.Whole) }
    var horizontalHeld by remember(item.stableItemKey) { mutableStateOf<Key?>(null) }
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
    val wifi = LocalWifiState.current
    val autoplay = appearance.videoAutoplay == VideoAutoplay.ALWAYS || (appearance.videoAutoplay == VideoAutoplay.WIFI && wifi)
    var previewReady by remember(item.stableItemKey, media?.url) { mutableStateOf(false) }
    LaunchedEffect(focused, zone, scrolling, autoplay, media?.url) {
        previewReady = false
        if (focused && zone != TvPostZone.Text && !scrolling && autoplay && video != null) {
            delay(500L)
            previewReady = true
        }
    }
    val openPost = { post.onClicked.invoke(ClickContext(launcher = uri::openUri)) }
    val openMedia = { post.openMedia(mediaIndex, uri::openUri) }
    val openPostLabel = composeString(ComposeUiString.status_open_post)
    val mediaLabel = composeString(if (video != null) ComposeUiString.media_play_video else ComposeUiString.show_media)
    val shape = RoundedCornerShape(12.dp)
    val highlight = PlatformTheme.colorScheme.primary
    val selectedColor = if (focused && zone == TvPostZone.Whole) highlight else PlatformTheme.colorScheme.outline.copy(alpha = .30f)
    Box(modifier = modifier.fillMaxWidth().focusRequester(requester)
        .onFocusChanged {
            focused = it.isFocused
            if (focused) navigation?.onFocused(item.stableItemKey) else { zone = TvPostZone.Whole; horizontalHeld = null }
        }
        .onPreviewKeyEvent { event ->
            when (event.key) {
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
        .border(if (focused && zone == TvPostZone.Whole) 2.dp else 1.dp, selectedColor, shape)
        .combinedClickable(onClickLabel = if (zone == TvPostZone.Media && media != null) mediaLabel else openPostLabel,
            onClick = { if (zone == TvPostZone.Media && media != null) openMedia() else openPost() })
        .padding(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                post.user?.avatar?.let { AvatarComponent(data = it, contentDescription = null, size = 28.dp) }
                Column(Modifier.weight(1f)) {
                    PlatformText(post.user?.name?.innerText.orEmpty().ifBlank { post.user?.handle?.display.orEmpty() }, style = PlatformTheme.typography.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    PlatformText(post.user?.handle?.display.orEmpty(), color = StatusComponentDefaults.secondaryColor, style = PlatformTheme.typography.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (post.createdAt.isKnown) PlatformText(post.createdAt.relative, color = StatusComponentDefaults.secondaryColor, style = PlatformTheme.typography.caption, maxLines = 1)
            }
            item.presentation.message?.user?.let { user -> PlatformText("↻ " + user.name.innerText, color = StatusComponentDefaults.secondaryColor, style = PlatformTheme.typography.caption, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                val fraction = media?.let { TvLanePolicy.mediaColumnFraction(it.carouselAspectRatio, fontSizeDelta) } ?: 0f
                val textShape = RoundedCornerShape(8.dp)
                Column(Modifier.weight(1f - fraction)
                    .border(if (focused && zone == TvPostZone.Text) 2.dp else 0.dp, if (focused && zone == TvPostZone.Text) highlight else Color.Transparent, textShape)
                    .padding(6.dp)) {
                    PlatformText(tvPreviewAnnotatedText(body, textStyle.fontSize, LocalTvPostParagraphSpacing.current), style = textStyle, maxLines = if (single) 8 else 6, overflow = TextOverflow.Ellipsis)
                }
                if (media != null) {
                    BoxWithConstraints(Modifier.weight(fraction)
                        .border(if (focused && zone == TvPostZone.Media) 2.dp else 0.dp, if (focused && zone == TvPostZone.Media) highlight else Color.Transparent, textShape)
                        .padding(4.dp), contentAlignment = Alignment.Center) {
                        val ratio = TvLanePolicy.previewAspectRatio(media.carouselAspectRatio)
                        val mediaWidth = minOf(maxWidth, (if (single) 235.dp else 175.dp) * ratio)
                        Box(Modifier.width(mediaWidth).aspectRatio(ratio).clip(textShape).background(Color.Black)) {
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
                }
            }
        }
    }
}
