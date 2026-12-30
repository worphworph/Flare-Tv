@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package dev.dimension.flare.ui.component.status

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.CirclePlay
import dev.dimension.flare.data.model.VideoAutoplay
import dev.dimension.flare.ui.component.FAIcon
import dev.dimension.flare.ui.component.LocalTimelineAppearance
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
 * fixed card dimensions and at most one reserved thumbnail. Opening the post
 * still uses the upstream click event and the complete original detail screen.
 */
@Composable
internal fun TvTimelineCard(
    item: UiTimelineV2.TimelinePostItem,
    requester: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val appearance = LocalTimelineAppearance.current
    val post = item.displayPost
    val uri = LocalUriHandler.current
    val single = !LocalMultipleColumns.current
    val scrolling = LocalIsScrollingInProgress.current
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
    LaunchedEffect(focused, scrolling, autoplay, media?.url, menu) {
        previewReady = false
        if (focused && !scrolling && autoplay && !menu && video != null) {
            delay(500L)
            previewReady = true
        }
    }
    val openPost = { post.onClicked.invoke(ClickContext(launcher = uri::openUri)) }
    val openVideo = { post.openMedia(mediaIndex, uri::openUri) }
    val postLabel = composeString(ComposeUiString.status_open_post)
    val playLabel = composeString(ComposeUiString.media_play_video)
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(TvLanePolicy.compactCardHeight(single).dp)
            .focusRequester(requester)
            .onFocusChanged { focused = it.isFocused }
            .clip(shape)
            .background(PlatformTheme.colorScheme.card)
            .border(if (focused) 2.dp else 1.dp, if (focused) PlatformTheme.colorScheme.primary else PlatformTheme.colorScheme.outline.copy(alpha = .30f), shape)
            .combinedClickable(
                onClickLabel = if (video != null) playLabel else postLabel,
                onClick = { if (video != null) openVideo() else openPost() },
                onLongClickLabel = postLabel,
                onLongClick = { menu = true },
            )
            .padding(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                post.user?.avatar?.let {
                    NetworkImage(it, contentDescription = null, modifier = Modifier.size(28.dp).clip(RoundedCornerShape(50)), contentScale = ContentScale.Crop)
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
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    PlatformText(body, style = PlatformTheme.typography.postBody, maxLines = if (media != null) 5 else 8, overflow = TextOverflow.Ellipsis)
                    if (video != null) {
                        PlatformText("OK: " + playLabel + " · " + postLabel + " (OK…)", color = StatusComponentDefaults.secondaryColor, style = PlatformTheme.typography.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (media != null) {
                    Box(Modifier.width(if (single) 220.dp else 145.dp).fillMaxHeight().clip(RoundedCornerShape(8.dp))) {
                        val preview = media.preview
                        // One stable poster always occupies the exact same box.
                        NetworkImage(preview, contentDescription = media.description, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        if (video != null) {
                            if (previewReady && focused && !scrolling && autoplay && !menu) {
                                PlatformVideoPlayer(
                                    media = video, contentDescription = media.description,
                                    modifier = Modifier.fillMaxSize(), muted = true,
                                    contentScale = ContentScale.Crop,
                                    loadingPlaceholder = {
                                        NetworkImage(preview, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                    },
                                    errorContent = {
                                        NetworkImage(preview, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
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
        // The full article, all attachments and reposter profile remain accessible.
        if (menu) {
            PlatformDropdownMenu(expanded = true, onDismissRequest = { menu = false }) {
                PlatformDropdownMenuItem(text = { PlatformText(postLabel) }, onClick = { menu = false; openPost() })
                if (video != null) PlatformDropdownMenuItem(text = { PlatformText(playLabel) }, onClick = { menu = false; openVideo() })
                item.presentation.message?.user?.let { user ->
                    PlatformDropdownMenuItem(text = { PlatformText("↻ " + user.name.innerText) }, onClick = {
                        menu = false; user.onClicked.invoke(ClickContext(launcher = uri::openUri))
                    })
                }
            }
        }
    }
}
