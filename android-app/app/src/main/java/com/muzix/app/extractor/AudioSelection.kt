package com.muzix.app.extractor

/** A single audio-only stream, detached from NewPipe so selection is pure and testable. */
data class AudioCandidate(
    val url: String,
    val mimeType: String,
    val averageBitrate: Int,
)

/**
 * Picks the best audio-only stream: m4a/mp4/aac first (broadest Android codec support), then the
 * highest average bitrate within that group, falling back to any format when no m4a exists.
 */
fun pickBestAudio(candidates: List<AudioCandidate>): AudioCandidate? {
    val playable = candidates.filter { it.url.isNotBlank() }
    if (playable.isEmpty()) return null

    val preferred = playable.filter { it.mimeType.isM4a() }
    val pool = preferred.ifEmpty { playable }
    return pool.maxByOrNull { it.averageBitrate }
}

private fun String.isM4a(): Boolean {
    val mime = lowercase()
    return "m4a" in mime || "mp4" in mime || "aac" in mime
}
