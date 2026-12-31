@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package dev.dimension.flare.ui.component.status

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.onPreviewKeyEvent
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.CirclePlay
import dev.dimension.flare.data.model.VideoAutoplay
import dev.dimension.flare.ui.component.AvatarComponent
import dev.dimension.flare.ui.component.FAIcon
import dev.dimension.flare.ui.component.LocalGlobalAppearance
import dev.dimension.flare.ui.component.LocalTimelineAppearance
import dev.dimension.flare.ui.component.LocalPostLineSpacing
import dev.dimension.flare.ui.component.LocalTvPostParagraphSpacing
import dev.dimension.flare.ui.component.postLineHeight
import dev.dimension.flare.ui.component.MediaVideoBadge
import dev.dimension.flare.ui.component.NetworkImage
import dev.dimension.flare.ui.component.platform.LocalWifiState
import dev.dimension.flare.ui.component.platform.PlatformDropdownMenu
import dev.dimension.flare.ui.component.platform.PlatformDropdownMenuItem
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

/**
 * The TV feed is a summary, not an embedded full post screen. One focus target,
 * bounded text preview and a reserved thumbnail with uncropped media. Opening the post
 * still uses the upstream click event and the complete original detail screen.
 */
@Composable
internal fun TvTimelineCard(
    item: UiTimelineV2.TimelinePostItem,
    requester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val appearance = LocalTimelineAppearance.current
    val baseTextStyle = PlatformTheme.typography.postBody
    val textStyle = baseTextStyle.copy(lineHeight = baseTextStyle.postLineHeight(LocalPostLineSpacing.current))
    val post = item.displayPost
    val uri = LocalUriHandler.current
    val single = !LocalMultipleColumns.current
    val scrolling = LocalIsScrollingInProgress.current
    val navigation = LocalTvGridNavigation.current
    var focused by remember(item.stableItemKey) { mutableStateOf(false) }
    var menu by remember(item.stableItemKey) { mutableStateOf(false) }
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
    val autoplay = appearance.videoAutoplay == VideoAutoplay.ALWAYS ||
        (appearance.videoAutoplay == VideoAutoplay.WIFI && wifi)
    var previewReady by remember(item.stableItemKey, media?.url) { mutableStateOf(false) }
    LaunchedEffect(focused, scrolling, autoplay, media?.url) {
        previewReady = false
        if (focused && !scrolling && autoplay && video != null) {
            delay(500L)
            previewReady = true
        }
    }
    val openPost = { post.onClicked.invoke(ClickContext(launcher = uri::openUri)) }
    val openVideo = { post.openMedia(mediaIndex, uri::openUri) }
    val scope = rememberCoroutineScope()
    var okJob by remember(item.stableItemKey) { mutableStateOf<Job?>(null) }
    var okHeld by remember(item.stableItemKey) { mutableStateOf(false) }
    var openedLong by remember(item.stableItemKey) { mutableStateOf(false) }
    DisposableEffect(item.stableItemKey) { onDispose { okJob?.cancel() } }
    val okModifier = if (video != null) Modifier.onPreviewKeyEvent { event ->
        if (event.key != Key.DirectionCenter && event.key != Key.Enter && event.key != Key.NumPadEnter) {
            false
        } else {
            when (event.type) {
                KeyEventType.KeyDown -> {
                    if (!okHeld) {
                        okHeld = true
                        openedLong = false
                        okJob = scope.launch {
                            delay(TvLanePolicy.longPressMillis)
                            openedLong = true
                            openPost()
                        }
                    }
                    true
                }
                KeyEventType.KeyUp -> {
                    if (okHeld) {
                        okHeld = false
                        okJob?.cancel()
                        if (!openedLong) openVideo()
                    }
                    true
                }
                else -> false
            }
        }
    } else Modifier
    val postLabel = composeString(ComposeUiString.status_open_post)
    val playLabel = composeString(ComposeUiString.media_play_video)
    val shape = RoundedCornerShape(LocalGlobalAppearance.current.tvCornerRadius.coerceIn(0f,24f).dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(requester)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) navigation?.onFocused(item.stableItemKey)
                else { okJob?.cancel(); okHeld = false }
            }
            .then(okModifier)
            .clip(shape)
            .background(PlatformTheme.colorScheme.card)
            .border(if (focused) 2.dp else 1.dp, if (focused) PlatformTheme.colorScheme.primary else PlatformTheme.colorScheme.outline.copy(alpha = .30f), shape)
            .combinedClickable(
                onClickLabel = if (video != null) playLabel else postLabel,
                onClick = { if (video != null) openVideo() else openPost() },
                onLongClickLabel = postLabel,
                onLongClick = { if (video != null) openPost() else menu = true },
            )
            .padding(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                post.user?.avatar?.let {
                    AvatarComponent(data = it, contentDescription = null, size = 28.dp)
                }
                Column(Modifier.weight(1f)) {
                    PlatformText(post.user?.name?.innerText.orEmpty().ifBlank { post.user?.handle?.display.orEmpty() }, style = PlatformTheme.typography.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    PlatformText(post.user?.handle?.display.orEmpty(), color = StatusComponentDefaults.secondaryColor, style = PlatformTheme.typography.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (post.createdAt.isKnown) PlatformText(post.createdAt.relative, color = StatusComponentDefaults.secondaryColor, style = PlatformTheme.typography.caption, maxLines = 1)
            }
            item.presentation.message?.user?.let { user ->
                PlatformText("↻ " + user.name.innerText, color = StatusComponentDefaults.secondaryColor, style = PlatformTheme.typography.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TvParagraphPreview(body, textStyle, LocalTvPostParagraphSpacing.current, if (single) 300.dp else 220.dp)
            if (video != null) {
                PlatformText("OK: " + playLabel + " · " + postLabel + " (OK…)", color = StatusComponentDefaults.secondaryColor, style = PlatformTheme.typography.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (media != null) {
                BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val ratio = TvLanePolicy.previewAspectRatio(media.carouselAspectRatio)
                    val mediaWidth = minOf(maxWidth, (if (single) 260.dp else 200.dp) * ratio * LocalGlobalAppearance.current.tvMediaScale.coerceIn(0.5f, 1.3f))
                    Box(
                        Modifier.width(mediaWidth).aspectRatio(ratio)
                            .clip(RoundedCornerShape(8.dp)).background(Color.Black),
                    ) {
                        val preview = media.preview
                        // One stable poster always occupies the exact same box.
                        NetworkImage(preview, contentDescription = media.description, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        if (video != null) {
                            if (previewReady && focused && !scrolling && autoplay) {
                                PlatformVideoPlayer(
                                    media = video, contentDescription = media.description,
                                    modifier = Modifier.fillMaxSize(), muted = true,
                                    contentScale = ContentScale.Fit,
                                    loadingPlaceholder = {
                                        NetworkImage(preview, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                                    },
                                    errorContent = {
                                        NetworkImage(preview, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                                    },
                                )
                            } else {
                                MediaVideoBadge(modifier = Modifier.align(Alignment.Center)) {
                                    FAIcon(FontAwesomeIcons.Solid.CirclePlay, contentDescription = playLabel, modifier = Modifier.size(36.dp), tint = Color.White)
                                }
                            }
                            TvVideoDuration.format(video.durationMillis)?.let { duration ->
                                MediaVideoBadge(modifier = Modifier.align(Alignment.BottomEnd)) {
                                    PlatformText(duration, color = Color.White, style = PlatformTheme.typography.caption, maxLines = 1)
                                }
                            }
                        }
                        if (post.images.size > 1) {
                            MediaVideoBadge(modifier = Modifier.align(Alignment.TopEnd)) {
                                PlatformText("+" + (post.images.size - 1), color = Color.White, style = PlatformTheme.typography.caption)
                            }
                        }
                    }
                }
            }
        }
        if (menu) {
            PlatformDropdownMenu(expanded = true, onDismissRequest = { menu = false }) {
                PlatformDropdownMenuItem(text = { PlatformText(postLabel) }, onClick = { menu = false; openPost() })
                item.presentation.message?.user?.let { user ->
                    PlatformDropdownMenuItem(text = { PlatformText("↻ " + user.name.innerText) }, onClick = {
                        menu = false; user.onClicked.invoke(ClickContext(launcher = uri::openUri))
                    })
                }
            }
        }
    }
}
