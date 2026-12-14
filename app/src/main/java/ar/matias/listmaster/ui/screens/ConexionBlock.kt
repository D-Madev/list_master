package ar.matias.listmaster.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import ar.matias.listmaster.R
import ar.matias.listmaster.data.Conexion
import ar.matias.listmaster.data.sync.DIRECCION_LOCAL
import ar.matias.listmaster.ui.components.PrimaryButton
import ar.matias.listmaster.ui.components.SecondaryButton
import ar.matias.listmaster.ui.components.SurfaceBlock

/** Ajustes → Segundo Cerebro. Opcional; apagado por defecto. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConexionBlock(
    conexion: Conexion,
    sincronizando: Boolean,
    buscandoPc: Boolean,
    pcEncontradas: List<String>,
    onGuardar: (String, String) -> Unit,
    onActivar: (Boolean) -> Unit,
    onSincronizarAhora: () -> Unit,
    onBuscarPc: () -> Unit,
    onOlvidar: () -> Unit,
) {
    var url by remember(conexion.url) { mutableStateOf(conexion.url) }
    var token by remember(conexion.token) { mutableStateOf(conexion.token) }
    // Lo que se encuentra en la red se pasa al campo para que sólo haya que guardar.
    LaunchedEffect(pcEncontradas) { pcEncontradas.firstOrNull()?.let { if (url.isBlank()) url = it } }

    SurfaceBlock {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.connection_switch),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = conexion.activa,
                onCheckedChange = {
                    if (it) onGuardar(url, token)
                    onActivar(it)
                },
                enabled = conexion.activa || url.isNotBlank(),
            )
        }

        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text(stringResource(R.string.connection_address)) },
            placeholder = { Text(stringResource(R.string.connection_address_hint)) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = token,
            onValueChange = { token = it },
            label = { Text(stringResource(R.string.connection_token)) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(12.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SecondaryButton(
                text = stringResource(if (buscandoPc) R.string.connection_searching else R.string.connection_search),
                onClick = { if (!buscandoPc) onBuscarPc() },
            )
            SecondaryButton(
                text = stringResource(R.string.connection_local),
                onClick = { url = DIRECCION_LOCAL; onGuardar(url, token) },
            )
            SecondaryButton(
                text = stringResource(R.string.connection_save),
                onClick = { onGuardar(url, token) },
            )
        }

        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.connection_local_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        AnimatedVisibility(
            visible = pcEncontradas.isNotEmpty(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Column(modifier = Modifier.padding(top = 12.dp)) {
                Text(
                    text = stringResource(R.string.connection_found),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                pcEncontradas.forEach { encontrada ->
                    Text(
                        text = encontrada,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { url = encontrada; onGuardar(encontrada, token) }
                            .padding(vertical = 10.dp),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = conexion.activa,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Column(modifier = Modifier.padding(top = 16.dp)) {
                val estado = when {
                    conexion.ultimoError != null ->
                        stringResource(R.string.connection_error, conexion.ultimoError)
                    conexion.ultimaSync != null ->
                        stringResource(R.string.connection_last, conexion.ultimaSync.replace('T', ' ').substringBefore('.').removeSuffix("Z") + " UTC")
                    else -> stringResource(R.string.connection_never)
                }
                Text(
                    text = estado,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (conexion.ultimoError != null) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                PrimaryButton(
                    text = stringResource(if (sincronizando) R.string.connection_syncing else R.string.connection_sync_now),
                    onClick = { if (!sincronizando) onSincronizarAhora() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (conexion.activa || conexion.rev > 0) {
            TextButton(onClick = onOlvidar, modifier = Modifier.padding(top = 4.dp)) {
                Text(
                    text = stringResource(R.string.connection_forget),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
