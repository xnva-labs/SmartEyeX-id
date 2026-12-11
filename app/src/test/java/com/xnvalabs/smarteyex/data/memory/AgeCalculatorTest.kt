package com.xnvalabs.smarteyex.data.memory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class AgeCalculatorTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val now = Calendar.getInstance(utc).apply { clear(); set(2026, 10, 6, 12, 0, 0) }.timeInMillis // 6 Nov 2026

    private fun age(s: String) = AgeCalculator.ageYears(s, now, utc)

    @Test fun birthdayAlreadyPassedThisYear() = assertEquals(31, age("17/08/1995"))
    @Test fun birthdayNotYetThisYear() = assertEquals(30, age("20-12-1995"))
    @Test fun birthdayToday() = assertEquals(31, age("06.11.1995"))
    @Test fun isoFormat() = assertEquals(31, age("1995-08-17"))
    @Test fun indonesianMonthName() = assertEquals(31, age("17 Agustus 1995"))
    @Test fun lahirPrefixIsIgnored() = assertEquals(31, age("lahir 17 agustus 1995 di Cirebon"))
    @Test fun yearOnlyAssumesBirthdayNotYetPassed() = assertEquals(29, age("1996"))
    @Test fun invalidDateIsRejected() { assertNull(age("31/02/1995")); assertNull(age("32/01/1995")) }
    @Test fun futureDateIsRejected() = assertNull(age("01/01/2030"))
    @Test fun absurdAgeIsRejected() = assertNull(age("01/01/1850"))
    @Test fun freeTextWithoutDateIsNull() { assertNull(age("")); assertNull(age("   ")); assertNull(age("anak ke-3")) }
}
