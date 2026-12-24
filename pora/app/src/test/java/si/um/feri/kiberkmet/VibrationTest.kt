package si.um.feri.kiberkmet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VibrationTest {
    @Test
    fun stillPhoneHasNoVibrationInAnyPosition() {
        assertEquals(0f, vibration(List(50) { floatArrayOf(0f, 0f, 9.81f) })!!, 0.001f)
        assertEquals(0f, vibration(List(50) { floatArrayOf(5.66f, 5.66f, 5.66f) })!!, 0.001f)
    }

    @Test
    fun rotationWithoutShakingIsNotVibration() {
        val samples = listOf(floatArrayOf(9.81f, 0f, 0f), floatArrayOf(0f, 9.81f, 0f), floatArrayOf(0f, 0f, 9.81f))
        assertEquals(0f, vibration(samples)!!, 0.001f)
    }

    @Test
    fun shakingIsDeviationFromMean() {
        val samples = List(50) { floatArrayOf(0f, 0f, if (it % 2 == 0) 8.81f else 10.81f) }
        assertEquals(1f, vibration(samples)!!, 0.001f)
    }

    @Test
    fun tooFewSamplesGiveNoResult() {
        assertNull(vibration(emptyList()))
        assertNull(vibration(listOf(floatArrayOf(0f, 0f, 9.81f))))
    }
}
