package dev.dimension.flare.ui.component.status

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
