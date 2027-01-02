package com.vara.mediatracker.ui.reel

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vara.mediatracker.data.TrackingLogic
import com.vara.mediatracker.data.model.CollectionEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import com.vara.mediatracker.data.model.Taste
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.data.model.SmartRules
import com.vara.mediatracker.di.AppContainer
import com.vara.mediatracker.ui.common.LibraryCore
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.asPaddingValues

@Composable
fun ReelExplore(
    container: AppContainer,
    core: LibraryCore,
    onOpenList: (String, List<MediaItemEntity>) -> Unit,
) {
    val c = Reel.colors
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { 2 })
    val tab = pagerState.currentPage
    var creating by remember { mutableStateOf(false) }
    var managing by remember { mutableStateOf<CollectionEntity?>(null) }
    ReelBackHandler(enabled = tab == 1 && !creating && managing == null) {
        scope.launch { pagerState.animateScrollToPage(0) }
    }

    val dao = container.database.collectionDao()
    val collections by dao.observeCollections().collectAsStateWithLifecycle(initialValue = emptyList())
    val members by dao.observeAllItems().collectAsStateWithLifecycle(initialValue = emptyList())
    val live = remember(collections) { collections.filter { !it.isDeleted } }
    val smart = remember(live) { live.filter { it.isSmart } }
    val manual = remember(live) { live.filterNot { it.isSmart } }

    val itemsById = remember(core.items) { core.items.associateBy { it.id } }
    val badgeLabels = remember(core.badges) { core.badges.mapValues { it.value.badge.label } }
    val membership: Map<String, List<MediaItemEntity>> = remember(live, core.items, badgeLabels, members, itemsById) {
        val rowsByCollection = members.filterNot { it.isDeleted }.groupBy({ it.collectionId }, { it.mediaId })
        live.associate { collection ->
            val titles = if (collection.isSmart) {
                val rules = SmartRules.decode(collection.smartRules)
                core.items.filter { SmartRules.matches(it, badgeLabels[it.id], rules) }
            } else {
                rowsByCollection[collection.id].orEmpty().mapNotNull { itemsById[it] }
            }
            collection.id to titles
        }
    }

    Column(Modifier.reelScreen()) {
        ReelPageHeader(
            kicker = if (tab == 0) "Browse your library" else "${smart.size} smart · ${manual.size} manual",
            title = "Explore",
        ) {
            ReelIconBtn(
                Icons.Outlined.Add,
                { creating = true },
                style = IconBtnStyle.Ter,
                contentDescription = "New collection",
            )
        }
        Box(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            ReelSegmented(
                options = listOf("Explore", "Collections"),
                selected = tab,
                onSelect = { target ->
                    if (target != pagerState.currentPage) {
                        scope.launch { pagerState.animateScrollToPage(target) }
                    }
                },
                primary = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxWidth().weight(1f),
        ) { page ->
            if (page == 0) {
                ExploreTab(core = core, onOpenList = onOpenList)
            } else {
                CollectionsTab(
                    container = container,
                    collections = live,
                    membership = membership,
                    onOpenList = onOpenList,
                    onNew = { creating = true },
                    onManage = { managing = it },
                )
            }
        }
    }

    if (creating) {
        NewCollectionSheet(
            container = container,
            onDismiss = { creating = false },
            onCreated = { created ->
                scope.launch { pagerState.animateScrollToPage(1) }
                membership[created.id].orEmpty().let { if (it.isNotEmpty()) onOpenList(created.name, it) }
            },
        )
    }

    managing?.let { collection ->
        CollectionManageSheet(
            container = container,
            collection = collection,
            onDismiss = { managing = null },
        )
    }
}

@Composable
private fun ExploreTab(
    core: LibraryCore,
    onOpenList: (String, List<MediaItemEntity>) -> Unit,
) {
    val c = Reel.colors
    val items = core.items

    val shelves = remember(items) {
        listOf(
            Triple("Watching", items.filter { it.state == "Active" || it.state == "Re-watching" }, c.sc to c.onSc),
            Triple("Loved", items.filter { Taste.isLove(it.taste) }, c.tc to c.onTc),
            Triple("Wishlist", items.filter { it.state == "Wishlist" }, c.pc to c.onPc),
            Triple("On hold", items.filter { it.state == "On Hold" }, c.ec to c.onEc),
            Triple("Finished", items.filter { it.state == "Completed" }, c.gc to c.onGc),
            Triple("Rewatching", items.filter { it.state == "Re-watching" }, c.s3 to c.ink),
        )
    }

    fun providerNames(item: MediaItemEntity): List<String> =
        item.providers?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

    val networks = remember(items) {
        items.flatMap { item ->
            val own = item.network?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
            own + providerNames(item)
        }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
    }

    val genres = remember(items) {
        items.flatMap { item ->
            item.genres?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
    }
    var genresExpanded by remember { mutableStateOf(false) }
    val visibleGenres = if (genresExpanded) genres else genres.take(8)
    var networksExpanded by remember { mutableStateOf(false) }
    val visibleNetworks = if (networksExpanded) networks else networks.take(8)

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = navBottom + 88.dp),
    ) {
        item {
            Column(Modifier.padding(horizontal = 16.dp).padding(top = 10.dp)) {
                shelves.chunked(2).forEachIndexed { rowIndex, row ->
                    if (rowIndex > 0) Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { (label, list, colors) ->
                            ShelfTile(label, list.size, colors.first, colors.second, Modifier.weight(1f)) {
                                if (list.isNotEmpty()) onOpenList(label, list)
                            }
                        }
                    }
                }
            }
        }

        if (networks.isNotEmpty()) {
            item {
                ReelSectionHead(title = "Networks", modifier = Modifier.padding(horizontal = 16.dp))
            }
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    visibleNetworks.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { (name, count) ->
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(ReelShapes.tile)
                                        .background(c.s2)
                                        .reelClickable(pressScale = 0.96f) {
                                            onOpenList(name, items.filter { item ->
                                                item.network?.split(",")?.any { it.trim().equals(name, ignoreCase = true) } == true ||
                                                    providerNames(item).any { it.equals(name, ignoreCase = true) }
                                            })
                                        }
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(c.pc),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            name.take(1).uppercase(),
                                            style = ReelType.display(18f),
                                            color = c.onPc,
                                        )
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            name,
                                            style = ReelType.body(13f, FontWeight.W600),
                                            color = c.ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            "$count ${if (count == 1) "title" else "titles"}".uppercase(),
                                            style = ReelType.micro(),
                                            color = c.ink2,
                                            maxLines = 1,
                                            modifier = Modifier.padding(top = 1.dp),
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    if (networks.size > 8) {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            ReelChip(
                                text = if (networksExpanded) "Show fewer networks" else "Show all ${networks.size} networks",
                                small = true,
                                onClick = { networksExpanded = !networksExpanded },
                            )
                        }
                    }
                }
            }
        }

        if (genres.isNotEmpty()) {
            item {
                ReelSectionHead(title = "Genres", modifier = Modifier.padding(horizontal = 16.dp))
            }
            item {
                val tints = listOf(
                    c.pc to c.onPc,
                    c.sc to c.onSc,
                    c.tc to c.onTc,
                    c.gc to c.onGc,
                )
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    visibleGenres.chunked(2).forEachIndexed { rowIndex, pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEachIndexed { colIndex, (name, count) ->
                                val (bg, fg) = tints[(rowIndex * 2 + colIndex) % tints.size]
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(ReelShapes.tile)
                                        .background(bg)
                                        .reelClickable(pressScale = 0.96f) {
                                            onOpenList(name, items.filter { item ->
                                                item.genres?.split(",")?.any { it.trim().equals(name, ignoreCase = true) } == true
                                            })
                                        }
                                        .padding(12.dp),
                                ) {
                                    Text(
                                        name,
                                        style = ReelType.display(20f),
                                        color = fg,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        "$count ${if (count == 1) "title" else "titles"}".uppercase(),
                                        style = ReelType.meta(FontWeight.Medium),
                                        color = fg.copy(alpha = 0.8f),
                                        modifier = Modifier.padding(top = 6.dp),
                                    )
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    if (genres.size > 8) {
                        Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
                            ReelChip(
                                text = if (genresExpanded) "Show fewer genres" else "Show all ${genres.size} genres",
                                small = true,
                                onClick = { genresExpanded = !genresExpanded },
                            )
                        }
                    }
                }
            }
        }

        if (networks.isEmpty() && genres.isEmpty()) {
            item {
                Text(
                    "Networks and genres appear here once your titles have their metadata filled in.",
                    style = ReelType.body(13f),
                    color = c.ink2,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                )
            }
        }
    }
}

@Composable
private fun ShelfTile(
    label: String,
    count: Int,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(ReelShapes.card)
            .background(bg)
            .reelClickable(pressScale = 0.96f, onClick = onClick)
            .padding(14.dp),
    ) {
        Text(label, style = ReelType.display(22f), color = fg, maxLines = 1)
        Text(
            "$count ${if (count == 1) "title" else "titles"}".uppercase(),
            style = ReelType.meta(FontWeight.Medium),
            color = fg.copy(alpha = 0.8f),
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun CollectionsTab(
    container: AppContainer,
    collections: List<CollectionEntity>,
    membership: Map<String, List<MediaItemEntity>>,
    onOpenList: (String, List<MediaItemEntity>) -> Unit,
    onNew: () -> Unit,
    onManage: (CollectionEntity) -> Unit = {},
) {
    val c = Reel.colors
    val pinned = remember(collections) { collections.filter { it.isPinned } }
    val manual = remember(collections) { collections.filter { !it.isSmart && !it.isPinned } }
    val smart = remember(collections) { collections.filter { it.isSmart && !it.isPinned } }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = navBottom + 88.dp),
    ) {
        if (pinned.isNotEmpty()) {
            item {
                ReelSectionHead(title = "Pinned", modifier = Modifier.padding(horizontal = 16.dp))
            }
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pinned.forEachIndexed { index, collection ->
                        val bg = if (index % 2 == 0) c.pc else c.sc
                        val fg = if (index % 2 == 0) c.onPc else c.onSc
                        val count = membership[collection.id].orEmpty().size
                        Column(
                            modifier = Modifier
                                .clip(ReelShapes.card)
                                .background(bg)
                                .reelClickable(pressScale = 0.97f) { onOpenList(collection.name, membership[collection.id].orEmpty()) }
                                .padding(12.dp)
                                .widthIn(min = 140.dp, max = 190.dp),
                        ) {
                            Icon(
                                collectionGlyph(collection.systemImage),
                                null,
                                tint = fg,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                collection.name,
                                style = ReelType.display(22f),
                                color = fg,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 10.dp),
                            )
                            Text(
                                "$count ${if (count == 1) "TITLE" else "TITLES"} · PINNED",
                                style = ReelType.meta(FontWeight.Medium),
                                color = fg.copy(alpha = 0.8f),
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
                }
            }
        }

        if (collections.isEmpty()) {
            item {
                ReelEmptyState(
                    title = "No collections yet",
                    body = "Group films and shows into collections — pinned ones sit at the top of this shelf.",
                ) {
                    ReelButton("New collection", onClick = onNew, icon = Icons.Outlined.Add)
                }
            }
        }

        if (manual.isNotEmpty()) {
            item {
                ReelSectionHead(
                    title = "Your collections",
                    actionLabel = "${manual.size}",
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            item {
                ReelGroup(modifier = Modifier.padding(horizontal = 16.dp)) {
                    manual.forEach { collection ->
                        val count = membership[collection.id].orEmpty().size
                        val glyph = collection.systemImage
                        val tileBg = when (glyph) {
                            "heart" -> c.tc
                            "folder" -> c.pc
                            "tv", "film" -> c.sc
                            else -> c.s2
                        }
                        CollectionRow(
                            collection = collection,
                            glyphBg = tileBg,
                            subtitle = "$count ${if (count == 1) "TITLE" else "TITLES"}",
                            onClick = { onOpenList(collection.name, membership[collection.id].orEmpty()) },
                            onManage = { onManage(collection) },
                        )
                    }
                }
            }
        }

        if (smart.isNotEmpty()) {
            item {
                ReelSectionHead(
                    title = "Smart playlists",
                    actionLabel = "${smart.size}",
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            item {
                ReelGroup(modifier = Modifier.padding(horizontal = 16.dp)) {
                    smart.forEach { collection ->
                        val count = membership[collection.id].orEmpty().size
                        val summary = remember(collection.smartRules) { SmartRules.decode(collection.smartRules).summary }
                        CollectionRow(
                            collection = collection,
                            glyphBg = c.pc,
                            subtitle = "$count titles · $summary",
                            smart = true,
                            onClick = { onOpenList(collection.name, membership[collection.id].orEmpty()) },
                        )
                    }
                }
            }
            item {
                Text(
                    "Smart rules are edited on the Mac and sync here.",
                    style = ReelType.meta(FontWeight.Medium),
                    color = c.ink2,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun CollectionRow(
    collection: CollectionEntity,
    glyphBg: Color,
    subtitle: String,
    smart: Boolean = false,
    onClick: () -> Unit,
    onManage: (() -> Unit)? = null,
) {
    val c = Reel.colors
    Row(
        modifier = Modifier.fillMaxWidth().reelClickable(pressScale = 0.98f, onClick = onClick).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier.size(38.dp).clip(ReelShapes.small).background(glyphBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (smart) Icons.Outlined.AutoAwesome else collectionGlyph(collection.systemImage),
                null,
                tint = c.ink,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                collection.name,
                style = ReelType.body(14f, FontWeight.W600),
                color = c.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                style = ReelType.meta(FontWeight.Medium),
                color = c.ink2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 1.dp),
            )
        }
        if (smart) {
            ReelBadge("SMART", c.s2, c.ink)
        } else {
            ReelIconBtn(
                Icons.Outlined.MoreVert,
                { onManage?.invoke() },
                style = IconBtnStyle.Plain,
                size = 34.dp,
                contentDescription = "Edit collection",
            )
        }
    }
}


@Composable
private fun CollectionManageSheet(
    container: AppContainer,
    collection: CollectionEntity,
    onDismiss: () -> Unit,
) {
    val c = Reel.colors
    val scope = rememberCoroutineScope()
    var name by remember(collection.id) { mutableStateOf(collection.name) }
    var notes by remember(collection.id) { mutableStateOf(collection.notes.orEmpty()) }
    var pinned by remember(collection.id) { mutableStateOf(collection.isPinned) }
    var confirmDelete by remember(collection.id) { mutableStateOf(false) }
    val dao = container.database.collectionDao()

    fun save() {
        val trimmed = name.trim().ifEmpty { collection.name }
        val now = TrackingLogic.isoNow()
        val updated = collection.copy(
            name = trimmed,
            notes = notes.trim().takeIf { it.isNotEmpty() },
            isPinned = pinned,
            updatedAt = now,
        )
        container.appScope.launch {
            dao.upsertCollection(updated)
            runCatching { container.syncManager().pushCollections(listOf(updated)) }
            withContext(Dispatchers.Main) { onDismiss() }
        }
    }

    ReelSheet(onDismiss = onDismiss, title = "Edit collection") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ReelField("Name", name, { name = it.take(60) })
            ReelField("Notes (optional)", notes, { notes = it.take(200) }, placeholder = "Films that still feel like home.")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Pin to top", style = ReelType.body(14f, FontWeight.W600), color = c.ink)
                    Text("Shown first on the Collections tab", style = ReelType.body(11.5f), color = c.ink2)
                }
                ReelSwitch(pinned) { pinned = it }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReelButton("Cancel", onClick = onDismiss, style = ReelButtonStyle.Soft, modifier = Modifier.weight(1f))
                ReelButton("Save", onClick = { save() }, enabled = name.isNotBlank(), modifier = Modifier.weight(1.4f))
            }
            if (!confirmDelete) {
                ReelButton(
                    "Delete collection",
                    onClick = { confirmDelete = true },
                    style = ReelButtonStyle.Outline,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Text(
                    "Delete \"${collection.name}\"? The titles stay in your library; only the collection goes.",
                    style = ReelType.body(12.5f),
                    color = c.ink2,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReelButton("Cancel", onClick = { confirmDelete = false }, style = ReelButtonStyle.Soft, modifier = Modifier.weight(1f))
                    ReelButton(
                        "Delete",
                        onClick = {
                            val now = TrackingLogic.isoNow()
                            val deleted = collection.copy(isDeleted = true, updatedAt = now)
                            container.appScope.launch {
                                dao.upsertCollection(deleted)
                                runCatching { container.syncManager().pushCollections(listOf(deleted)) }
                                withContext(Dispatchers.Main) { onDismiss() }
                            }
                        },
                        modifier = Modifier.weight(1.4f),
                    )
                }
            }
        }
    }
}
