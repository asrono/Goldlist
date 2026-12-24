package com.goldlist.eink.logic

data class MatchFeedback(
    val isMatch: Boolean,
    val firstMismatchExpectedWord: String? = null
)

object SentenceMatcher {

    /**
     * Normalizes a sentence for fair smartphone/desktop comparison:
     * - Trims outer whitespace and collapses internal whitespace
     * - Unifies curly quotes/apostrophes to straight ASCII equivalents
     * - Lowercases so keyboard auto-capitalization never blocks a match
     * - Strips leading/trailing sentence punctuation (. ! ? … ¡ ¿)
     */
    fun normalize(input: String): String {
        val unified = input
            .replace('\u2018', '\'')
            .replace('\u2019', '\'')
            .replace('\u00B4', '\'')
            .replace('\u0060', '\'')
            .replace('\u201C', '"')
            .replace('\u201D', '"')
            .replace('\u201E', '"')
            .replace('\u00A0', ' ')
            .trim()
            .replace(Regex("\\s+"), " ")
            .lowercase()

        return unified.trimEnd('.', '!', '?', '…', '¡', '¿').trimStart('¡', '¿').trim()
    }

    fun matches(typed: String, expected: String): Boolean {
        val normExpected = normalize(expected)
        if (normExpected.isEmpty()) return typed.isNotBlank()
        return normalize(typed) == normExpected
    }

    fun evaluate(typed: String, expected: String): MatchFeedback {
        if (matches(typed, expected)) {
            return MatchFeedback(isMatch = true)
        }
        val expectedWords = expected.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val typedWords = typed.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }

        for (i in typedWords.indices) {
            if (i >= expectedWords.size) {
                return MatchFeedback(isMatch = false, firstMismatchExpectedWord = expectedWords.lastOrNull())
            }
            val normTypedWord = normalizeWord(typedWords[i])
            val normExpectedWord = normalizeWord(expectedWords[i])
            val isLastTypedWord = i == typedWords.lastIndex && !typed.endsWith(" ")
            if (isLastTypedWord) {
                if (!normExpectedWord.startsWith(normTypedWord)) {
                    return MatchFeedback(isMatch = false, firstMismatchExpectedWord = expectedWords[i])
                }
            } else {
                if (normTypedWord != normExpectedWord) {
                    return MatchFeedback(isMatch = false, firstMismatchExpectedWord = expectedWords[i])
                }
            }
        }
        return MatchFeedback(isMatch = false, firstMismatchExpectedWord = null)
    }

    private fun normalizeWord(word: String): String =
        normalize(word).trim(',', ';', ':', '.', '!', '?', '…', '"', '(', ')')
}
