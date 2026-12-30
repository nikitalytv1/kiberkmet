package si.um.feri.kiberkmet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExtremeTest {
    @Test
    fun valuesOverLimitAreEvents() {
        assertEquals(EventTopic.DROUGHT, extremeTopic(DataSource.LIGHT, EXTREME_LIGHT_LUX))
        assertEquals(EventTopic.OTHER, extremeTopic(DataSource.VIBRATION, 5f))
    }

    @Test
    fun ordinaryValuesAreNot() {
        assertNull(extremeTopic(DataSource.LIGHT, 400f))
        assertNull(extremeTopic(DataSource.VIBRATION, 0.2f))
        assertNull(extremeTopic(DataSource.BATTERY, 100f))
    }
}
