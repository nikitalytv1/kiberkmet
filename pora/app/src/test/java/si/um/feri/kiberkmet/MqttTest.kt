package si.um.feri.kiberkmet

import okio.ByteString.Companion.encodeUtf8
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MqttTest {
    @Test
    fun addressGetsProtocolAndPort() {
        assertEquals("tcp://192.168.1.17:1883", brokerUri(" 192.168.1.17 "))
        assertEquals("tcp://10.0.2.2:1884", brokerUri("10.0.2.2:1884"))
        assertEquals("tcp://primer.si:1883", brokerUri("mqtt://primer.si"))
        assertEquals("ssl://primer.si:8883", brokerUri("mqtts://primer.si"))
    }

    @Test
    fun wrongAddressIsRefused() {
        for (address in listOf("", "http://primer.si", "a b", "mqtt://")) {
            assertThrows(address, BrokerException::class.java) { brokerUri(address) }
        }
    }

    @Test
    fun topicsMatchBackend() {
        val measurement = measurementMessage(DataSource.LIGHT, CapturedData(12.5f, 1000L, 46.1, 15.6))
        assertEquals("kiberkmet/meritve/light", measurement.topic)
        assertEquals(12.5, measurement.body.getDouble("value"), 0.0)
        assertEquals(1000L, measurement.body.getLong("timestamp"))

        val event = eventMessage(Event(EventTopic.HAIL, "Toča", 2000L, 46.1, 15.6))
        assertEquals("kiberkmet/dogodki/toca", event.topic)
        assertEquals("Toča", event.body.getString("opis"))
    }

    @Test
    fun tokenExpiryIsRead() {
        val payload = """{"userId":"č?>","exp":1700000000}""".encodeUtf8().base64Url().trimEnd('=')
        assertEquals(1_700_000_000_000L, tokenExpiryMillis("glava.$payload.podpis"))
        assertEquals(0L, tokenExpiryMillis("ni žeton"))
    }
}
