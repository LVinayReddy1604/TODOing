package com.aitestdevelop.todong

import com.aitestdevelop.todong.data.local.GoogleTaskEntity
import com.aitestdevelop.todong.data.repo.TodoRepository.Companion.buildAgenda
import com.aitestdevelop.todong.domain.TaskType
import com.aitestdevelop.todong.domain.Vibe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class VibeTest {
    @Test fun emojiAndText() = assertEquals(Vibe.Parsed("🎸", "band practice"), Vibe.parse("🎸 band practice"))
    @Test fun textOnly() = assertEquals(Vibe.Parsed("✨", "gym"), Vibe.parse("gym"))
    @Test fun emojiOnly() = assertEquals(Vibe.Parsed("🏋️", ""), Vibe.parse("🏋️"))
    @Test fun zwjEmoji() = assertEquals("👩‍💻", Vibe.parse("👩‍💻 coding")!!.emoji)
    @Test fun blank() = assertNull(Vibe.parse("   "))

    @Test
    fun completedGoogleTaskShowsAsDone() {
        val d = LocalDate.of(2026, 12, 10)
        val g = GoogleTaskEntity("g1", "l1", "My Tasks", "Learn SQL", "watch https://youtu.be/abcdefghijk", d, true, 1L, null, 1L)
        val items = buildAgenda(d, emptyList(), emptyList(), emptyList(), true, listOf(g))
        assertEquals(1, items.size)
        assertTrue(items[0].done)
        assertEquals(TaskType.GOOGLE_TASK, items[0].type)
        assertEquals("https://youtu.be/abcdefghijk", items[0].link)
    }
}
