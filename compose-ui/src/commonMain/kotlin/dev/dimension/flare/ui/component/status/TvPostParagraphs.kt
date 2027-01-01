package dev.dimension.flare.ui.component.status

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.dimension.flare.ui.component.platform.PlatformText
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import dev.dimension.flare.ui.render.RenderContent
import dev.dimension.flare.ui.render.RenderRun
import dev.dimension.flare.ui.render.UiRichText
import kotlinx.collections.immutable.toImmutableList

private val emptyLines = Regex("\\n[\\t ]*\\n(?:[\\t ]*\\n)*")

public fun tvPreviewParagraphs(value: String): List<String> =
    value.replace("\r\n", "\n").replace('\r', '\n').trim().split(emptyLines)

internal fun tvPreviewAnnotatedText(value: String, fontSize: TextUnit, spacing: Float): AnnotatedString =
    buildAnnotatedString {
        tvPreviewParagraphs(value).forEachIndexed { index, paragraph ->
            if (index > 0) {
                append("\n")
                if (spacing > 0f && fontSize.isSp) {
                    withStyle(ParagraphStyle(lineHeight = (fontSize.value * spacing.coerceIn(0f, 1.5f)).sp)) {
                        append("\n")
                    }
                }
            }
            append(paragraph)
        }
    }

internal fun normalizeTvRichParagraphs(text: UiRichText): UiRichText {
    val blocks = mutableListOf<RenderContent>()
    for (block in text.renderRuns) {
        if (block !is RenderContent.Text) {
            blocks.add(block)
            continue
        }
        val runs = mutableListOf<RenderRun>()
        fun flush() {
            if (runs.isNotEmpty()) {
                blocks.add(block.copy(runs = runs.toImmutableList()))
                runs.clear()
            }
        }
        for (run in block.runs) {
            if (run !is RenderRun.Text) {
                runs.add(run)
                continue
            }
            val parts = run.text.replace("\r\n", "\n").replace('\r', '\n').split(emptyLines)
            parts.forEachIndexed { index, part ->
                if (index > 0) flush()
                if (part.isNotEmpty()) runs.add(run.copy(text = part))
            }
        }
        flush()
    }
    return text.copy(renderRuns = blocks.toImmutableList())
}


// One small cache per TV grid, including cards prepared by the lazy grid's existing prefetch.
internal val LocalTvPreviewTextMeasurer = staticCompositionLocalOf<TextMeasurer?> { null }

/** Use real gaps between paragraphs and actual remaining pixel height, not blank text lines. */
@Composable
internal fun TvParagraphPreview(value: String, style: TextStyle, spacing: Float, maxHeight: Dp, modifier: Modifier = Modifier, preferredHeight: Dp? = null) {
    val paragraphs = remember(value) { tvPreviewParagraphs(value).filter { it.isNotBlank() } }
    val textMeasurer = LocalTvPreviewTextMeasurer.current ?: rememberTextMeasurer(cacheSize = 8)
    val gap = with(LocalDensity.current) { if (style.fontSize.isSp) style.fontSize.toDp() * spacing.coerceIn(0f, 1.5f) else 0.dp }
    SubcomposeLayout(modifier) { constraints ->
        val width = constraints.maxWidth
        val cap = minOf(constraints.maxHeight, maxHeight.roundToPx().coerceAtLeast(0))
        val gapPx = gap.roundToPx()
        val children = mutableListOf<Pair<androidx.compose.ui.layout.Placeable, Int>>()
        var used = 0
        val linePx = (if (style.lineHeight.isSp) style.lineHeight.toPx().toInt() else 24.dp.roundToPx()).coerceAtLeast(1)
        val preferred = preferredHeight?.roundToPx()?.coerceIn(0, cap)
        val boundaryFloor = preferred?.let { (it - maxOf(linePx, (it * .12f).toInt())).coerceAtLeast(0) }
        for ((index, paragraph) in paragraphs.withIndex()) {
            val top = used + if (index == 0) 0 else gapPx
            val available = cap - top
            if (available <= 0) break
            val limit = Constraints(0, width, 0, available)
            // Never compose and lay out an entire off-screen paragraph just to find out
            // whether it fits. The 4dp lower estimate is deliberately conservative:
            // the actual height constraint remains the source of truth.
            val lineBudget = available / 4.dp.roundToPx().coerceAtLeast(1) + 2
            val measured = textMeasurer.measure(
                text = AnnotatedString(paragraph),
                style = style,
                overflow = TextOverflow.Ellipsis,
                maxLines = lineBudget,
                constraints = limit,
                skipCache = paragraph.length > 8192,
            )
            val naturalHeight = measured.size.height
            val fits = !measured.didOverflowHeight
            // Avoid starting another long paragraph when the previous full paragraph
            // already ends close to the media's lower edge.
            if (!fits && index > 0 && boundaryFloor != null && used >= boundaryFloor) {
                val lastTop = children.last().second
                val previousLineBudget = (cap - lastTop) / 4.dp.roundToPx().coerceAtLeast(1) + 2
                val previous = subcompose("end-${index - 1}") {
                    PlatformText(
                        paragraphs[index - 1] + "…",
                        style = style,
                        overflow = TextOverflow.Ellipsis,
                        maxLines = previousLineBudget,
                    )
                }.single().measure(Constraints(0, width, 0, cap - lastTop))
                children[children.lastIndex] = previous to lastTop
                used = lastTop + previous.height
                break
            }
            val naturalEnd = top + naturalHeight
            val stopAtBoundary = index < paragraphs.lastIndex && (
                (preferred != null && naturalEnd >= preferred) ||
                    naturalHeight + gapPx + linePx > available
                )
            val child = subcompose("visible-$index") {
                PlatformText(
                    text = if (fits && stopAtBoundary) "$paragraph…" else paragraph,
                    style = style,
                    overflow = if (fits && !stopAtBoundary) TextOverflow.Clip else TextOverflow.Ellipsis,
                    maxLines = lineBudget,
                )
            }.single().measure(limit)
            children.add(child to top)
            used = top + child.height
            if (!fits || stopAtBoundary) break
        }
        layout(width, used.coerceIn(constraints.minHeight, constraints.maxHeight)) {
            children.forEach { (child, y) -> child.placeRelative(0, y) }
        }
    }
}
