package com.rk3326.carlauncher.core.lyrics

/**
 * Lightweight, allocation-conscious LRC parser and binary-search line lookup.
 * Supports `[mm:ss.xx]`, `[mm:ss.xxx]`, `[mm:ss:xx]`, `[mm:ss]`, multiple timestamps per line,
 * `[offset:+/-ms]`, ignores metadata tags (`[ar:]`, `[ti:]`, etc.), and strips inline `<mm:ss.xx>` tags.
 */
object LrcParser {

    private val TIMESTAMP_REGEX = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val OFFSET_REGEX = Regex("""^\[offset:\s*([+-]?\d+)\s*]$""", RegexOption.IGNORE_CASE)
    private val INLINE_TAG_REGEX = Regex("""<\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?>""")
    private val METADATA_LINE_REGEX = Regex("""^\[[a-zA-Z]{2,}:.*]$""")

    fun parse(raw: String, source: String = "lrc"): LrcDocument {
        if (raw.isBlank()) return LrcDocument.EMPTY

        val normalized = raw.removePrefix("\uFEFF")
        val rawLines = normalized.lineSequence()

        var offsetMs = 0L
        val parsed = ArrayList<LrcLine>(64)

        for (rawLine in rawLines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            val offsetMatch = OFFSET_REGEX.matchEntire(line)
            if (offsetMatch != null) {
                offsetMs = offsetMatch.groupValues[1].toLongOrNull() ?: 0L
                continue
            }

            val matches = TIMESTAMP_REGEX.findAll(line).toList()
            if (matches.isEmpty()) {
                // Skip metadata headers such as [ar:...], [ti:...], [al:...], [by:...]
                continue
            }

            val lastEnd = matches.last().range.last + 1
            val lyricText = if (lastEnd < line.length) {
                line.substring(lastEnd)
                    .replace(INLINE_TAG_REGEX, "")
                    .trim()
            } else {
                ""
            }

            for (match in matches) {
                val minutes = match.groupValues[1].toLongOrNull() ?: continue
                val seconds = match.groupValues[2].toLongOrNull() ?: continue
                if (seconds >= 60) continue

                val fracRaw = match.groupValues[3]
                val millis = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }

                val timestampMs = minutes * 60_000L + seconds * 1_000L + millis
                parsed.add(LrcLine(timeMs = timestampMs, text = lyricText))
            }
        }

        if (parsed.isEmpty()) {
            // Fall back to plain unsynced text if present (skipping metadata tag lines)
            val plain = normalized.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !METADATA_LINE_REGEX.matches(it) }
                .map { LrcLine(timeMs = 0L, text = it) }
                .toList()
            return if (plain.isEmpty()) {
                LrcDocument.EMPTY
            } else {
                LrcDocument(lines = plain, isSynced = false, source = source)
            }
        }

        // Standard LRC offset convention: positive offset shifts lyrics earlier (subtract from timestamp)
        val adjusted = if (offsetMs != 0L) {
            parsed.map { it.copy(timeMs = (it.timeMs - offsetMs).coerceAtLeast(0L)) }
        } else {
            parsed
        }

        val sorted = adjusted.sortedBy { it.timeMs }
        return LrcDocument(lines = sorted, isSynced = true, source = source)
    }

    /**
     * Pure O(log N) binary search returning the index of the largest line with `timeMs <= positionMs`,
     * or `-1` if `lines` is empty or `positionMs` is before the first line.
     */
    fun findActiveLineIndex(lines: List<LrcLine>, positionMs: Long): Int {
        if (lines.isEmpty() || positionMs < lines[0].timeMs) return -1

        var low = 0
        var high = lines.lastIndex
        var result = 0

        while (low <= high) {
            val mid = (low + high) ushr 1
            val midTime = lines[mid].timeMs
            if (midTime <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }
}
