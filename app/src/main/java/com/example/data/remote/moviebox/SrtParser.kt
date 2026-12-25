package com.example.data.remote.moviebox

import androidx.compose.runtime.Immutable

@Immutable
data class SubtitleCue(
  val startMs: Long,
  val endMs: Long,
  val text: String,
)

object SrtParser {
  internal const val MAX_INPUT_CHARS = 2_000_000
  internal const val MAX_CUES = 8_000

  private val TIMESTAMP_LINE =
    Regex("""(\d{1,2}:)?\d{1,2}:\d{2}[,.]\d{1,3}\s*-->\s*(\d{1,2}:)?\d{1,2}:\d{2}[,.]\d{1,3}""")
  private val SCRIPT_OR_STYLE_BLOCK =
    Regex("""<(script|style)[^>]*>.*?</\1>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
  private val HTML_TAG = Regex("""<[^>]+>""")
  private val ASS_OVERRIDE_TAG = Regex("""\{\\[^}]*\}""")

  fun parse(rawContent: String): List<SubtitleCue> {
    if (rawContent.isBlank()) return emptyList()
    val bounded =
      if (rawContent.length > MAX_INPUT_CHARS) rawContent.substring(0, MAX_INPUT_CHARS)
      else rawContent
    val strippedBom = bounded.removePrefix("\uFEFF").replace("\uFEFF", "")
    val normalized = strippedBom.replace("\r\n", "\n").replace("\r", "\n").trim()
    val blocks = normalized.split(Regex("\n{2,}"))
    val cues = ArrayList<SubtitleCue>(blocks.size.coerceAtMost(MAX_CUES))

    for (block in blocks) {
      if (cues.size >= MAX_CUES) break
      val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
      if (lines.isEmpty()) continue
      val timeLineIdx = lines.indexOfFirst { TIMESTAMP_LINE.containsMatchIn(it) }
      if (timeLineIdx < 0) continue

      val timeParts = lines[timeLineIdx].split("-->")
      if (timeParts.size < 2) continue
      val startMs = parseTimestampMs(timeParts[0].trim())
      val endMs = parseTimestampMs(timeParts[1].trim().substringBefore(" "))
      if (startMs < 0 || endMs <= startMs) continue

      val captionText =
        lines
          .drop(timeLineIdx + 1)
          .joinToString("\n") { line ->
            val noScripts = SCRIPT_OR_STYLE_BLOCK.replace(line, "")
            val noAss = ASS_OVERRIDE_TAG.replace(noScripts, "")
            HTML_TAG.replace(noAss, "").replace("\\N", "\n").replace("\\n", "\n").trim()
          }
          .trim()
      if (captionText.isNotEmpty()) {
        cues.add(SubtitleCue(startMs = startMs, endMs = endMs, text = captionText))
      }
    }
    return cues.sortedWith(compareBy<SubtitleCue> { it.startMs }.thenBy { it.endMs })
  }

  /**
   * Finds all active cues at [positionMs] (with optional [offsetMs] subtitle timing shift),
   * supporting overlapping timestamps in sorted order (Fix 22, U7).
   */
  fun findActiveCues(
    cues: List<SubtitleCue>,
    positionMs: Long,
    offsetMs: Long = 0L,
  ): List<SubtitleCue> {
    if (cues.isEmpty()) return emptyList()
    val targetMs = positionMs - offsetMs
    if (targetMs < 0L) return emptyList()

    // Upper bound via binary search: first index with startMs > targetMs
    var low = 0
    var high = cues.size
    while (low < high) {
      val mid = (low + high) ushr 1
      if (cues[mid].startMs <= targetMs) {
        low = mid + 1
      } else {
        high = mid
      }
    }
    if (low == 0) return emptyList()

    val active = mutableListOf<SubtitleCue>()
    for (i in 0 until low) {
      val cue = cues[i]
      if (targetMs in cue.startMs..cue.endMs) {
        active.add(cue)
      }
    }
    return active
  }

  fun findActiveCueText(
    cues: List<SubtitleCue>,
    positionMs: Long,
    offsetMs: Long = 0L,
  ): String? {
    val active = findActiveCues(cues, positionMs, offsetMs)
    if (active.isEmpty()) return null
    return active.joinToString("\n") { it.text }.takeIf { it.isNotBlank() }
  }

  fun findActiveCue(
    cues: List<SubtitleCue>,
    positionMs: Long,
    offsetMs: Long = 0L,
  ): SubtitleCue? {
    val active = findActiveCues(cues, positionMs, offsetMs)
    if (active.isEmpty()) return null
    if (active.size == 1) return active.first()
    return SubtitleCue(
      startMs = active.minOf { it.startMs },
      endMs = active.maxOf { it.endMs },
      text = active.joinToString("\n") { it.text },
    )
  }

  private fun parseTimestampMs(token: String): Long {
    val clean = token.replace(',', '.').trim()
    val secAndMillis = clean.split('.')
    val hms = secAndMillis[0].split(':')
    val millis =
      secAndMillis.getOrNull(1)?.padEnd(3, '0')?.take(3)?.toLongOrNull() ?: 0L
    return when (hms.size) {
      3 -> {
        val h = hms[0].toLongOrNull() ?: return -1L
        val m = hms[1].toLongOrNull() ?: return -1L
        val s = hms[2].toLongOrNull() ?: return -1L
        ((h * 3600) + (m * 60) + s) * 1000L + millis
      }
      2 -> {
        val m = hms[0].toLongOrNull() ?: return -1L
        val s = hms[1].toLongOrNull() ?: return -1L
        ((m * 60) + s) * 1000L + millis
      }
      else -> -1L
    }
  }
}
