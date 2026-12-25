package app.wingpad.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.wingpad.AppViewModel
import app.wingpad.ConnectOutcome
import app.wingpad.GameSearch
import app.wingpad.R
import app.wingpad.Settings
import app.wingpad.SettingsStore
import app.wingpad.core.DEFAULT_PORT
import app.wingpad.core.Endpoint
import app.wingpad.core.InputError
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(model: AppViewModel, settings: Settings, networkAllowed: Boolean, onAllowNetwork: () -> Unit) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    val width = Modifier.widthIn(max = 640.dp)
    val onPc by model.panelsOnPc.collectAsStateWithLifecycle()
    ConnectionPanel(model, settings, networkAllowed, onAllowNetwork, width)
    Panel(width, stringResource(R.string.game_setup)) { Text(stringResource(R.string.game_setup_steps)) }
    Panel(width, stringResource(R.string.operation)) {
        SwitchRow(R.string.auto_page, settings.autoPage, R.string.auto_page_hint) { on -> model.change { it.copy(autoPage = on) } }
        SwitchRow(
            R.string.share_layout, settings.shareLayout, if (onPc == null) R.string.share_layout_hint else R.string.share_layout_connected,
        ) { on -> model.change { it.copy(shareLayout = on) } }
        SwitchRow(R.string.keep_screen_on, settings.keepScreenOn) { on -> model.change { it.copy(keepScreenOn = on) } }
        SwitchRow(R.string.full_screen, settings.fullScreen, R.string.full_screen_hint) { on -> model.change { it.copy(fullScreen = on) } }
        SwitchRow(R.string.vibrate, settings.vibrate) { on -> model.change { it.copy(vibrate = on) } }
        SwitchRow(R.string.alert_sound_setting, settings.alertSound, R.string.alert_sound_hint) { on -> model.change { it.copy(alertSound = on) } }
        SwitchRow(R.string.alert_frame_setting, settings.alertFrame) { on -> model.change { it.copy(alertFrame = on) } }
        SwitchRow(R.string.banner_setting, settings.banner) { on -> model.change { it.copy(banner = on) } }
        if (settings.banner) BannerPicture(model)
        HoldTime(settings.holdMs) { ms -> model.change { it.copy(holdMs = ms) } }
    }
    Panel(width.padding(bottom = 12.dp), stringResource(R.string.about)) { Text(stringResource(R.string.about_text), color = Palette.dim) }
}

@Composable
private fun ConnectionPanel(
    model: AppViewModel,
    settings: Settings,
    networkAllowed: Boolean,
    onAllowNetwork: () -> Unit,
    modifier: Modifier,
) = Panel(modifier, stringResource(R.string.connection)) {
    var host by rememberSaveable(settings.endpoint) { mutableStateOf(settings.endpoint?.host.orEmpty()) }
    var port by rememberSaveable(settings.endpoint) { mutableStateOf("${settings.endpoint?.port ?: DEFAULT_PORT}") }
    // Not saveable: the passphrase must not end up in the saved state of the system.
    var passphrase by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var outcome by remember { mutableStateOf<ConnectOutcome>(ConnectOutcome.Saved) }
    val focus = LocalFocusManager.current
    val error = (outcome as? ConnectOutcome.Invalid)?.error
    val hostError = error.takeIf { it == InputError.HOST_EMPTY || it == InputError.HOST_INVALID || it == InputError.HOST_PUBLIC }
    val portError = error.takeIf { it == InputError.PORT_INVALID }
    val passphraseError = error.takeIf { it == InputError.PASSPHRASE_TOO_LONG || it == InputError.PASSPHRASE_NOT_ASCII }

    val search by model.search.collectAsStateWithLifecycle()
    LaunchedEffect(search) {
        // A single hit needs no choice. Nothing is saved before the player connects.
        (search as? GameSearch.Done)?.found?.singleOrNull()?.let { host = it.host }
    }

    DisposableEffect(Unit) { onDispose(model::forgetSearch) }

    HudOutlinedButton(stringResource(if (search == GameSearch.Running) R.string.search_running else R.string.search_pc)) {
        if (networkAllowed) model.searchGame(port) else onAllowNetwork()
    }
    (search as? GameSearch.Done)?.let { SearchResult(it.found) { found -> host = found.host } }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            host, { host = it }, Modifier.weight(1f),
            label = { Text(stringResource(R.string.host)) },
            placeholder = { Text(stringResource(R.string.host_hint)) },
            isError = hostError != null,
            supportingText = hostError?.let { { Text(stringResource(it.message())) } },
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri),
            singleLine = true,
        )
        OutlinedTextField(
            port, { port = it.filter(Char::isDigit).take(5) }, Modifier.width(96.dp),
            label = { Text(stringResource(R.string.port)) },
            isError = portError != null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
        )
    }
    portError?.let { Text(stringResource(it.message()), color = Palette.danger, style = MaterialTheme.typography.bodySmall) }
    OutlinedTextField(
        passphrase, { passphrase = it }, Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.passphrase)) },
        isError = passphraseError != null,
        supportingText = when {
            passphraseError != null -> ({ Text(stringResource(passphraseError.message())) })
            settings.passphrase != null -> ({ Text(stringResource(R.string.passphrase_saved)) })
            else -> null
        },
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            TextButton({ visible = !visible }) { Caps(stringResource(if (visible) R.string.hide else R.string.show)) }
        },
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
        singleLine = true,
    )
    if (outcome == ConnectOutcome.NotStored) Text(stringResource(R.string.error_not_stored), color = Palette.caution)
    Text(stringResource(R.string.security_note), color = Palette.dim, style = MaterialTheme.typography.bodySmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HudButton(stringResource(R.string.connect), {
            outcome = model.connect(host, port, passphrase)
            if (outcome !is ConnectOutcome.Invalid) {
                passphrase = ""
                visible = false
                focus.clearFocus()
            }
        })
        if (settings.endpoint != null) TextButton(model::forgetConnection) { Caps(stringResource(R.string.forget)) }
    }
    if (!settings.demo) TextButton({ model.setDemo(true) }) { Caps(stringResource(R.string.start_demo)) }
}

@Composable
private fun SearchResult(found: List<Endpoint>, onChoose: (Endpoint) -> Unit) = when (found.size) {
    0 -> Text(stringResource(R.string.search_nothing), color = Palette.caution, style = MaterialTheme.typography.bodyMedium)
    1 -> Text(stringResource(R.string.search_found, found.single().host), color = Palette.data, style = MaterialTheme.typography.bodyMedium)
    else -> Column {
        Text(stringResource(R.string.search_several), style = MaterialTheme.typography.bodyMedium)
        found.forEach { TextButton({ onChoose(it) }) { Text(it.host) } }
    }
}

@Composable
private fun SwitchRow(@StringRes label: Int, checked: Boolean, @StringRes hint: Int? = null, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).padding(vertical = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(stringResource(label))
        if (hint != null) Text(stringResource(hint), color = Palette.dim, style = MaterialTheme.typography.bodySmall)
    }
    Switch(checked, onCheckedChange = null)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BannerPicture(model: AppViewModel) = Column {
    val picture by model.bannerPicture.collectAsStateWithLifecycle()
    val failed by model.bannerFailed.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { chosen ->
        if (chosen != null) model.chooseBanner(chosen)
    }
    Text(stringResource(R.string.banner_hint), color = Palette.dim, style = MaterialTheme.typography.bodySmall)
    if (failed) Text(stringResource(R.string.banner_failed), color = Palette.danger, style = MaterialTheme.typography.bodySmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HudOutlinedButton(stringResource(R.string.banner_choose)) {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        if (picture != null) TextButton(model::clearBanner) { Caps(stringResource(R.string.banner_clear)) }
    }
}

@Composable
private fun HoldTime(holdMs: Int, onChange: (Int) -> Unit) = Column {
    val format = rememberFormat()
    var value by remember(holdMs) { mutableFloatStateOf(holdMs / 1000f) }
    val label = stringResource(R.string.hold_time, format.decimal(value))
    val range = SettingsStore.HOLD_RANGE_MS
    Text(label)
    Slider(
        value, { value = it }, Modifier.semantics { contentDescription = label },
        valueRange = range.first / 1000f..range.last / 1000f,
        steps = (range.last - range.first) / 500 - 1,
        onValueChangeFinished = { onChange((value * 2).roundToInt() * 500) },
    )
    Text(stringResource(R.string.hold_time_hint), color = Palette.dim, style = MaterialTheme.typography.bodySmall)
}

@StringRes
private fun InputError.message(): Int = when (this) {
    InputError.HOST_EMPTY -> R.string.error_host_empty
    InputError.HOST_INVALID -> R.string.error_host_invalid
    InputError.HOST_PUBLIC -> R.string.error_host_public
    InputError.PORT_INVALID -> R.string.error_port
    InputError.PASSPHRASE_TOO_LONG -> R.string.error_passphrase_long
    InputError.PASSPHRASE_NOT_ASCII -> R.string.error_passphrase_ascii
}
