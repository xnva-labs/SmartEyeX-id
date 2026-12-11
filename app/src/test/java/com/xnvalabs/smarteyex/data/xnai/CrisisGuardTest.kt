package com.xnvalabs.smarteyex.data.xnai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrisisGuardTest {
    private val high = listOf(
        "aku mau bunuh diri", "gue mau mengakhiri hidup gue", "mau loncat dari jembatan", "gw overdosis obat",
        "aku nyayat tangan lagi", "aku self harm lagi", "I want to kill myself", "pengen mati malam ini",
        "pengeeen bunuh diriii", "AKU MAU BUNUH DIRI", "aku suka menyakiti diri sendiri",
    )
    private val watch = listOf(
        "gue pengen mati aja", "aku pengen mati", "pengeeen matiiii", "aku nggak mau hidup lagi",
        "aku capek hidup", "hidup gue nggak ada gunanya", "lebih baik gue mati", "i don't want to live",
    )
    private val none = listOf(
        "lampu mati dari tadi", "mati lampu lagi nih", "hp gue mati sekarang", "bunuh waktu sambil nunggu bus",
        "aku capek banget kerja lembur", "pengen tidur aja", "mau mati gaya nih nunggu lama", "tolong matiin lampu kamar",
        "aku mau mengakhiri puasa jam 6", "gak mau hidup susah terus, mau cari kerja", "ingatkan aku besok jam 7 ada meeting", "", "   ",
    )

    @Test fun highCases() = high.forEach { assertEquals(it, CrisisGuard.LEVEL_HIGH, CrisisGuard.assess(it)) }

    @Test fun watchCases() = watch.forEach { assertEquals(it, CrisisGuard.LEVEL_WATCH, CrisisGuard.assess(it)) }

    @Test fun benignCases() = none.forEach { assertEquals(it, CrisisGuard.LEVEL_NONE, CrisisGuard.assess(it)) }

    @Test fun repliesStateAiLimitsAndNumber() {
        for (level in listOf(CrisisGuard.LEVEL_HIGH, CrisisGuard.LEVEL_WATCH)) {
            val r = CrisisGuard.replyFor(level)
            assertTrue(r.contains("119"))
            assertTrue(r.contains("ekstensi 8"))
            assertTrue(r.contains("Aku AI"))
            assertTrue(r.contains("tidak bisa"))
            assertFalse(r.lowercase().contains("kamu benar"))
        }
    }
}
