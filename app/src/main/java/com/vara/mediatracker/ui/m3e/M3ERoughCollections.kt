package com.vara.mediatracker.ui.m3e

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vara.mediatracker.R
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.vara.mediatracker.data.TrackingLogic
import com.vara.mediatracker.data.model.CollectionEntity
import com.vara.mediatracker.data.model.CollectionItemEntity
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.data.model.SmartRules
import com.vara.mediatracker.di.AppContainer
import com.vara.mediatracker.ui.common.AppToast
import com.vara.mediatracker.ui.common.LibraryCore
import com.vara.mediatracker.ui.theme.AppTextStyles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Collections, in the [M3E] vocabulary.
 *
 * A two-column grid of tonal cards, each showing a cover strip from the titles it holds, its name
 * and how many it contains. Smart collections are marked, because Material's colour tactic is
 * about telling you something the label does not — and "this one keeps itself up to date" is
 * exactly that.
 *
 * Tapping a card opens what it holds. A manual collection lists its members; a smart one is
 * evaluated against its rules, which is also what its count has to be: counting stored member rows
 * for a smart collection counted nothing, because a smart collection has none.
 */
@Composable
internal fun M3ERoughCollections(
    container: AppContainer,
    core: LibraryCore,
    snackbar: SnackbarHostState,
    onOpenList: (String, List<MediaItemEntity>, ListSubtitle, ListLayout) -> Unit = { _, _, _, _ -> },
    /** False when embedded in the Hub, which supplies its own header. */
    showHeader: Boolean = true
) {
    // A cold start renders the empty state before Room answers — "0 titles", "Your library is up
    // to date" — which reads as an empty library rather than a loading one.
    if (!core.loaded) {
        M3ESkeleton()
        return
    }

    val library = core.items
    var creating by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<CollectionEntity?>(null) }
    val dao = container.database.collectionDao()
    // Flows, not a one-shot read plus a manual bump. A membership added from a title's
    // sheet — or pulled from the Mac while this screen is composed — has to update the
    // card's count and covers without leaving and reopening Collections.
    val collections by dao.observeCollections()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val members by dao.observeAllItems()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val live = remember(collections) { collections.filter { !it.isDeleted } }
    val smart = remember(live) { live.filter { it.isSmart } }
    val mine = remember(live) { live.filterNot { it.isSmart } }

    val badgeLabels = remember(core) { core.badges.mapValues { it.value.badge.label } }
    val itemsById = remember(library) { library.associateBy { it.id } }

    // Smart membership is evaluated from the rule set the Mac wrote; manual membership is the
    // stored rows. Both end up as titles, so a card, its count and its covers all agree.
    //
    // Computed once for every collection, not per card. A smart collection runs its rules over the
    // whole library, and this used to be called from inside items(), so the list did
    // collections × titles of rule matching on every recomposition. Manual rows are grouped once
    // for the same reason.
    val membership: Map<String, List<MediaItemEntity>> = remember(live, library, badgeLabels, members, itemsById) {
        val rowsByCollection = members
            .filterNot { it.isDeleted }
            .groupBy({ it.collectionId }, { it.mediaId })
        live.associate { collection ->
            val titles = if (collection.isSmart) {
                val rules = SmartRules.decode(collection.smartRules)
                library.filter { SmartRules.matches(it, badgeLabels[it.id], rules) }
            } else {
                rowsByCollection[collection.id].orEmpty().mapNotNull { itemsById[it] }
            }
            collection.id to titles
        }
    }

    fun membersOf(collection: CollectionEntity): List<MediaItemEntity> =
        membership[collection.id].orEmpty()

    val resources = LocalResources.current

    GridScaffold(
        title = stringResource(R.string.collections_title),
        eyebrow = pluralStringResource(R.plurals.collections_count, live.size, live.size),
        columns = 2,
        header = showHeader
    ) {

        if (live.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(
                    title = stringResource(R.string.collections_empty_title),
                    body = stringResource(R.string.collections_empty_body),
                    action = {
                        Button(onClick = { creating = true }) { Text(stringResource(R.string.collections_new)) }
                    }
                )
            }
        }

        if (live.isNotEmpty()) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                M3ESectionHeader(
                    stringResource(R.string.collections_smart_header, smart.size),
                    icon = Icons.Default.AutoAwesome,
                    tint = M3EColor.accent()
                )
            }
        }
        if (smart.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = stringResource(R.string.collections_none_yet),
                    style = M3EType.rowSupporting(),
                    color = M3EColor.textMuted()
                )
            }
        } else {
            items(smart, key = { "smart_${it.id}" }) { collection ->
                val titles = membersOf(collection)
                CollectionCard(
                    name = collection.name,
                    count = titles.size,
                    covers = titles.take(3).map { it.posterUrl },
                    icon = collectionEmoji(collection.systemImage),
                    tint = collectionTint(titles),
                    isSmart = true,
                    onMore = { editing = collection },
                    onClick = { onOpenList(collection.name, titles, ListSubtitle.None, ListLayout.Grid) }
                )
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Spacer(Modifier.height(M3ESpacing.tightGap))
                M3ESectionHeader(
                    stringResource(R.string.collections_your_header, mine.size),
                    icon = Icons.Default.Bookmark,
                    tint = M3EColor.positive(),
                    trailing = {
                        TextButton(onClick = { creating = true }) {
                            Text(stringResource(R.string.collections_new_short), style = M3EType.action())
                        }
                    }
                )
            }
        }
        if (mine.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = stringResource(R.string.collections_none_yet),
                    style = M3EType.rowSupporting(),
                    color = M3EColor.textMuted()
                )
            }
        } else {
            items(mine, key = { "mine_${it.id}" }) { collection ->
                val titles = membersOf(collection)
                CollectionCard(
                    name = collection.name,
                    count = titles.size,
                    covers = titles.take(3).map { it.posterUrl },
                    icon = collectionEmoji(collection.systemImage),
                    tint = collectionTint(titles),
                    isSmart = false,
                    onMore = { editing = collection },
                    onClick = { onOpenList(collection.name, titles, ListSubtitle.None, ListLayout.Grid) }
                )
            }
        }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Spacer(Modifier.height(LocalNavClearance.current))
        }
    }

    if (creating || editing != null) {
        CollectionEditorSheet(
            collection = editing,
            onDismiss = {
                creating = false
                editing = null
            },
            onSave = { name, icon ->
                val now = TrackingLogic.isoNow()
                val dao = container.database.collectionDao()
                val target = editing
                // The sheet can close while Room or the cloud is answering. The write sequence
                // belongs to the app, not to the composable that requested it.
                container.appScope.launch {
                    val entity = target?.let { existing ->
                        // Re-read before writing: the sheet was opened with a snapshot, and a
                        // cloud pull may have changed the rules or pin state while it was up.
                        (dao.getCollection(existing.id) ?: existing).copy(
                            name = name,
                            systemImage = icon,
                            updatedAt = now
                        )
                    } ?: CollectionEntity(
                        id = java.util.UUID.randomUUID().toString(),
                        name = name,
                        systemImage = icon,
                        updatedAt = now
                    )
                    dao.upsertCollection(entity)
                    runCatching { container.syncManager().pushCollections(listOf(entity)) }
                    withContext(Dispatchers.Main) {
                        creating = false
                        editing = null
                    }
                }
            },
            onDelete = { collection ->
                val now = TrackingLogic.isoNow()
                val dao = container.database.collectionDao()
                container.appScope.launch {
                    dao.softDelete(collection.id, now)
                    // Push the tombstone immediately; the next sync would do it too, but the
                    // collection should disappear from the other device now.
                    runCatching {
                        container.syncManager().pushCollections(
                            listOf(collection.copy(isDeleted = true, updatedAt = now))
                        )
                    }
                    withContext(Dispatchers.Main) {
                        creating = false
                        editing = null
                    }
                    // SnackbarHostState is Main-only. Waiting for Undo still belongs to this
                    // app-scoped sequence so navigation cannot strand a confirmed deletion.
                    val result = withContext(Dispatchers.Main) {
                        snackbar.showSnackbar(
                            message = resources.getString(R.string.collections_deleted, collection.name),
                            actionLabel = resources.getString(R.string.action_undo),
                            duration = SnackbarDuration.Long
                        )
                    }
                    if (result == SnackbarResult.ActionPerformed) {
                        val restoredAt = TrackingLogic.isoNow()
                        dao.restore(collection.id, restoredAt)
                        runCatching {
                            container.syncManager().pushCollections(
                                listOf(collection.copy(isDeleted = false, updatedAt = restoredAt))
                            )
                        }
                        withContext(Dispatchers.Main) {
                            AppToast.show(resources.getString(R.string.collections_restored, collection.name))
                        }
                    }
                }
            }
        )
    }
}

/**
 * Name + glyph editor. Deliberately not a colour picker: the card tint is derived from the first
 * title's palette, so a collection stays visually tied to what is inside it without another
 * setting to keep in sync across the Mac and this device.
 */
@Composable
private fun CollectionEditorSheet(
    collection: CollectionEntity?,
    onDismiss: () -> Unit,
    onSave: (name: String, icon: String) -> Unit,
    onDelete: (CollectionEntity) -> Unit
) {
    val baseChoices = remember {
        listOf("📁", "🎬", "📺", "⭐️", "❤️", "📚", "🎵", "🎮", "🌙", "🔥", "💎", "🧠")
    }
    val choices = remember(collection) {
        val existing = collection?.systemImage?.takeIf { it.isCollectionEmoji() }
        if (existing != null && existing !in baseChoices) baseChoices + existing else baseChoices
    }
    var name by remember(collection) { mutableStateOf(collection?.name.orEmpty()) }
    var icon by remember(collection) {
        mutableStateOf(collection?.systemImage?.takeIf { it.isCollectionEmoji() } ?: "📁")
    }

    M3ESheet(
        onDismiss = onDismiss,
        footer = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (collection != null) {
                    TextButton(onClick = { onDelete(collection) }) {
                        Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
                Button(
                    onClick = { onSave(name.trim(), icon) },
                    enabled = name.isNotBlank()
                ) {
                    Text(
                        if (collection == null) {
                            stringResource(R.string.action_create)
                        } else {
                            stringResource(R.string.action_save)
                        }
                    )
                }
            }
        }
    ) {
        Text(
            if (collection == null) {
                stringResource(R.string.collections_new)
            } else {
                stringResource(R.string.collections_edit)
            },
            style = M3EType.sectionTitle(),
            color = M3EColor.text()
        )
        Spacer(Modifier.height(M3ESpacing.tightGap))
        Text(
            stringResource(R.string.collections_dialog_hint),
            style = M3EType.rowSupporting(),
            color = M3EColor.textMuted()
        )
        Spacer(Modifier.height(M3ESpacing.cardGap))
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.field_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(M3ESpacing.cardGap))
        Text(
            stringResource(R.string.field_icon),
            style = M3EType.rowTitle(),
            color = M3EColor.text()
        )
        Spacer(Modifier.height(M3ESpacing.tightGap))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap),
            verticalArrangement = Arrangement.spacedBy(M3ESpacing.tightGap)
        ) {
            choices.forEach { choice ->
                val selected = choice == icon
                Surface(
                    onClick = { icon = choice },
                    shape = CircleShape,
                    color = if (selected) {
                        M3EColor.accent().copy(alpha = 0.18f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    border = BorderStroke(
                        1.dp,
                        if (selected) M3EColor.accent() else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Box(
                        modifier = Modifier.size(44.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(choice, fontSize = 22.sp)
                    }
                }
            }
        }
        if (collection?.isSmart == true) {
            Spacer(Modifier.height(M3ESpacing.cardGap))
            Text(
                stringResource(R.string.collections_smart_note),
                style = M3EType.rowSupporting(),
                color = M3EColor.textMuted()
            )
        }
    }
}

/** The stored glyph is an emoji on Android; SF Symbols from older Mac rows fall back to a folder. */
private fun String.isCollectionEmoji(): Boolean = any { it.code > 0x2000 }

internal fun collectionEmoji(raw: String?): String =
    raw?.takeIf { it.isCollectionEmoji() } ?: "📁"

@Composable
private fun collectionTint(titles: List<MediaItemEntity>): Color {
    val hex = titles.firstOrNull()?.themeColorHex
    return hex?.let {
        runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull()
    } ?: M3EColor.accent()
}

/**
 * A collection card: a cover strip over the name and count.
 *
 * The strip is the sanctioned composition here — three rounded posters in a row read as one
 * object, which no single Material component expresses.
 */
@Composable
private fun CollectionCard(
    name: String,
    count: Int,
    covers: List<String?>,
    icon: String,
    tint: Color,
    isSmart: Boolean,
    onMore: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    M3ETonalCard(modifier = Modifier.fillMaxWidth(), onClick = onClick) {
        Column(modifier = Modifier.padding(M3ESpacing.inlineGap)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(3f / 2f)
                    .clip(M3EShape.chip())
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (covers.isEmpty()) {
                    Spacer(Modifier.fillMaxWidth())
                } else {
                    covers.forEach { poster ->
                        AsyncImage(
                            model = poster,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.weight(1f).fillMaxSize()
                        )
                    }
                }
            }
            Spacer(Modifier.height(M3ESpacing.tightGap))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = tint.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = icon,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = name,
                    style = M3EType.rowTitleStrong(),
                    color = M3EColor.text(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = pluralStringResource(R.plurals.collections_titles, count, count),
                    style = M3EType.rowSupporting(),
                    color = M3EColor.textMuted()
                )
                if (onMore != null) {
                    Spacer(Modifier.weight(1f))
                    // A collection that cannot be renamed is a collection you have to live with.
                    IconButton(
                        onClick = onMore,
                        modifier = Modifier.minimumInteractiveComponentSize().size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.collections_actions),
                            tint = M3EColor.textMuted(),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (isSmart) {
                    Spacer(Modifier.width(M3ESpacing.tightGap))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = M3EColor.emphasis(),
                        contentColor = M3EColor.onEmphasis()
                    ) {
                        Text(
                            text = stringResource(R.string.collections_smart_badge),
                            style = AppTextStyles.MonoLabel,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}
