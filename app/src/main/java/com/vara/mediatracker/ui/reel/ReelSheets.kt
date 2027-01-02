package com.vara.mediatracker.ui.reel

import com.vara.mediatracker.ui.common.LocaleDates
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vara.mediatracker.data.TrackingLogic
import com.vara.mediatracker.data.model.CollectionEntity
import com.vara.mediatracker.data.model.CollectionItemEntity
import com.vara.mediatracker.data.model.MediaItemEntity
import com.vara.mediatracker.data.model.ReminderOverrideEntity
import com.vara.mediatracker.data.sync.NotificationScheduler
import com.vara.mediatracker.data.sync.PlannedRelease
import com.vara.mediatracker.data.sync.ReleaseReminderPlanner
import com.vara.mediatracker.data.sync.ReminderOverrides
import com.vara.mediatracker.di.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// ---------------------------------------------------------------------------
// Avatar: the red initial circle from the study's top bar (doubles as Settings)
// ---------------------------------------------------------------------------

@Composable
fun ReelAvatar(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val c = Reel.colors
    Box(
        modifier = modifier
            .size(44.dp)
            .then(if (onClick != null) Modifier.reelClickable(pressScale = 0.98f, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.size(38.dp).clip(CircleShape).background(c.ter),
            contentAlignment = Alignment.Center,
        ) {
            Text("M", style = ReelType.display(19f), color = c.onTer)
        }
    }
}

// ---------------------------------------------------------------------------
// Reminders sheet
// ---------------------------------------------------------------------------

internal fun formatReminderDate(epochMillis: Long): String =
    LocaleDates.mediumDate(
        Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate(),
    )

@Composable
fun RemindersSheet(
    item: MediaItemEntity,
    container: AppContainer,
    onDismiss: () -> Unit,
) {
    val c = Reel.colors
    val context = LocalContext.current
    var override by remember(item.id) { mutableStateOf<ReminderOverrideEntity?>(null) }
    var nextRelease by remember(item.id) { mutableStateOf<PlannedRelease?>(null) }
    var loaded by remember(item.id) { mutableStateOf(false) }
    val nowMillis = System.currentTimeMillis()

    LaunchedEffect(item.id) {
        override = runCatching { ReminderOverrides.get(container, item.id) }.getOrNull()
        nextRelease = runCatching { ReleaseReminderPlanner.next(container, item.id) }.getOrNull()
        loaded = true
    }

    fun apply(block: (ReminderOverrideEntity) -> ReminderOverrideEntity) {
        val current = override ?: ReminderOverrideEntity(item.id)
        val updated = block(current)
        container.appScope.launch {
            ReminderOverrides.save(container, updated)
            withContext(Dispatchers.Main) { override = updated }
            val next = runCatching { ReleaseReminderPlanner.next(container, item.id) }.getOrNull()
            withContext(Dispatchers.Main) { nextRelease = next }
            runCatching {
                NotificationScheduler.syncAll(
                    context.applicationContext,
                    ReleaseReminderPlanner.plan(container)
                )
            }
        }
    }

    fun snooze(days: Int) {
        val release = nextRelease ?: return
        val current = override ?: ReminderOverrideEntity(item.id)
        val updated = current.copy(
            snoozedUntilMillis = System.currentTimeMillis() + java.util.concurrent.TimeUnit.DAYS.toMillis(days.toLong())
        )
        container.appScope.launch {
            ReminderOverrides.save(container, updated)
            withContext(Dispatchers.Main) { override = updated }
            NotificationScheduler.snooze(
                context = context.applicationContext,
                title = release.title,
                subtitle = release.subtitle,
                mediaId = item.id,
                releaseKey = release.key,
                days = days
            )
            val next = runCatching { ReleaseReminderPlanner.next(container, item.id) }.getOrNull()
            withContext(Dispatchers.Main) { nextRelease = next }
            runCatching {
                NotificationScheduler.syncAll(
                    context.applicationContext,
                    ReleaseReminderPlanner.plan(container)
                )
            }
        }
    }

    val paused = override?.paused == true
    val snoozedUntil = override?.snoozedUntilMillis?.takeIf { it > nowMillis }
    val release = nextRelease

    ReelSheet(
        onDismiss = onDismiss,
        title = "Reminders",
        subtitle = if (item.isTv()) "New episodes of ${item.title}" else "Release day for ${item.title}",
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Remind me", style = ReelType.body(14f, FontWeight.W600), color = c.ink)
                Text(
                    if (paused) "Reminders are paused" else "Reminders are on",
                    style = ReelType.body(11.5f), color = c.ink2
                )
            }
            ReelSwitch(checked = !paused, onCheckedChange = { on -> apply { it.copy(paused = !on) } })
        }

        if (snoozedUntil != null) {
            Text(
                "Snoozed until ${formatReminderDate(snoozedUntil)}",
                style = ReelType.mono(10.5f), color = c.ink2,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }

        if (!loaded) {
            ReelSpinner(Modifier.padding(12.dp))
        } else if (release != null && !paused) {
            Spacer(Modifier.height(4.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(ReelShapes.field)
                    .background(c.s2)
                    .padding(13.dp)
            ) {
                Column {
                    Text("NEXT RELEASE", style = ReelType.meta(FontWeight.Medium), color = c.ink2)
                    Text(release.title, style = ReelType.body(14f, FontWeight.W600), color = c.ink, modifier = Modifier.padding(top = 3.dp))
                    Text(
                        "${release.subtitle} · ${release.key.substringAfterLast('@')}",
                        style = ReelType.body(11.5f), color = c.ink2
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                ReelChip("Snooze 1 day", small = true, onClick = { snooze(1) })
                ReelChip("Snooze 1 week", small = true, onClick = { snooze(7) })
            }
            Spacer(Modifier.height(10.dp))
            ReelRow(
                title = "Skip ${release.title}",
                subtitle = release.key.substringAfterLast('@'),
                onClick = {
                    apply { current ->
                        current.copy(skippedReleaseKeys = (current.skippedReleaseKeys + release.key).distinct())
                    }
                },
                chevron = true,
            )
        } else if (!paused) {
            Text(
                "No upcoming release to remind you about yet.",
                style = ReelType.body(12.5f), color = c.ink2,
                modifier = Modifier.padding(vertical = 12.dp)
            )
        }

        if (paused || snoozedUntil != null || override?.skippedReleaseKeys?.isNotEmpty() == true) {
            Spacer(Modifier.height(10.dp))
            ReelButton(
                "Remind me again",
                onClick = {
                    apply { ReminderOverrideEntity(item.id) }
                },
                style = ReelButtonStyle.Soft,
                small = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Collection glyphs and the new-collection sheet
// ---------------------------------------------------------------------------

internal val collectionGlyphs: List<Pair<String, ImageVector>> = listOf(
    "heart" to Icons.Outlined.FavoriteBorder,
    "folder" to Icons.Outlined.Folder,
    "bookmark" to Icons.Outlined.BookmarkBorder,
    "star" to Icons.Outlined.StarBorder,
    "film" to Icons.Outlined.Movie,
    "tv" to Icons.Outlined.Tv,
)

internal fun collectionGlyph(systemImage: String?): ImageVector =
    collectionGlyphs.firstOrNull { it.first == systemImage }?.second ?: Icons.Outlined.Folder

@Composable
fun NewCollectionSheet(
    container: AppContainer,
    onDismiss: () -> Unit,
    onCreated: (CollectionEntity) -> Unit = {},
    /** When set, the new collection immediately includes this title. */
    addMediaId: String? = null,
) {
    val c = Reel.colors
    var name by remember { mutableStateOf("") }
    var glyph by remember { mutableStateOf("heart") }
    var notes by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }

    fun create() {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || saving) return
        saving = true
        val now = TrackingLogic.isoNow()
        val collection = CollectionEntity(
            id = java.util.UUID.randomUUID().toString(),
            name = trimmed,
            systemImage = glyph,
            notes = notes.trim().takeIf { it.isNotEmpty() },
            updatedAt = now,
        )
        container.appScope.launch {
            val dao = container.database.collectionDao()
            dao.upsertCollection(collection)
            if (addMediaId != null) {
                dao.upsertCollectionItems(
                    listOf(CollectionItemEntity(collectionId = collection.id, mediaId = addMediaId, updatedAt = now))
                )
            }
            runCatching { container.syncManager().pushCollections(listOf(collection)) }
            if (addMediaId != null) {
                runCatching {
                    container.syncManager().pushCollectionItems(
                        listOf(CollectionItemEntity(collectionId = collection.id, mediaId = addMediaId, updatedAt = now))
                    )
                }
            }
            withContext(Dispatchers.Main) {
                saving = false
                onCreated(collection)
                onDismiss()
            }
        }
    }

    ReelSheet(onDismiss = onDismiss, title = "New collection") {
        Text(
            "A name and a glyph. The tint comes from the first title inside.",
            style = ReelType.body(12f), color = c.ink2
        )
        Spacer(Modifier.height(12.dp))
        ReelField("Name", name, { name = it.take(60) }, placeholder = "Comfort rewatches")
        Spacer(Modifier.height(14.dp))
        ReelKicker("Icon")
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
            collectionGlyphs.forEach { (key, icon) ->
                val on = key == glyph
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(if (on) c.pc else c.s2)
                        .then(if (on) Modifier.border(2.dp, c.pri, CircleShape) else Modifier)
                        .reelClickable(pressScale = 0.9f) { glyph = key },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, key, tint = if (on) c.onPc else c.ink2, modifier = Modifier.size(20.dp))
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        ReelField("Notes (optional)", notes, { notes = it.take(200) }, placeholder = "Films that still feel like home.")
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReelButton("Cancel", onClick = onDismiss, style = ReelButtonStyle.Soft, modifier = Modifier.weight(1f))
            ReelButton(
                "Create collection",
                onClick = { create() },
                enabled = name.isNotBlank() && !saving,
                modifier = Modifier.weight(1.4f)
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Collections picker sheet (add one title to manual collections)
// ---------------------------------------------------------------------------

private data class CollectionChoice(val collection: CollectionEntity, val containsTitle: Boolean)

@Composable
fun CollectionsPickerSheet(
    container: AppContainer,
    mediaId: String,
    onDismiss: () -> Unit,
) {
    val c = Reel.colors
    var revision by remember { mutableIntStateOf(0) }
    var creating by remember { mutableStateOf(false) }
    val dao = container.database.collectionDao()

    val choices by produceState(emptyList<CollectionChoice>(), revision) {
        val live = runCatching { dao.getAllCollections() }.getOrDefault(emptyList())
            .filter { !it.isDeleted && !it.isSmart }
            .sortedBy { it.name.lowercase() }
        val members = runCatching { dao.getAllCollectionItems() }.getOrDefault(emptyList())
            .filter { it.mediaId == mediaId && !it.isDeleted }
            .map { it.collectionId }
            .toSet()
        value = live.map { CollectionChoice(it, it.id in members) }
    }

    fun setMembership(choice: CollectionChoice, included: Boolean) {
        val now = TrackingLogic.isoNow()
        val row = CollectionItemEntity(
            collectionId = choice.collection.id,
            mediaId = mediaId,
            isDeleted = !included,
            updatedAt = now,
        )
        container.appScope.launch {
            dao.upsertCollectionItems(listOf(row))
            withContext(Dispatchers.Main) { revision++ }
            runCatching { container.syncManager().pushCollectionItems(listOf(row)) }
        }
    }

    ReelSheet(onDismiss = onDismiss, title = "Add to collection") {
        Text("Smart collections are built from rules on the Mac.", style = ReelType.body(12f), color = c.ink2)
        Spacer(Modifier.height(8.dp))
        if (choices.isEmpty()) {
            Text(
                "No collections yet.",
                style = ReelType.body(13f), color = c.ink2,
                modifier = Modifier.padding(vertical = 14.dp)
            )
        } else {
            choices.forEachIndexed { index, choice ->
                if (index > 0) ReelDivider()
                ReelRow(
                    title = choice.collection.name,
                    leading = collectionGlyph(choice.collection.systemImage),
                    onClick = { setMembership(choice, !choice.containsTitle) },
                    trailing = {
                        ReelCheckCircle(choice.containsTitle, onClick = { setMembership(choice, !choice.containsTitle) })
                    },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReelButton(
                "New collection",
                onClick = { creating = true },
                style = ReelButtonStyle.Tonal,
                small = true,
                modifier = Modifier.weight(1f)
            )
            ReelButton("Done", onClick = onDismiss, small = true, modifier = Modifier.weight(1f))
        }
    }

    if (creating) {
        NewCollectionSheet(
            container = container,
            onDismiss = { creating = false },
            onCreated = { revision++ },
            addMediaId = mediaId,
        )
    }
}
