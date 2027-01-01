package dev.dimension.flare.ui.screen.settings

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.CircleInfo
import compose.icons.fontawesomeicons.solid.CircleUser
import compose.icons.fontawesomeicons.solid.Database
import compose.icons.fontawesomeicons.solid.Filter
import compose.icons.fontawesomeicons.solid.Gear
import compose.icons.fontawesomeicons.solid.Globe
import compose.icons.fontawesomeicons.solid.Language
import compose.icons.fontawesomeicons.solid.Newspaper
import compose.icons.fontawesomeicons.solid.Palette
import compose.icons.fontawesomeicons.solid.PhotoFilm
import compose.icons.fontawesomeicons.solid.PuzzlePiece
import compose.icons.fontawesomeicons.solid.Robot
import compose.icons.fontawesomeicons.solid.Sliders
import compose.icons.fontawesomeicons.solid.TableList
import dev.dimension.flare.BuildConfig
import dev.dimension.flare.R
import dev.dimension.flare.tv.TvDiagnosticSession
import dev.dimension.flare.ui.component.BackButton
import dev.dimension.flare.ui.component.FAIcon
import dev.dimension.flare.ui.component.FlareScaffold
import dev.dimension.flare.ui.component.FlareTopAppBar
import androidx.compose.foundation.background

private data class TvSettingsOption(val title: String, val subtitle: String?, val icon: ImageVector, val action: () -> Unit)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TvSettingsOverview(
    toAccounts: () -> Unit, toTabSettings: () -> Unit, toProxy: () -> Unit, toPlugins: () -> Unit,
    toAppearanceTheme: () -> Unit, toAppearanceLayout: () -> Unit, toAppearanceDisplay: () -> Unit,
    toAppearanceMedia: () -> Unit, toBehavior: () -> Unit, toStorage: () -> Unit, toAbout: () -> Unit,
    toColorSpace: () -> Unit, toLocalFilter: () -> Unit, toAiConfig: () -> Unit, toTranslationConfig: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val appearance = listOf(
        TvSettingsOption(stringResource(R.string.settings_appearance_theme_group_title), stringResource(R.string.settings_appearance_theme_group_subtitle), FontAwesomeIcons.Solid.Palette, toAppearanceTheme),
        TvSettingsOption(stringResource(R.string.settings_appearance_layout_group_title), stringResource(R.string.settings_appearance_layout_group_subtitle), FontAwesomeIcons.Solid.TableList, toAppearanceLayout),
        TvSettingsOption(stringResource(R.string.settings_appearance_display_group_title), stringResource(R.string.settings_appearance_display_group_subtitle), FontAwesomeIcons.Solid.Newspaper, toAppearanceDisplay),
        TvSettingsOption(stringResource(R.string.settings_appearance_media_group_title), stringResource(R.string.settings_appearance_media_group_subtitle), FontAwesomeIcons.Solid.PhotoFilm, toAppearanceMedia),
        TvSettingsOption(stringResource(R.string.settings_behavior_title), stringResource(R.string.settings_behavior_description), FontAwesomeIcons.Solid.Sliders, toBehavior),
    ) + if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) listOf(
        TvSettingsOption(stringResource(R.string.settings_language_title), stringResource(R.string.settings_language_description), FontAwesomeIcons.Solid.Language) {
            runCatching { context.startActivity(Intent(Settings.ACTION_APP_LOCALE_SETTINGS).apply { data = "package:${BuildConfig.APPLICATION_ID}".toUri() }) }
        },
    ) else emptyList()
    val account = listOf(
        TvSettingsOption(stringResource(R.string.settings_accounts_title), stringResource(R.string.settings_accounts_subtitle), FontAwesomeIcons.Solid.CircleUser, toAccounts),
        TvSettingsOption(stringResource(R.string.edit_tab_title), null, FontAwesomeIcons.Solid.TableList, toTabSettings),
        TvSettingsOption(stringResource(R.string.settings_local_filter_title), stringResource(R.string.settings_local_filter_description), FontAwesomeIcons.Solid.Filter, toLocalFilter),
        TvSettingsOption(stringResource(R.string.settings_storage_title), stringResource(R.string.settings_storage_subtitle), FontAwesomeIcons.Solid.Database, toStorage),
        TvSettingsOption(stringResource(R.string.settings_ai_config_title), stringResource(R.string.settings_ai_config_description), FontAwesomeIcons.Solid.Robot, toAiConfig),
        TvSettingsOption(stringResource(R.string.settings_translation_title), stringResource(R.string.settings_translation_description), FontAwesomeIcons.Solid.Language, toTranslationConfig),
        TvSettingsOption(stringResource(R.string.proxy_title), stringResource(R.string.proxy_settings_subtitle), FontAwesomeIcons.Solid.Globe, toProxy),
        TvSettingsOption(stringResource(R.string.settings_plugins_title), stringResource(R.string.settings_plugins_subtitle), FontAwesomeIcons.Solid.PuzzlePiece, toPlugins),
        TvSettingsOption(stringResource(R.string.settings_about_title), stringResource(R.string.settings_about_subtitle), FontAwesomeIcons.Solid.CircleInfo, toAbout),
    )
    val diagnostic = if (BuildConfig.APPLICATION_ID.endsWith(".tv")) {
        val diagnosticStatus = TvDiagnosticSession.pairingCode?.let { stringResource(R.string.tv_diagnostics_code, it) }
            ?: stringResource(if (TvDiagnosticSession.paired) R.string.tv_diagnostics_paired_status else R.string.tv_diagnostics_description)
        listOf(
            TvSettingsOption(stringResource(R.string.tv_diagnostics_accessibility), null, FontAwesomeIcons.Solid.Gear) { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
            TvSettingsOption(stringResource(if (TvDiagnosticSession.enabled) R.string.tv_diagnostics_stop else R.string.tv_diagnostics_start), diagnosticStatus, FontAwesomeIcons.Solid.Gear) {
                if (TvDiagnosticSession.enabled) TvDiagnosticSession.stop(context) else TvDiagnosticSession.start(context)
            },
        ) + (if (TvDiagnosticSession.paired) listOf(TvSettingsOption(stringResource(R.string.tv_diagnostics_forget_pairing), null, FontAwesomeIcons.Solid.Gear) { TvDiagnosticSession.forgetPairing(context) }) else emptyList()) +
            TvSettingsOption("Color Space", null, FontAwesomeIcons.Solid.CircleInfo, toColorSpace)
    } else emptyList()
    FlareScaffold(topBar = { FlareTopAppBar(title = { Text(stringResource(R.string.settings_title)) }, navigationIcon = { BackButton(onBack) }) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp).testTag("tv-settings-grid"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TvSettingsSection(stringResource(R.string.tv_settings_appearance), appearance)
            TvSettingsSection(stringResource(R.string.tv_settings_services), account)
            if (diagnostic.isNotEmpty()) TvSettingsSection(stringResource(R.string.tv_settings_diagnostics), diagnostic)
        }
    }
}

@Composable
private fun TvSettingsSection(title: String, entries: List<TvSettingsOption>) {
    Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    entries.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEach { entry ->
                var focused by remember(entry.title) { mutableStateOf(false) }
                val shape = RoundedCornerShape(12.dp)
                Row(
                    Modifier.weight(1f).heightIn(min = 76.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, shape)
                        .border(2.dp, if (focused) MaterialTheme.colorScheme.primary else Color.Transparent, shape)
                        .onFocusChanged { focused = it.isFocused }
                        .clickable(onClick = entry.action).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FAIcon(entry.icon, null, Modifier.size(24.dp))
                    Column(Modifier.weight(1f)) {
                        Text(entry.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        entry.subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
            if (pair.size == 1) Box(Modifier.weight(1f))
        }
    }
}
