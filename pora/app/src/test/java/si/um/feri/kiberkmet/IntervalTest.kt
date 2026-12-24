package si.um.feri.kiberkmet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IntervalTest {
    @Test
    fun convertsEveryUnit() {
        assertEquals(30_000L, intervalMillis("30", IntervalUnit.SECONDS))
        assertEquals(600_000L, intervalMillis("10", IntervalUnit.MINUTES))
        assertEquals(7_200_000L, intervalMillis(" 2 ", IntervalUnit.HOURS))
    }

    @Test
    fun largestInputDoesNotOverflow() {
        assertEquals(35_996_400_000L, intervalMillis("9999", IntervalUnit.HOURS))
    }

    @Test
    fun rejectsTooShortInterval() {
        assertNull(intervalMillis("4", IntervalUnit.SECONDS))
        assertEquals(5_000L, intervalMillis("5", IntervalUnit.SECONDS))
        assertNull(intervalMillis("0", IntervalUnit.HOURS))
    }

    @Test
    fun rejectsInvalidInput() {
        for (text in listOf("", " ", "abc", "1.5", "-3", "99999999999")) {
            assertNull(text, intervalMillis(text, IntervalUnit.MINUTES))
        }
    }
}
