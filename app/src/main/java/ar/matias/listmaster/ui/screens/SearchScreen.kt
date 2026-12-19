package ar.matias.listmaster.ui.screens

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import ar.matias.listmaster.R
import ar.matias.listmaster.domain.SearchKind
import ar.matias.listmaster.domain.SearchResult
import ar.matias.listmaster.domain.buildSearchIndex
import ar.matias.listmaster.domain.matchRanges
import ar.matias.listmaster.domain.model.AppData
import ar.matias.listmaster.ui.components.CenteredEmpty
import ar.matias.listmaster.ui.components.ScreenTitle
import ar.matias.listmaster.ui.theme.LocalExtendedColors

@StringRes
private fun SearchKind.labelRes(): Int = when (this) {
    SearchKind.PROJECT -> R.string.search_kind_project
    SearchKind.LIST -> R.string.search_kind_list
    SearchKind.TASK -> R.string.search_kind_task
    SearchKind.ITEM -> R.string.search_kind_item
}

@DrawableRes
private fun SearchKind.iconRes(): Int = when (this) {
    SearchKind.PROJECT -> R.drawable.ic_folder
    SearchKind.LIST -> R.drawable.ic_list
    SearchKind.TASK -> R.drawable.ic_check_list
    SearchKind.ITEM -> R.drawable.ic_cart
}

@Composable
fun SearchScreen(
    data: AppData,
    onOpenResult: (SearchResult) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    val hasQuery = query.isNotBlank()
    // La barra sube al enfocar aunque todavía no haya texto: así el teclado no
    // tapa el campo y el movimiento se siente intencional desde el primer toque.
    val expanded = focused || hasQuery
    val index = remember(data) { buildSearchIndex(data) }
    val results = remember(index, query) { index.search(query) }
    val focusManager = LocalFocusManager.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val centeredTop = ((maxHeight - 230.dp) / 2f).coerceAtLeast(0.dp)
        val topSpace by animateDpAsState(
            targetValue = if (expanded) 0.dp else centeredTop,
            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
            label = "search-top-space",
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
        ) {
            Spacer(Modifier.height(topSpace))

            AnimatedVisibility(
                visible = !expanded,
                enter = fadeIn(tween(220)) + expandVertically(tween(280)),
                exit = fadeOut(tween(120)) + shrinkVertically(tween(180)),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = null,
                        modifier = Modifier.size(44.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.search_empty_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.height(16.dp))
                }
            }

            AnimatedVisibility(
                visible = expanded,
                enter = fadeIn(tween(220)) + expandVertically(tween(240)),
                exit = fadeOut(tween(100)) + shrinkVertically(tween(160)),
            ) {
                ScreenTitle(
                    text = stringResource(R.string.search_title),
                    modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
                )
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                placeholder = { Text(stringResource(R.string.search_placeholder)) },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.search_clear),
                            )
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    // Enter confirma la búsqueda y abre el primer resultado.
                    onSearch = {
                        focusManager.clearFocus()
                        results.firstOrNull()?.let(onOpenResult)
                    },
                ),
            )

            if (!hasQuery) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.search_empty_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            } else {
                Spacer(Modifier.height(16.dp))
                if (results.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        CenteredEmpty(
                            iconRes = R.drawable.ic_search,
                            title = stringResource(R.string.search_no_results),
                            body = stringResource(
                                R.string.search_no_results_body,
                                query.trim(),
                            ),
                            modifier = Modifier.padding(bottom = 64.dp),
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        items(results, key = { "${it.kind}-${it.id}" }) { result ->
                            SearchResultRow(
                                result = result,
                                query = query,
                                onClick = { onOpenResult(result) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    result: SearchResult,
    query: String,
    onClick: () -> Unit,
) {
    val extended = LocalExtendedColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick)
            .padding(12.dp),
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
                painter = painterResource(result.kind.iconRes()),
                contentDescription = null,
                modifier = Modifier.size(21.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(result.kind.labelRes()).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = breadcrumb(result, query),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun breadcrumb(result: SearchResult, query: String): androidx.compose.ui.text.AnnotatedString {
    val pieces = result.segments.filter { it.label == null && it.text.isNotBlank() }
    val highlight = SpanStyle(
        background = MaterialTheme.colorScheme.primaryContainer,
        fontWeight = FontWeight.SemiBold,
    )
    return buildAnnotatedString {
        pieces.forEachIndexed { index, segment ->
            if (index > 0) {
                withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                    append(" › ")
                }
            }
            val start = length
            val isValue = segment.value || index == pieces.lastIndex
            if (isValue) {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                    append(segment.text)
                }
            } else {
                withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                    append(segment.text)
                }
            }
            matchRanges(segment.text, query).forEach { range ->
                addStyle(
                    highlight,
                    start + range.first,
                    start + range.last + 1,
                )
            }
        }
    }
}
