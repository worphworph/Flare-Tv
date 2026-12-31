package dev.dimension.flare.ui.screen.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.rememberSliderState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.dimension.flare.R

@Composable
internal fun TvColorSampler(initial: Color, onColor: (Color) -> Unit) {
    val initialHsv = remember(initial) { FloatArray(3).also { android.graphics.Color.colorToHSV(initial.toArgb(), it) } }
    var hue by remember(initial) { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember(initial) { mutableFloatStateOf(initialHsv[1]) }
    var brightness by remember(initial) { mutableFloatStateOf(initialHsv[2]) }
    val chosen = Color.hsv(hue, saturation, brightness)
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { first.requestFocus() } }
    Column(Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().height(32.dp).background(chosen, RoundedCornerShape(6.dp)).testTag("tv-color-preview"))
        // The original HSV precision remains available below the quick swatches.
        (0 until 18).chunked(6).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { index ->
                    val sampleHue = (index % 6) * 60f + if (index / 6 == 1) 30f else 0f
                    val sampleSat = if (index / 6 == 2) 0.42f else 0.78f
                    val sampleVal = if (index / 6 == 2) 1f else 0.92f
                    val color = Color.hsv(sampleHue, sampleSat, sampleVal)
                    var focused by remember { mutableStateOf(false) }
                    val shape = RoundedCornerShape(8.dp)
                    Box(Modifier.weight(1f).height(32.dp)
                        .then(if (index == 0) Modifier.focusRequester(first) else Modifier)
                        .onFocusChanged { focused = it.isFocused }
                        .background(color, shape)
                        .border(if (focused) 3.dp else 1.dp, if (focused) MaterialTheme.colorScheme.onSurface else Color.Transparent, shape)
                        .testTag("tv-color-swatch-$index")
                        .semantics { contentDescription = "#%06X".format(color.toArgb() and 0xFFFFFF) }
                        .clickable { hue = sampleHue; saturation = sampleSat; brightness = sampleVal; onColor(color) },
                    )
                }
            }
        }
        TvColorSlider(stringResource(R.string.tv_color_hue), hue, 0f..359f) { hue = it; onColor(Color.hsv(hue, saturation, brightness)) }
        TvColorSlider(stringResource(R.string.tv_color_saturation), saturation, 0f..1f) { saturation = it; onColor(Color.hsv(hue, saturation, brightness)) }
        TvColorSlider(stringResource(R.string.tv_color_brightness), brightness, 0f..1f) { brightness = it; onColor(Color.hsv(hue, saturation, brightness)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TvColorSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    val sliderState = rememberSliderState(value = value.coerceIn(range), trackRange = range)
    LaunchedEffect(value) { if (sliderState.value != value) sliderState.value = value.coerceIn(range) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(0.32f), style = MaterialTheme.typography.bodySmall)
        Slider(state = sliderState, onValueChange = { sliderState.value = it; onChange(it) }, onValueChangeFinished = { onChange(sliderState.value) }, modifier = Modifier.weight(0.68f).semantics { contentDescription = label })
    }
}
