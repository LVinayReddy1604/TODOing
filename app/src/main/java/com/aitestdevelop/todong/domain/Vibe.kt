package com.aitestdevelop.todong.domain

import java.text.BreakIterator

/** Splits a free-text vibe like "🎸 band practice" into an emoji and a label. */
object Vibe {
    const val DEFAULT_EMOJI = "✨"

    data class Parsed(val emoji: String, val label: String)

    fun parse(raw: String?): Parsed? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val it = BreakIterator.getCharacterInstance().apply { setText(text) }
        val end = it.next()
        val first = if (end == BreakIterator.DONE) text else text.substring(0, end)
        return if (isEmoji(first)) {
            Parsed(first, text.substring(first.length).trim())
        } else {
            Parsed(DEFAULT_EMOJI, text)
        }
    }

    private fun isEmoji(grapheme: String): Boolean {
        val cp = grapheme.codePointAt(0)
        return cp >= 0x1F000 ||
            cp in 0x2600..0x27BF ||
            cp in 0x2B00..0x2BFF ||
            cp in 0x2190..0x21FF ||
            Character.getType(cp) == Character.OTHER_SYMBOL.toInt() ||
            grapheme.contains('️')
    }
}
