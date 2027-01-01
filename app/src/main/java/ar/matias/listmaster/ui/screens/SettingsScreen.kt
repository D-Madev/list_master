package ar.matias.listmaster.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import ar.matias.listmaster.BuildConfig
import ar.matias.listmaster.R
import ar.matias.listmaster.data.Conexion
import ar.matias.listmaster.data.Recordatorios
import ar.matias.listmaster.data.RespaldoAuto
import ar.matias.listmaster.domain.BackupPolicy
import ar.matias.listmaster.domain.RelativeTime
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import java.time.Instant
import ar.matias.listmaster.data.ThemeMode
import ar.matias.listmaster.data.remote.WebSession
import ar.matias.listmaster.ui.components.PrimaryButton
import ar.matias.listmaster.ui.components.ScreenTitle
import ar.matias.listmaster.ui.components.SecondaryButton
import ar.matias.listmaster.ui.components.SectionHeader
import ar.matias.listmaster.ui.components.SurfaceBlock
import ar.matias.listmaster.ui.theme.LocalExtendedColors
import kotlinx.coroutines.delay

@Composable
fun SettingsScreen(
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    trashCount: Int,
    onOpenTrash: () -> Unit,
    webSession: WebSession.Snapshot?,
    onStartWebSession: (Int) -> Unit,
    onStopWebSession: () -> Unit,
    modifier: Modifier = Modifier,
    showProjectCover: Boolean = true,
    onShowProjectCoverChange: (Boolean) -> Unit = {},
    conexion: Conexion = Conexion(),
    sincronizando: Boolean = false,
    buscandoPc: Boolean = false,
    pcEncontradas: List<String> = emptyList(),
    onGuardarConexion: (String, String) -> Unit = { _, _ -> },
    onActivarConexion: (Boolean) -> Unit = {},
    onSincronizarAhora: () -> Unit = {},
    onBuscarPc: () -> Unit = {},
    onOlvidarConexion: () -> Unit = {},
    recordatorios: Recordatorios = Recordatorios(),
    onRecordatoriosChange: (Boolean, Int) -> Unit = { _, _ -> },
    respaldoAuto: RespaldoAuto = RespaldoAuto(),
    onElegirCarpetaRespaldo: () -> Unit = {},
    onRespaldoActivo: (Boolean) -> Unit = {},
    onRespaldoConservar: (Int) -> Unit = {},
    onRespaldarAhora: () -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        ScreenTitle(
            text = stringResource(R.string.settings_title),
            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
        )

        SectionHeader(
            text = stringResource(R.string.settings_theme),
            modifier = Modifier.padding(top = 16.dp),
        )
        Text(
            text = stringResource(R.string.settings_theme_help),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp),
        )
        SurfaceBlock {
            ThemeRow(
                iconRes = R.drawable.ic_sun,
                label = stringResource(R.string.settings_theme_light),
                selected = themeMode == ThemeMode.LIGHT,
                onClick = { onThemeChange(ThemeMode.LIGHT) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ThemeRow(
                iconRes = R.drawable.ic_moon,
                label = stringResource(R.string.settings_theme_dark),
                selected = themeMode == ThemeMode.DARK,
                onClick = { onThemeChange(ThemeMode.DARK) },
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ThemeRow(
                iconRes = R.drawable.ic_phone,
                label = stringResource(R.string.settings_theme_system),
                selected = themeMode == ThemeMode.SYSTEM,
                onClick = { onThemeChange(ThemeMode.SYSTEM) },
            )
        }

        SectionHeader(
            text = stringResource(R.string.settings_covers),
            modifier = Modifier.padding(top = 24.dp),
        )
        Text(
            text = stringResource(R.string.settings_covers_help),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp),
        )
        SurfaceBlock {
            CoverVisibilityRow(
                show = showProjectCover,
                onChange = onShowProjectCoverChange,
            )
        }

        SectionHeader(
            text = stringResource(R.string.settings_reminders),
            modifier = Modifier.padding(top = 24.dp),
        )
        Text(
            text = stringResource(R.string.settings_reminders_help),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp),
        )
        RemindersBlock(recordatorios = recordatorios, onChange = onRecordatoriosChange)

        SectionHeader(
            text = stringResource(R.string.settings_data),
            modifier = Modifier.padding(top = 24.dp),
        )
        Text(
            text = stringResource(R.string.settings_data_help),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp),
        )
        SurfaceBlock {
            DataRow(
                iconRes = R.drawable.ic_download,
                title = stringResource(R.string.action_export),
                body = stringResource(R.string.settings_export_help),
                onClick = onExport,
            )
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            DataRow(
                iconRes = R.drawable.ic_upload,
                title = stringResource(R.string.action_import),
                body = stringResource(R.string.settings_import_help),
                onClick = onImport,
            )
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            DataRow(
                iconRes = R.drawable.ic_delete,
                title = stringResource(R.string.settings_trash),
                body = if (trashCount == 0) {
                    stringResource(R.string.settings_trash_empty)
                } else {
                    stringResource(R.string.settings_trash_count, trashCount)
                },
                onClick = onOpenTrash,
            )
        }

        SectionHeader(
            text = stringResource(R.string.settings_auto_backup),
            modifier = Modifier.padding(top = 24.dp),
        )
        Text(
            text = stringResource(R.string.settings_auto_backup_help),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp),
        )
        AutoBackupBlock(
            respaldo = respaldoAuto,
            onElegirCarpeta = onElegirCarpetaRespaldo,
            onActivo = onRespaldoActivo,
            onConservar = onRespaldoConservar,
            onAhora = onRespaldarAhora,
        )

        SectionHeader(
            text = stringResource(R.string.settings_web_session),
            modifier = Modifier.padding(top = 24.dp),
        )
        Text(
            text = stringResource(R.string.settings_web_session_help),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp),
        )
        WebSessionBlock(
            session = webSession,
            onStart = onStartWebSession,
            onStop = onStopWebSession,
        )

        SectionHeader(
            text = stringResource(R.string.settings_connection),
            modifier = Modifier.padding(top = 24.dp),
        )
        Text(
            text = stringResource(R.string.settings_connection_help),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp),
        )
        SyncStatusCard(
            conexion = conexion,
            sincronizando = sincronizando,
            modifier = Modifier.padding(bottom = 12.dp),
        )
        ConexionBlock(
            conexion = conexion,
            sincronizando = sincronizando,
            buscandoPc = buscandoPc,
            pcEncontradas = pcEncontradas,
            onGuardar = onGuardarConexion,
            onActivar = onActivarConexion,
            onSincronizarAhora = onSincronizarAhora,
            onBuscarPc = onBuscarPc,
            onOlvidar = onOlvidarConexion,
        )

        SectionHeader(
            text = stringResource(R.string.settings_about),
            modifier = Modifier.padding(top = 24.dp),
        )
        SurfaceBlock {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.settings_about_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.settings_made),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.settings_offline),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(32.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WebSessionBlock(
    session: WebSession.Snapshot?,
    onStart: (Int) -> Unit,
    onStop: () -> Unit,
) {
    var duration by rememberSaveable { mutableIntStateOf(30) }
    SurfaceBlock {
        if (session == null) {
            Text(
                text = stringResource(R.string.web_session_duration),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DurationOption(15, duration, stringResource(R.string.web_session_15)) { duration = it }
                DurationOption(30, duration, stringResource(R.string.web_session_30)) { duration = it }
                DurationOption(60, duration, stringResource(R.string.web_session_60)) { duration = it }
                DurationOption(120, duration, stringResource(R.string.web_session_120)) { duration = it }
                DurationOption(0, duration, stringResource(R.string.web_session_unlimited)) { duration = it }
            }
            Spacer(Modifier.height(16.dp))
            PrimaryButton(
                text = stringResource(R.string.web_session_start),
                onClick = { onStart(duration) },
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            WebSessionActive(session = session, onStop = onStop)
        }
    }
}

@Composable
private fun DurationOption(
    minutes: Int,
    selected: Int,
    label: String,
    onSelect: (Int) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val isSelected = minutes == selected
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (isSelected) scheme.primary else LocalExtendedColors.current.surfaceAlt)
            .clickable { onSelect(minutes) }
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (isSelected) scheme.onPrimary else scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun WebSessionActive(session: WebSession.Snapshot, onStop: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    val remaining by produceState<Long?>(initialValue = session.remainsMillis(), key1 = session.expiresAt) {
        // Sin límite no hay cuenta regresiva: queda abierta hasta cerrarla.
        if (session.expiresAt == null) return@produceState
        while (true) {
            delay(1_000)
            val next = session.remainsMillis() ?: break
            value = next
            if (next <= 0) break
        }
    }

    Text(
        text = stringResource(R.string.web_session_link_help),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(8.dp))
    SelectionContainer {
        Text(
            text = session.url,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.web_session_code, session.code),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        val remainingText = when {
            remaining == null -> stringResource(R.string.web_session_no_limit)
            remaining!! > 60_000 -> stringResource(
                R.string.web_session_remaining_minutes,
                (remaining!! / 60_000).toInt() + 1,
            )

            else -> stringResource(R.string.web_session_remaining_soon)
        }
        Text(
            text = remainingText,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SecondaryButton(
            text = if (copied) {
                stringResource(R.string.web_session_copied)
            } else {
                stringResource(R.string.web_session_copy)
            },
            onClick = {
                clipboard.setText(AnnotatedString(session.url))
                copied = true
            },
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onStop, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.web_session_stop))
        }
    }
}

@Composable
private fun ThemeRow(
    @DrawableRes iconRes: Int,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(LocalExtendedColors.current.surfaceAlt),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun CoverVisibilityRow(
    show: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable { onChange(!show) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(LocalExtendedColors.current.surfaceAlt),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_star),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.settings_show_cover),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(
                    if (show) {
                        R.string.settings_show_cover_on
                    } else {
                        R.string.settings_show_cover_off
                    },
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = show,
            onCheckedChange = onChange,
        )
    }
}

@Composable
private fun DataRow(
    @DrawableRes iconRes: Int,
    title: String,
    body: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(LocalExtendedColors.current.surfaceAlt),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Cómo va la sincronización de un vistazo: punto de color, estado y hace cuánto anduvo. */
@Composable
private fun SyncStatusCard(
    conexion: Conexion,
    sincronizando: Boolean,
    modifier: Modifier = Modifier,
) {
    // El «hace X min» se refresca solo mientras la pantalla está abierta.
    val now by produceState(Instant.now()) {
        while (true) {
            delay(15_000)
            value = Instant.now()
        }
    }
    val extended = LocalExtendedColors.current
    val scheme = MaterialTheme.colorScheme
    val hace = RelativeTime.formatIso(conexion.ultimaSync, now)
    val (color, texto) = when {
        !conexion.activa -> extended.neutral to stringResource(R.string.sync_status_off)
        sincronizando -> scheme.primary to stringResource(R.string.sync_status_running)
        conexion.ultimoError != null ->
            extended.danger to stringResource(R.string.sync_status_error, conexion.ultimoError)
        hace != null -> extended.success to stringResource(R.string.sync_status_ok, hace)
        else -> extended.warning to stringResource(R.string.sync_status_never)
    }
    SurfaceBlock(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).background(color, CircleShape))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = texto,
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onSurface,
                )
                if (conexion.activa && conexion.ultimoError != null && hace != null && !sincronizando) {
                    Text(
                        text = stringResource(R.string.sync_status_error_since, hace),
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RemindersBlock(
    recordatorios: Recordatorios,
    onChange: (Boolean, Int) -> Unit,
) {
    var pickingTime by remember { mutableStateOf(false) }
    SurfaceBlock {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable { onChange(!recordatorios.activos, recordatorios.minutos) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.reminders_switch),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = recordatorios.activos,
                onCheckedChange = { onChange(it, recordatorios.minutos) },
            )
        }
        if (recordatorios.activos) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable { pickingTime = true },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.reminders_time),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "%02d:%02d".format(recordatorios.minutos / 60, recordatorios.minutos % 60),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
    if (pickingTime) {
        val state = rememberTimePickerState(
            initialHour = recordatorios.minutos / 60,
            initialMinute = recordatorios.minutos % 60,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { pickingTime = false },
            title = { Text(stringResource(R.string.reminders_time)) },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    pickingTime = false
                    onChange(true, state.hour * 60 + state.minute)
                }) { Text(stringResource(R.string.time_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { pickingTime = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AutoBackupBlock(
    respaldo: RespaldoAuto,
    onElegirCarpeta: () -> Unit,
    onActivo: (Boolean) -> Unit,
    onConservar: (Int) -> Unit,
    onAhora: () -> Unit,
) {
    val now by produceState(Instant.now()) {
        while (true) {
            delay(30_000)
            value = Instant.now()
        }
    }
    val tieneCarpeta = respaldo.carpeta != null
    SurfaceBlock {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clickable(enabled = tieneCarpeta) { onActivo(!respaldo.activo) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.auto_backup_switch),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = respaldo.activo && tieneCarpeta,
                enabled = tieneCarpeta,
                onCheckedChange = onActivo,
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.auto_backup_folder),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = respaldo.carpeta?.let { android.net.Uri.decode(it).substringAfterLast(':') }
                ?: stringResource(R.string.auto_backup_folder_none),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        SecondaryButton(
            text = stringResource(if (tieneCarpeta) R.string.auto_backup_change else R.string.auto_backup_choose),
            onClick = onElegirCarpeta,
            modifier = Modifier.fillMaxWidth(),
        )
        if (tieneCarpeta) {
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.auto_backup_keep),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BackupPolicy.KEEP_OPTIONS.forEach { n ->
                    DurationOption(n, respaldo.conservar, n.toString()) { onConservar(it) }
                }
            }
            Spacer(Modifier.height(12.dp))
            val hace = RelativeTime.formatIso(respaldo.ultimo, now)
            Text(
                text = when {
                    respaldo.error != null -> stringResource(R.string.auto_backup_error, respaldo.error)
                    hace != null -> stringResource(R.string.auto_backup_last, hace)
                    else -> stringResource(R.string.auto_backup_never)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (respaldo.error != null) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            SecondaryButton(
                text = stringResource(R.string.auto_backup_now),
                onClick = onAhora,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
