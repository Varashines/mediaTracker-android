package com.vara.mediatracker.data.sync

import io.ktor.client.HttpClient
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray

/** Supabase reads and writes, including fail-closed row decoding and keyset pagination. */
internal class CloudSyncTransport(
    private val client: HttpClient,
    private val supabaseUrl: String,
    private val anonKey: String,
    private val syncKey: String
) {
    /**
     * Row-by-row decoding for pages that arrive as text, matching the client's own JSON
     * configuration so a row that decodes here decodes the same way through ContentNegotiation.
     */
    private val wireJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun fetchRemoteMediaPage(since: String? = null): RemotePage<RemoteMedia> =
        fetchAllPages("user_media", since, { it.media_id }, { listOf(it.media_id) }, { it.user_id }, listOf("media_id")) { it.updated_at }

    suspend fun fetchRemoteEpisodesPage(since: String? = null): RemotePage<RemoteEpisode> =
        fetchAllPages("user_episodes", since, { it.episode_id }, { listOf(it.episode_id) }, { it.user_id }, listOf("episode_id")) { it.updated_at }

    suspend fun fetchRemoteCollectionsPage(since: String? = null): RemotePage<RemoteCollection> =
        fetchAllPages("user_collections", since, { it.collection_id }, { listOf(it.collection_id) }, { it.user_id }, listOf("collection_id")) { it.updated_at }

    suspend fun fetchRemoteCollectionItemsPage(since: String? = null): RemotePage<RemoteCollectionItem> =
        fetchAllPages(
            "user_collection_items", since,
            { "${it.collection_id}|${it.media_id}" }, { listOf(it.collection_id, it.media_id) },
            { it.user_id }, listOf("collection_id", "media_id")
        ) { it.updated_at }

    suspend fun fetchRemoteWatchCyclesPage(since: String? = null): RemotePage<RemoteWatchCycle> =
        fetchAllPages("user_watch_cycles", since, { it.cycle_id }, { listOf(it.cycle_id) }, { it.user_id }, listOf("cycle_id")) { it.updated_at }

    suspend fun fetchRemoteWatchEventsPage(since: String? = null): RemotePage<RemoteWatchEvent> =
        fetchAllPages("user_watch_events", since, { it.event_id }, { listOf(it.event_id) }, { it.user_id }, listOf("event_id")) { it.updated_at }

    suspend fun fetchRemoteMedia(since: String? = null): List<RemoteMedia> =
        fetchRemoteMediaPage(since).rows

    suspend fun fetchRemoteEpisodes(since: String? = null): List<RemoteEpisode> =
        fetchRemoteEpisodesPage(since).rows

    suspend fun fetchRemoteWatchCycles(since: String? = null): List<RemoteWatchCycle> =
        fetchRemoteWatchCyclesPage(since).rows

    suspend fun fetchRemoteWatchEvents(since: String? = null): List<RemoteWatchEvent> =
        fetchRemoteWatchEventsPage(since).rows

    /**
     * GETs keyset pages of at most 1000 rows. [since] is this table's inclusive boundary, so an
     * unchanged table returns only rows tied at that instant rather than the whole library.
     */
    private suspend inline fun <reified T> fetchAllPages(
        endpoint: String,
        since: String?,
        noinline keyOf: (T) -> String,
        noinline primaryKeyOf: (T) -> List<String>,
        /** The tenant column, checked before a row is applied. */
        noinline userIdOf: (T) -> String,
        /** Columns in primary-key order; two for the collection-item join table. */
        keyColumns: List<String>,
        noinline updatedAtOf: (T) -> String?
    ): RemotePage<T> {
        val pageSize = 1000
        val paginator = KeysetPaginator<T>(pageSize, keyOf, { row ->
            SyncCursor(
                updatedAt = requireNotNull(updatedAtOf(row)) { "Missing updated_at in $endpoint" },
                primaryKey = primaryKeyOf(row)
            )
        }) { cursor ->

            val response: HttpResponse = client.get("$supabaseUrl/rest/v1/$endpoint") {
                parameter("user_id", "eq.$syncKey")
                parameter("select", "*")
                parameter("order", "updated_at.asc,${keyColumns.joinToString(",")}.asc")
                parameter("limit", pageSize)
                if (cursor == null) {
                    // Inclusive only at the durable table boundary, so every timestamp tie is
                    // revisited. Later pages use the strict full cursor below.
                    if (!since.isNullOrBlank()) parameter("updated_at", "gte.$since")
                } else {
                    parameter("or", keysetFilter(cursor, keyColumns))
                }
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                header("x-sync-key", syncKey)
            }
            if (response.status.value !in 200..299) {
                throw IllegalStateException("Sync GET failed for $endpoint with HTTP ${response.status.value}")
            }
            // A malformed/undecodable/foreign-tenant page aborts the entire table read. No cursor
            // or durable checkpoint from this table is returned to the caller.
            decodeRemotePage(
                text = response.bodyAsText(),
                syncKey = syncKey,
                userIdOf = userIdOf,
                decode = { wireJson.decodeFromJsonElement<T>(it) },
                endpoint = endpoint
            )
        }
        return paginator.collect(since)
    }

    suspend fun postEpisode(payload: RemoteEpisode) = post("user_episodes") { setBody(payload) }

    suspend fun postEpisodeBatch(payload: List<RemoteEpisode>) = post("user_episodes") { setBody(payload) }

    suspend fun postMedia(payload: RemoteMediaPush) = post("user_media") { setBody(payload) }

    suspend fun postMediaBatch(payload: List<RemoteMediaPush>) = post("user_media") { setBody(payload) }

    suspend fun postCollections(payload: List<RemoteCollection>) = post("user_collections") { setBody(payload) }

    suspend fun postCollectionItems(payload: List<RemoteCollectionItem>) =
        post("user_collection_items") { setBody(payload) }

    suspend fun postWatchCycles(payload: List<RemoteWatchCycle>) =
        post("user_watch_cycles") { setBody(payload) }

    suspend fun postWatchEvents(payload: List<RemoteWatchEvent>) =
        post("user_watch_events") { setBody(payload) }

    private suspend fun post(endpoint: String, body: HttpRequestBuilder.() -> Unit) {
        val response = client.post("$supabaseUrl/rest/v1/$endpoint") {
            header("apikey", anonKey)
            header("Authorization", "Bearer $anonKey")
            header("x-sync-key", syncKey)
            header("Prefer", "resolution=merge-duplicates, return=minimal")
            contentType(ContentType.Application.Json)
            body()
        }
        if (response.status.value !in 200..299) {
            throw IllegalStateException("Sync POST failed with HTTP ${response.status.value}")
        }
    }
}

/** PostgREST lexicographic predicate: `(updated_at, key…) > cursor`, without tuple extensions. */
internal fun keysetFilter(cursor: SyncCursor, keyColumns: List<String>): String {
    require(keyColumns.size == cursor.primaryKey.size) { "Cursor/key-column mismatch" }
    val time = postgrestValue(cursor.updatedAt)
    val afterTie = if (keyColumns.size == 1) {
        "${keyColumns.single()}.gt.${postgrestValue(cursor.primaryKey.single())}"
    } else {
        val alternatives = keyColumns.indices.map { index ->
            val prefix = keyColumns.take(index).mapIndexed { prior, column ->
                "${column}.eq.${postgrestValue(cursor.primaryKey[prior])}"
            }
            val greater = "${keyColumns[index]}.gt.${postgrestValue(cursor.primaryKey[index])}"
            (prefix + greater).let { terms ->
                if (terms.size == 1) terms.single() else terms.joinToString(",", "and(", ")")
            }
        }
        alternatives.joinToString(",", "or(", ")")
    }
    return "or(updated_at.gt.$time,and(updated_at.eq.$time,$afterTie))"
}

private fun postgrestValue(value: String): String =
    "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

/**
 * Decodes a complete page or throws. Kept separate from Ktor so the fail-closed checkpoint policy
 * is deterministic and testable on the JVM without a network or Android runtime.
 */
internal fun <T> decodeRemotePage(
    text: String,
    syncKey: String,
    userIdOf: (T) -> String,
    decode: (kotlinx.serialization.json.JsonElement) -> T,
    endpoint: String
): List<T> {
    val elements = try {
        Json.parseToJsonElement(text).jsonArray
    } catch (error: Exception) {
        throw IllegalStateException("Malformed sync page from $endpoint", error)
    }
    return elements.mapIndexed { index, element ->
        val row = try {
            decode(element)
        } catch (error: Exception) {
            throw IllegalStateException("Undecodable sync row $index from $endpoint", error)
        }
        if (userIdOf(row) != syncKey) {
            throw IllegalStateException("Foreign-tenant sync row $index in $endpoint")
        }
        row
    }
}
