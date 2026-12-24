package com.goldlist.eink.logic

enum class NotepadStatus(val symbol: String) {
    QUEUED("☐"),
    DONE("✓")
}

data class NotepadLine(
    val index: Int,
    val status: NotepadStatus,
    val text: String
) {
    fun format(): String = "${status.symbol} $text"
}

/**
 * Plain-text bullet-journal style Notepad parser & formatter.
 * Every non-empty line starts with a clear e-ink status symbol:
 * - "☐ word" = queued (waiting to be turned into a Goldlist sentence)
 * - "✓ word" = processed (already added to a Headlist, kept visible as history)
 */
object NotepadParser {

    fun parse(rawText: String): List<NotepadLine> {
        if (rawText.isBlank()) return emptyList()
        val result = mutableListOf<NotepadLine>()
        rawText.lines().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) return@forEach

            val (status, content) = parseSingleLine(trimmed)
            if (content.isNotEmpty()) {
                result.add(NotepadLine(index = result.size, status = status, text = content))
            }
        }
        return result
    }

    fun normalizeText(rawText: String): String =
        parse(rawText).joinToString("\n") { it.format() }

    fun queuedLines(rawText: String): List<NotepadLine> =
        parse(rawText).filter { it.status == NotepadStatus.QUEUED }

    fun doneCount(rawText: String): Int =
        parse(rawText).count { it.status == NotepadStatus.DONE }

    /**
     * Prepends one or more new words/phrases (split by newline) as queued ("☐")
     * right at the top of the notepad so fresh words are immediately visible,
     * avoiding exact duplicates that are already queued.
     */
    fun addWords(rawText: String, input: String): String {
        val existing = parse(rawText).toMutableList()
        val existingQueuedLower = existing
            .filter { it.status == NotepadStatus.QUEUED }
            .map { it.text.lowercase() }
            .toMutableSet()

        val newLines = input
            .lines()
            .map { parseSingleLine(it.trim()).second }
            .filter { it.isNotEmpty() }
            .filter { existingQueuedLower.add(it.lowercase()) }
            .map { NotepadLine(index = 0, status = NotepadStatus.QUEUED, text = it) }

        if (newLines.isEmpty()) return formatLines(existing)

        val combined = newLines + existing
        return formatLines(combined)
    }

    /**
     * Marks the first matching queued line (or specific line index) as DONE ("✓").
     */
    fun markDone(rawText: String, wordText: String): String {
        val lines = parse(rawText).toMutableList()
        val targetLower = wordText.trim().lowercase()
        val matchIdx = lines.indexOfFirst {
            it.status == NotepadStatus.QUEUED && it.text.lowercase() == targetLower
        }
        if (matchIdx == -1) return rawText
        lines[matchIdx] = lines[matchIdx].copy(status = NotepadStatus.DONE)
        return formatLines(lines)
    }

    fun toggleLineAt(rawText: String, index: Int): String {
        val lines = parse(rawText).toMutableList()
        if (index !in lines.indices) return rawText
        val cur = lines[index]
        val toggled = if (cur.status == NotepadStatus.QUEUED) NotepadStatus.DONE else NotepadStatus.QUEUED
        lines[index] = cur.copy(status = toggled)
        return formatLines(lines)
    }

    fun deleteLineAt(rawText: String, index: Int): String {
        val lines = parse(rawText).toMutableList()
        if (index !in lines.indices) return rawText
        lines.removeAt(index)
        return formatLines(lines)
    }

    /**
     * Conflict-safe merge of two notepad texts edited on different devices:
     * - Preserves order from the newer device first, then appends any unseen words from the older device.
     * - If the same word is marked DONE ("✓") on either device, DONE wins so processed words don't re-queue.
     */
    fun mergeTexts(newerText: String, olderText: String): String {
        val newerLines = parse(newerText)
        val olderLines = parse(olderText)
        if (olderLines.isEmpty()) return formatLines(newerLines)
        if (newerLines.isEmpty()) return formatLines(olderLines)

        val doneKeys = mutableSetOf<String>()
        (newerLines + olderLines).forEach { line ->
            if (line.status == NotepadStatus.DONE) {
                doneKeys.add(line.text.lowercase())
            }
        }

        val seenKeys = mutableSetOf<String>()
        val merged = mutableListOf<NotepadLine>()

        (newerLines + olderLines).forEach { line ->
            val key = line.text.lowercase()
            if (seenKeys.add(key)) {
                val finalStatus = if (key in doneKeys) NotepadStatus.DONE else line.status
                merged.add(line.copy(status = finalStatus))
            }
        }
        return formatLines(merged)
    }

    private fun formatLines(lines: List<NotepadLine>): String =
        lines.joinToString("\n") { it.format() }

    private fun parseSingleLine(trimmed: String): Pair<NotepadStatus, String> {
        return when {
            trimmed.startsWith("✓") -> NotepadStatus.DONE to trimmed.removePrefix("✓").trim()
            trimmed.startsWith("✔") -> NotepadStatus.DONE to trimmed.removePrefix("✔").trim()
            trimmed.startsWith("☑") -> NotepadStatus.DONE to trimmed.removePrefix("☑").trim()
            trimmed.startsWith("[x]", ignoreCase = true) -> NotepadStatus.DONE to trimmed.substring(3).trim()
            trimmed.startsWith("☐") -> NotepadStatus.QUEUED to trimmed.removePrefix("☐").trim()
            trimmed.startsWith("[ ]") -> NotepadStatus.QUEUED to trimmed.substring(3).trim()
            trimmed.startsWith("- ") -> NotepadStatus.QUEUED to trimmed.removePrefix("- ").trim()
            trimmed.startsWith("• ") -> NotepadStatus.QUEUED to trimmed.removePrefix("• ").trim()
            else -> NotepadStatus.QUEUED to trimmed
        }
    }
}
