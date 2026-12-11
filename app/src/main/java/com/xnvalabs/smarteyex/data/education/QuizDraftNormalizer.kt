package com.xnvalabs.smarteyex.data.education

/** A validated quiz draft with answer indices normalized to the compact choice list. */
data class QuizQuestionDraft(val prompt: String, val choices: List<String>, val correctIndex: Int)

/** Pure validation shared by the UI and JVM unit tests. */
object QuizDraftNormalizer {
    fun normalize(prompt: String, choices: List<String>, selectedOriginalIndex: Int): QuizQuestionDraft? {
        val normalizedPrompt = prompt.trim()
        if (normalizedPrompt.length !in 3..500) return null
        val populated = choices.withIndex().filter { it.value.isNotBlank() }
        if (populated.size !in 2..6) return null
        val compactCorrectIndex = populated.indexOfFirst { it.index == selectedOriginalIndex }
        if (compactCorrectIndex < 0) return null
        return QuizQuestionDraft(
            prompt = normalizedPrompt,
            choices = populated.map { it.value.trim() },
            correctIndex = compactCorrectIndex,
        )
    }
}
