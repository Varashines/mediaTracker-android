package com.vara.mediatracker.data.export

/**
 * One watch event as a spreadsheet row.
 *
 * This is a projection, not a new source of truth: every field comes from `watch_events` plus the
 * title/episode it points at. The CSV is export-only; the JSON backup remains the round-trip file.
 */
data class WatchHistoryCsvRow(
    val mediaId: String,
    val title: String,
    val type: String,
    val season: Int?,
    val episode: Int?,
    val episodeTitle: String?,
    val watchedAt: String,
    val runtimeMinutes: Int?,
    val source: String,
    val rewatch: Boolean
)

/**
 * RFC 4180 CSV for the watch ledger.
 *
 * Kept as a pure encoder so quoting, ordering and the empty-history case can be tested without a
 * device. The BOM is deliberate: Excel on Windows otherwise misreads the first header cell.
 */
object WatchHistoryCsv {

    private val header = listOf(
        "media_id",
        "title",
        "type",
        "season",
        "episode",
        "episode_title",
        "watched_at",
        "runtime_minutes",
        "source",
        "rewatch"
    )

    fun encode(rows: List<WatchHistoryCsvRow>): String {
        val out = StringBuilder()
        out.append('\uFEFF')
        out.append(header.joinToString(",")).append("\r\n")
        for (row in rows) {
            out.append(
                row.toCells().joinToString(",") { escape(it) }
            ).append("\r\n")
        }
        return out.toString()
    }

    /** Quotes a field only when it needs it, doubling embedded quotes. */
    fun escape(value: String?): String {
        val text = value.orEmpty()
        if (text.none { it == ',' || it == '"' || it == '\n' || it == '\r' }) return text
        return '"' + text.replace("\"", "\"\"") + '"'
    }

    private fun WatchHistoryCsvRow.toCells(): List<String?> = listOf(
        mediaId,
        title,
        type,
        season?.toString(),
        episode?.toString(),
        episodeTitle,
        watchedAt,
        runtimeMinutes?.toString(),
        source,
        rewatch.toString()
    )
}
