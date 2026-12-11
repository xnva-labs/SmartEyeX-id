package com.xnvalabs.smarteyex.data.live

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualQuestionTest {
    @Test
    fun recognizesQuestionsAboutWhatTheCameraSees() {
        val positives = listOf(
            "ini apa?", "Itu apa sih", "apa ini", "apa itu", "tolong ini apa", "ini benda apa", "itu makanan apa ya",
            "apa yang kamu lihat", "kamu lihat apa sekarang", "lu bisa lihat ini nggak", "apa yang terlihat di kamera",
            "ada apa di depan saya", "di depan saya ada apa", "di sekitar saya ada apa", "ada tangga di depan?",
            "ada orang di sebelah kiri", "bacakan tulisan di papan itu", "baca label kemasan ini", "tulisannya apa",
            "itu bertuliskan apa", "warnanya apa", "warna apa baju itu", "jelaskan yang kamu lihat", "deskripsikan pemandangan ini",
            "ada berapa orang di sini", "aman nggak nyebrang sekarang", "apakah ada mobil lewat", "ada lubang di depan",
        )
        for (p in positives) assertTrue("harus visual: $p", VisualQuestion.isVisual(p))
    }

    @Test
    fun generalKnowledgeQuestionsAreNotVisual() {
        val negatives = listOf(
            "apa itu fotosintesis", "apa itu kecerdasan buatan", "siapa presiden pertama indonesia", "berapa jumlah penduduk jakarta",
            "ceritakan tentang sejarah borobudur", "kenapa langit biru", "jam berapa sekarang", "cuaca hari ini bagaimana",
            "halo apa kabar", "aku capek banget hari ini", "rekomendasi film dong", "tolong jelaskan cara kerja mesin",
        )
        for (n in negatives) assertFalse("bukan visual: $n", VisualQuestion.isVisual(n))
    }

    @Test
    fun voiceCommandsAreNeverVisualQuestions() {
        val commands = listOf(
            "buka kamera live", "matikan kamera", "putar lagu yang ada di depan", "nyalakan lampu di sekitar", "cari tulisan tentang kucing",
            "catat apa yang ada di depan", "hentikan kamera live", "ganti lagu ini apa", "naikkan volume", "ingatkan aku baca tulisan itu",
        )
        for (c in commands) assertFalse("perintah: $c", VisualQuestion.isVisual(c))
    }

    @Test
    fun emptyAndVeryLongTextAreNotVisual() {
        assertFalse(VisualQuestion.isVisual(""))
        assertFalse(VisualQuestion.isVisual("   "))
        assertFalse(VisualQuestion.isVisual("ini apa " + "x ".repeat(200)))
    }

    @Test
    fun punctuationAndCaseDoNotMatter() {
        assertTrue(VisualQuestion.isVisual("INI APA?!"))
        assertTrue(VisualQuestion.isVisual("Ada apa, di depan saya...?"))
    }
}
