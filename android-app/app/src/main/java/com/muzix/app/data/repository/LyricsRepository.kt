package com.muzix.app.data.repository

import com.muzix.app.data.youtube.YoutubeFacade
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException

/**
 * Lyrics without a lyrics service: reads the video's description through the extractor
 * and keeps the part that looks like lyrics. Uploaders commonly paste the text there,
 * often under a "Lyrics" header or between section markers such as `[Verse 1]`.
 */
@Singleton
class LyricsRepository @Inject constructor(
    private val youtube: YoutubeFacade,
) {

    /** Lyrics for [videoId], or null when the description has none or extraction fails. */
    suspend fun lyricsFor(videoId: String): String? {
        if (videoId.isBlank()) return null
        return try {
            extractLyrics(youtube.description(videoId).orEmpty())
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            android.util.Log.w("Lyrics", "description failed for $videoId", error)
            null
        }
    }
}

private val LyricsHeader = Regex("""^[^\p{L}\p{N}]*lyrics?\b.*$""", RegexOption.IGNORE_CASE)

/** A line that is only a section marker, e.g. `[Verse]`, `[Chorus: x2]`. Timestamps don't match. */
private val SectionHeader = Regex("""^\[[A-Za-z][^\]]*]\s*$""")

/** The same marker in front of real text, e.g. `[Verse 1] I walked home`. */
private val LeadingSectionHeader = Regex("""^\[[A-Za-z][^\]]*]\s*""")

/**
 * Pulls lyrics out of a video [description].
 *
 * Text after a "Lyrics" header is kept, or text from the first section marker when there
 * is no header. Section markers are dropped, and a description with neither a header nor
 * a marker is treated as ordinary prose and returns null.
 */
fun extractLyrics(description: String): String? {
    if (description.isBlank()) return null
    val lines = normalizeDescription(description)
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .lines()
        .map { it.trim() }

    val headerIndex = lines.indexOfFirst { LyricsHeader.matches(it) }
    val sectionIndex = lines.indexOfFirst { LeadingSectionHeader.containsMatchIn(it) }
    val start = when {
        headerIndex >= 0 -> headerIndex + 1
        sectionIndex >= 0 -> sectionIndex
        else -> return null
    }

    val lyrics = lines.drop(start).mapNotNull { line ->
        when {
            line.isBlank() -> null
            SectionHeader.matches(line) -> null
            else -> line.replaceFirst(LeadingSectionHeader, "").trim().ifBlank { null }
        }
    }
    return lyrics.takeIf { it.isNotEmpty() }?.joinToString("\n")
}

private val LineBreak = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
private val HtmlTag = Regex("""<[^>]+>""")

/**
 * NewPipe hands back the description as raw HTML joined by `<br>` on a single line.
 * Turn it back into plain text lines before anything line-based runs.
 */
internal fun normalizeDescription(raw: String): String =
    raw.replace(LineBreak, "\n")
        .replace(HtmlTag, "")
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&nbsp;", " ")
