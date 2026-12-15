package com.vara.mediatracker.ui.m3e

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vara.mediatracker.R
import com.vara.mediatracker.data.TrackingLogic
import com.vara.mediatracker.data.model.CollectionEntity
import com.vara.mediatracker.data.model.CollectionItemEntity
import com.vara.mediatracker.di.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class CollectionChoice(
    val collection: CollectionEntity,
    val containsTitle: Boolean
)

/**
 * Add one title to the manual collections it belongs in.
 *
 * Collections had a card grid and no way to put anything in either grid or a collection.
 * This is the one missing link: membership is written through the same outbox as the
 * collection itself, so adding a title here survives the process and reaches the Mac.
 *
 * Smart collections are deliberately absent. Their membership is computed from rules
 * edited on the Mac; a checkbox here would be an edit that disappears on the next rules pass.
 */
@Composable
internal fun CollectionPickerSheet(
    container: AppContainer,
    mediaId: String,
    onDismiss: () -> Unit
) {
    var revision by remember { mutableIntStateOf(0) }
    var creating by remember { mutableStateOf(false) }
    val dao = container.database.collectionDao()

    val choices by produceState(emptyList<CollectionChoice>(), revision) {
        val live = runCatching { dao.getAllCollections() }.getOrDefault(emptyList())
            .filter { !it.isDeleted && !it.isSmart }
        val members = runCatching { dao.getAllCollectionItems() }.getOrDefault(emptyList())
            .filter { it.mediaId == mediaId && !it.isDeleted }
            .map { it.collectionId }
            .toSet()
        value = live.map { collection ->
            CollectionChoice(collection, collection.id in members)
        }
    }

    fun setMembership(choice: CollectionChoice, included: Boolean) {
        val now = TrackingLogic.isoNow()
        val row = CollectionItemEntity(
            collectionId = choice.collection.id,
            mediaId = mediaId,
            isDeleted = !included,
            updatedAt = now
        )
        container.appScope.launch {
            dao.upsertCollectionItems(listOf(row))
            withContext(Dispatchers.Main) { revision++ }
            runCatching { container.syncManager().pushCollectionItems(listOf(row)) }
        }
    }

    M3ESheet(
        onDismiss = onDismiss,
        footer = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { creating = true }) { Text(stringResource(R.string.collections_new)) }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_done)) }
            }
        }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.Bookmarks,
                contentDescription = null,
                tint = M3EColor.accent()
            )
            Spacer(Modifier.width(M3ESpacing.tightGap))
            Text(
                text = stringResource(R.string.collection_add_title),
                style = M3EType.sectionTitle(),
                color = M3EColor.text()
            )
        }
        Spacer(Modifier.height(M3ESpacing.tightGap))
        Text(
            text = stringResource(R.string.collection_add_hint),
            style = M3EType.rowSupporting(),
            color = M3EColor.textMuted()
        )
        Spacer(Modifier.height(M3ESpacing.cardGap))

        if (choices.isEmpty()) {
            Text(
                text = stringResource(R.string.collection_add_empty),
                style = M3EType.rowSupporting(),
                color = M3EColor.textMuted()
            )
        } else {
            choices.forEachIndexed { index, choice ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { setMembership(choice, !choice.containsTitle) }
                        .padding(vertical = M3ESpacing.tightGap),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = collectionEmoji(choice.collection.systemImage),
                        style = M3EType.rowTitle()
                    )
                    Spacer(Modifier.width(M3ESpacing.tightGap))
                    Text(
                        text = choice.collection.name,
                        style = M3EType.rowTitleStrong(),
                        color = M3EColor.text(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Checkbox(
                        checked = choice.containsTitle,
                        onCheckedChange = { setMembership(choice, it) }
                    )
                }
            }
        }

        Spacer(Modifier.height(M3ESpacing.cardGap))
        Text(
            text = stringResource(R.string.collection_smart_note),
            style = M3EType.rowSupporting(),
            color = M3EColor.textMuted()
        )
    }

    if (creating) {
        CreateCollectionDialog(
            onCreate = { name ->
                container.appScope.launch {
                    val now = TrackingLogic.isoNow()
                    val collection = CollectionEntity(
                        id = java.util.UUID.randomUUID().toString(),
                        name = name,
                        updatedAt = now
                    )
                    dao.upsertCollection(collection)
                    dao.upsertCollectionItems(
                        listOf(
                            CollectionItemEntity(
                                collectionId = collection.id,
                                mediaId = mediaId,
                                updatedAt = now
                            )
                        )
                    )
                    withContext(Dispatchers.Main) {
                        creating = false
                        revision++
                    }
                    runCatching { container.syncManager().pushCollections(listOf(collection)) }
                    runCatching {
                        container.syncManager().pushCollectionItems(
                            listOf(
                                CollectionItemEntity(
                                    collectionId = collection.id,
                                    mediaId = mediaId,
                                    updatedAt = now
                                )
                            )
                        )
                    }
                }
            },
            onDismiss = { creating = false }
        )
    }
}

@Composable
private fun CreateCollectionDialog(
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.collections_new)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap)) {
                Text(
                    text = stringResource(R.string.collection_new_hint),
                    style = M3EType.rowSupporting(),
                    color = M3EColor.textMuted()
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.field_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(name.trim()) },
                enabled = name.isNotBlank()
            ) { Text(stringResource(R.string.action_create)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } }
    )
}
