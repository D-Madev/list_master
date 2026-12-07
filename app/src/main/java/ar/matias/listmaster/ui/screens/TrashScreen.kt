package ar.matias.listmaster.ui.screens

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ar.matias.listmaster.R
import ar.matias.listmaster.domain.model.TRASH_RETENTION_DAYS
import ar.matias.listmaster.domain.model.TrashEntry
import ar.matias.listmaster.domain.model.TrashKind
import ar.matias.listmaster.ui.components.CenteredEmpty
import ar.matias.listmaster.ui.components.DetailHeader
import ar.matias.listmaster.ui.theme.LocalExtendedColors

@StringRes
private fun TrashKind.labelRes(): Int = when (this) {
    TrashKind.PROJECT -> R.string.search_kind_project
    TrashKind.LIST -> R.string.search_kind_list
    TrashKind.TASK -> R.string.search_kind_task
    TrashKind.ITEM -> R.string.search_kind_item
}

@DrawableRes
private fun TrashKind.iconRes(): Int = when (this) {
    TrashKind.PROJECT -> R.drawable.ic_folder
    TrashKind.LIST -> R.drawable.ic_list
    TrashKind.TASK -> R.drawable.ic_check_list
    TrashKind.ITEM -> R.drawable.ic_cart
}

@Composable
fun TrashScreen(
    entries: List<TrashEntry>,
    onBack: () -> Unit,
    onRestore: (String) -> Unit,
    onDelete: (String) -> Unit,
    onEmpty: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var emptyConfirm by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<TrashEntry?>(null) }

    Column(modifier = modifier.fillMaxSize()) {
        DetailHeader(
            title = stringResource(R.string.trash_title),
            onBack = onBack,
            modifier = Modifier.padding(horizontal = 8.dp),
        )

        if (entries.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp),
                contentAlignment = Alignment.Center,
            ) {
                CenteredEmpty(
                    iconRes = R.drawable.ic_delete,
                    title = stringResource(R.string.trash_empty_title),
                    body = stringResource(R.string.trash_empty_body, TRASH_RETENTION_DAYS.toInt()),
                    modifier = Modifier.padding(bottom = 64.dp),
                )
            }
        } else {
            Text(
                text = stringResource(
                    R.string.trash_help,
                    TRASH_RETENTION_DAYS.toInt(),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 12.dp,
                    bottom = 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(entries, key = { it.id }) { entry ->
                    TrashRow(
                        entry = entry,
                        onRestore = { onRestore(entry.id) },
                        onDelete = { pendingDelete = entry },
                    )
                }
                item(key = "empty-action") {
                    TextButton(
                        onClick = { emptyConfirm = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.trash_empty_action),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }

    if (emptyConfirm) {
        AlertDialog(
            onDismissRequest = { emptyConfirm = false },
            title = { Text(stringResource(R.string.trash_empty_confirm_title)) },
            text = { Text(stringResource(R.string.trash_empty_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        emptyConfirm = false
                        onEmpty()
                    },
                ) {
                    Text(stringResource(R.string.trash_empty_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { emptyConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    pendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(stringResource(R.string.trash_delete_confirm_title)) },
            text = { Text(stringResource(R.string.trash_delete_confirm_body, entry.title)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        onDelete(entry.id)
                    },
                ) {
                    Text(stringResource(R.string.trash_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun TrashRow(
    entry: TrashEntry,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    val extended = LocalExtendedColors.current
    val days = entry.daysLeft()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(extended.surfaceAlt),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(entry.kind.iconRes()),
                contentDescription = null,
                modifier = Modifier.size(21.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(entry.kind.labelRes()).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = entry.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
            )
            Text(
                text = if (days <= 1) {
                    stringResource(R.string.trash_last_day)
                } else {
                    stringResource(R.string.trash_days_left, days.toInt())
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onRestore) {
            Text(stringResource(R.string.trash_restore))
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Outlined.Delete,
                contentDescription = stringResource(R.string.trash_delete),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
