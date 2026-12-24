package com.vara.mediatracker.ui.m3e

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.vara.mediatracker.R
import com.vara.mediatracker.data.TrackingLogic
import com.vara.mediatracker.data.model.CollectionEntity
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
 * A single list of tonal rows, each showing a cover strip from the titles it holds, its name,
 * type/count/rule summary and a standard overflow menu. Pinned collections are a section at the
 * top rather than a duplicated shelf; Smart and Manual collections follow, with empty groups
 * omitted. On a tablet the rows flow into two columns.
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
    val pinned = remember(live) { live.filter { it.isPinned } }
    val smartSection = remember(live) { live.filter { it.isSmart && !it.isPinned } }
    val mineSection = remember(live) { live.filter { !it.isSmart && !it.isPinned } }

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

    fun deleteCollection(collection: CollectionEntity) {
        val now = TrackingLogic.isoNow()
        val collectionDao = container.database.collectionDao()
        container.appScope.launch {
            collectionDao.softDelete(collection.id, now)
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
                collectionDao.restore(collection.id, restoredAt)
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

    fun setPinned(collection: CollectionEntity, pinnedValue: Boolean) {
        val now = TrackingLogic.isoNow()
        val collectionDao = container.database.collectionDao()
        container.appScope.launch {
            // Re-read before writing: a cloud pull may have changed the same row while the menu
            // was open, and only the pin flag should change here.
            val latest = collectionDao.getCollection(collection.id) ?: collection
            val updated = latest.copy(isPinned = pinnedValue, updatedAt = now)
            collectionDao.upsertCollection(updated)
            runCatching { container.syncManager().pushCollections(listOf(updated)) }
        }
    }

    val renderRow: @Composable (CollectionEntity, Boolean) -> Unit = { collection, pinnedRow ->
        val titles = membersOf(collection)
        CollectionRow(
            name = collection.name,
            count = titles.size,
            covers = titles.take(3).mapNotNull { it.posterUrl },
            icon = collectionEmoji(collection.systemImage),
            tint = collectionTint(titles),
            isSmart = collection.isSmart,
            isPinned = pinnedRow,
            smartRules = collection.smartRules,
            onTogglePin = { setPinned(collection, !collection.isPinned) },
            onEdit = { editing = collection },
            onDelete = { deleteCollection(collection) },
            onClick = { onOpenList(collection.name, titles, ListSubtitle.None, ListLayout.Grid) }
        )
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 140.dp),
        modifier = Modifier
            .fillMaxSize()
            .background(M3EColor.page())
            .then(if (showHeader) Modifier.statusBarsPadding() else Modifier)
            .padding(horizontal = M3ESpacing.page),
        horizontalArrangement = Arrangement.spacedBy(M3ESpacing.cardGap),
        verticalArrangement = Arrangement.spacedBy(M3ESpacing.rowGap)
    ) {
        if (showHeader) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Spacer(Modifier.height(M3ESpacing.pageVertical))
                    M3EScreenHeader(
                        title = stringResource(R.string.collections_title),
                        eyebrow = pluralStringResource(
                            R.plurals.collections_count,
                            live.size,
                            live.size
                        )
                    )
                    Spacer(Modifier.height(M3ESpacing.cardGap))
                }
            }
        } else {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Spacer(Modifier.height(M3ESpacing.tightGap))
            }
        }

        if (live.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(
                    title = stringResource(R.string.collections_empty_title),
                    body = stringResource(R.string.collections_empty_body),
                    action = {
                        FilledTonalButton(onClick = { creating = true }) {
                            Text(stringResource(R.string.collections_new), style = M3EType.action())
                        }
                    }
                )
            }
        } else {
            item(span = { GridItemSpan(maxLineSpan) }) {
                CreateCollectionCard(
                    subtitle = stringResource(
                        R.string.collections_breakdown,
                        smart.size,
                        mine.size
                    ),
                    onClick = { creating = true }
                )
            }

            if (pinned.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    M3ESectionHeader(
                        title = stringResource(R.string.collections_pinned_header),
                        icon = Icons.Default.PushPin,
                        tint = M3EColor.accent(),
                        trailing = { M3ECountBadge(pinned.size) }
                    )
                }
                items(pinned, key = { "pinned_${it.id}" }) { collection ->
                    renderRow(collection, true)
                }
            }

            if (smartSection.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    M3ESectionHeader(
                        title = stringResource(R.string.collections_smart_title),
                        icon = Icons.Default.AutoAwesome,
                        tint = M3EColor.positive(),
                        trailing = { M3ECountBadge(smartSection.size) }
                    )
                }
                items(smartSection, key = { "smart_${it.id}" }) { collection ->
                    renderRow(collection, false)
                }
            }

            if (mineSection.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    M3ESectionHeader(
                        title = stringResource(R.string.collections_your_title),
                        icon = Icons.Default.Bookmark,
                        tint = M3EColor.warning(),
                        trailing = { M3ECountBadge(mineSection.size) }
                    )
                }
                items(mineSection, key = { "mine_${it.id}" }) { collection ->
                    renderRow(collection, false)
                }
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Spacer(
                Modifier.height(
                    if (showHeader) LocalNavClearance.current else M3ESpacing.pageVertical
                )
            )
        }
    }

    if (creating || editing != null) {
        CollectionEditorSheet(
            collection = editing,
            onDismiss = {
                creating = false
                editing = null
            },
            onSave = { name, icon, pinned ->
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
                            isPinned = pinned,
                            updatedAt = now
                        )
                    } ?: CollectionEntity(
                        id = java.util.UUID.randomUUID().toString(),
                        name = name,
                        systemImage = icon,
                        isPinned = pinned,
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
            onDelete = { collection -> deleteCollection(collection) }
        )
    }
}

@Composable
private fun CreateCollectionCard(subtitle: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Surface(
        onClick = onClick,
        shape = shape,
        color = M3EColor.card(),
        border = BorderStroke(1.dp, M3EColor.accent().copy(alpha = 0.24f)),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            M3EColor.accent().copy(alpha = 0.13f),
                            M3EColor.positive().copy(alpha = 0.06f),
                            Color.Transparent
                        )
                    )
                )
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .background(
                        M3EColor.accent().copy(alpha = 0.16f),
                        RoundedCornerShape(16.dp, 8.dp, 16.dp, 8.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    tint = M3EColor.accent(),
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.collections_new),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = M3EColor.text(),
                    maxLines = 1
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = M3EColor.textMuted(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                tint = M3EColor.textMuted(),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * A collection card: expressive cover with fanned posters, count pill, smart badge and menu.
 */
@Composable
private fun CollectionRow(
    name: String,
    count: Int,
    covers: List<String>,
    icon: String,
    tint: Color,
    isSmart: Boolean,
    isPinned: Boolean,
    smartRules: String?,
    onTogglePin: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onClick: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val titlesLabel = pluralStringResource(R.plurals.collections_titles, count, count)
    val ruleSummary = remember(smartRules) { SmartRules.decode(smartRules).summary }
    val manualLabel = stringResource(R.string.collections_manual)
    val meta = if (isSmart) "$titlesLabel · $ruleSummary" else "$titlesLabel · $manualLabel"
    val shape = RoundedCornerShape(24.dp, 11.dp, 24.dp, 11.dp)
    val shownCovers = covers.take(3)

    Surface(
        onClick = onClick,
        shape = shape,
        color = M3EColor.card(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)),
        shadowElevation = 3.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(108.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                tint.copy(alpha = 0.42f),
                                tint.copy(alpha = 0.14f),
                                M3EColor.card()
                            )
                        )
                    )
            ) {
                if (shownCovers.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(text = icon, fontSize = 32.sp)
                    }
                } else {
                    shownCovers.forEachIndexed { index, poster ->
                        val center = (shownCovers.size - 1) / 2f
                        val shift = ((index - center) * 17f).dp
                        val rotation = when {
                            shownCovers.size == 1 -> 0f
                            index == 0 -> -8f
                            index == shownCovers.lastIndex -> 8f
                            else -> 0f
                        }
                        AsyncImage(
                            model = poster,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .offset(x = shift, y = (-8).dp)
                                .width(46.dp)
                                .height(70.dp)
                                .rotate(rotation)
                                .shadow(4.dp, RoundedCornerShape(10.dp))
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isPinned) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .background(M3EColor.artworkScrim.copy(alpha = 0.62f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PushPin,
                                contentDescription = stringResource(R.string.collections_pinned_header),
                                tint = M3EColor.onArtwork,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                    if (isSmart) {
                        Surface(
                            shape = M3EShape.chip(),
                            color = M3EColor.accent().copy(alpha = 0.92f),
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ) {
                            Text(
                                text = stringResource(R.string.collections_smart_badge),
                                style = AppTextStyles.MonoLabel,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                Surface(
                    shape = M3EShape.chip(),
                    color = M3EColor.artworkScrim.copy(alpha = 0.64f),
                    contentColor = M3EColor.onArtwork,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 11.dp, end = 4.dp, top = 9.dp, bottom = 8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = M3EColor.text(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Box {
                        IconButton(
                            onClick = { menuOpen = true },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.collections_actions),
                                tint = M3EColor.textMuted(),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false }
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (isPinned) {
                                            stringResource(R.string.collections_unpin)
                                        } else {
                                            stringResource(R.string.collections_pin)
                                        }
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.PushPin,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    menuOpen = false
                                    onTogglePin()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.collections_edit)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    menuOpen = false
                                    onEdit()
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_delete),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                onClick = {
                                    menuOpen = false
                                    onDelete()
                                }
                            )
                        }
                    }
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = M3EColor.textMuted(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 8.dp)
                )
            }
        }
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
    onSave: (name: String, icon: String, pinned: Boolean) -> Unit,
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
    var pinned by remember(collection) { mutableStateOf(collection?.isPinned ?: false) }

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
                    onClick = { onSave(name.trim(), icon, pinned) },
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
        Spacer(Modifier.height(M3ESpacing.cardGap))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(M3ESpacing.rowMinHeight),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.PushPin,
                contentDescription = null,
                tint = M3EColor.textMuted(),
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(M3ESpacing.inlineGap))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.collections_pin),
                    style = M3EType.rowTitle(),
                    color = M3EColor.text()
                )
                Text(
                    stringResource(R.string.collections_pin_hint),
                    style = M3EType.rowSupporting(),
                    color = M3EColor.textMuted()
                )
            }
            Spacer(Modifier.width(M3ESpacing.tightGap))
            Switch(
                checked = pinned,
                onCheckedChange = { pinned = it }
            )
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
        runCatching {
            Color(
                android.graphics.Color.parseColor(if (it.startsWith("#")) it else "#$it")
            )
        }.getOrNull()
    } ?: M3EColor.accent()
}
