package com.xnvalabs.smarteyex.data.education

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuizDraftNormalizerTest {
    @Test
    fun compactsChoicesWithoutShiftingTheSelectedAnswer() {
        val draft = QuizDraftNormalizer.normalize(
            prompt = "Apa hasilnya?",
            choices = listOf("", "Dua", "", "Tiga"),
            selectedOriginalIndex = 3,
        )
        assertEquals(listOf("Dua", "Tiga"), draft?.choices)
        assertEquals(1, draft?.correctIndex)
    }

    @Test
    fun rejectsBlankOrUnavailableCorrectChoice() {
        assertNull(QuizDraftNormalizer.normalize("Pertanyaan valid", listOf("A", "B"), 2))
        assertNull(QuizDraftNormalizer.normalize("  ", listOf("A", "B"), 0))
    }

    @Test
    fun trimsPromptAndChoices() {
        val draft = QuizDraftNormalizer.normalize("  Pertanyaan  ", listOf(" A ", " B "), 0)
        assertEquals("Pertanyaan", draft?.prompt)
        assertEquals(listOf("A", "B"), draft?.choices)
        assertEquals(0, draft?.correctIndex)
    }
}
