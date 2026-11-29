package com.vara.mediatracker.data.sync

import com.vara.mediatracker.data.prefs.PreferencesManager

/** Durable checkpoint I/O. The production implementation uses blocking preference commits. */
interface SyncCheckpointStore {
    fun load(): SyncCheckpoints
    fun saveBlocking(value: SyncCheckpoints)
}

/** Resolve preferences lazily so push-only manager construction keeps its old test seam. */
internal fun defaultCheckpointStore(): SyncCheckpointStore = object : SyncCheckpointStore {
    override fun load(): SyncCheckpoints = PreferencesManager.syncCheckpointStore().load()
    override fun saveBlocking(value: SyncCheckpoints) =
        PreferencesManager.syncCheckpointStore().saveBlocking(value)
}
