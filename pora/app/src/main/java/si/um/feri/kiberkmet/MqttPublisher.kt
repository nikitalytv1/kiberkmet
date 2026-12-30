package si.um.feri.kiberkmet

import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttException
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import org.json.JSONObject
import java.io.IOException
import java.net.URI

/** Posrednik MQTT ni dosegljiv ali je zavrnil prijavo. */
class BrokerException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * Vpisani naslov posrednika pretvori v obliko za knjižnico: "192.168.1.17" -> "tcp://192.168.1.17:1883",
 * "mqtts://primer.si" -> "ssl://primer.si:8883". Pri neveljavnem naslovu vrže [BrokerException].
 */
fun brokerUri(address: String): String {
    val text = address.trim()
    val uri = try {
        URI(if ("://" in text) text else "mqtt://$text")
    } catch (e: java.net.URISyntaxException) {
        throw BrokerException("Neveljaven naslov", e)
    }
    val secure = when (uri.scheme.lowercase()) {
        "mqtt", "tcp" -> false
        "mqtts", "ssl" -> true
        else -> throw BrokerException("Neznan protokol")
    }
    val host = uri.host ?: throw BrokerException("Manjka naslov")
    val port = if (uri.port > 0) uri.port else if (secure) 8883 else 1883
    return "${if (secure) "ssl" else "tcp"}://$host:$port"
}

/** Naslov in geslo posrednika. */
class Broker(address: String, private val password: String) {
    private val uri = brokerUri(address)

    val secure get() = uri.startsWith("ssl")

    fun sameAs(other: Broker) = uri == other.uri && password == other.password

    /** Samo preveri naslov in geslo. */
    fun check() = closeQuietly(connect())

    /** Vzpostavi povezavo; če ne uspe, vrže [BrokerException]. */
    fun connect(): MqttClient {
        try {
            val client = MqttClient(uri, MqttClient.generateClientId(), MemoryPersistence())
            client.timeToWait = TIMEOUT_SECONDS * 1000L
            try {
                client.connect(MqttConnectOptions().apply {
                    userName = USER
                    password = this@Broker.password.toCharArray()
                    connectionTimeout = TIMEOUT_SECONDS
                })
            } catch (e: MqttException) {
                closeQuietly(client)
                throw e
            }
            return client
        } catch (e: MqttException) {
            throw BrokerException("MQTT ${e.reasonCode}", e)
        }
    }

    private companion object {
        const val USER = "app" // na posredniku sme samo pisati
        const val TIMEOUT_SECONDS = 10
    }
}

private const val CLOSE_MILLIS = 300L // knjižnica počaka ves ta čas; 0 pomeni neskončno

/** Napaka ob zapiranju ne pomeni neuspele objave, saj je sporočilo takrat že potrjeno. */
private fun closeQuietly(client: MqttClient) {
    try {
        // Običajni disconnect() čaka brez omejitve, zato bi ob izgubi omrežja zajem obstal
        client.disconnectForcibly(0, CLOSE_MILLIS, client.isConnected)
    } catch (_: MqttException) {
    }
    try {
        client.close(true)
    } catch (_: MqttException) {
    }
}

/**
 * Objava sporočil na posrednika. Med ponavljajočim zajemom ([keepOpen]) vsi viri uporabljajo isto
 * odprto povezavo, sicer se po vsaki objavi zapre. Funkcije blokirajo, zato jih kliči izven glavne niti.
 */
class MqttPublisher {
    /** Po izklopu pokliči še [closeIfUnused]. */
    @Volatile
    var keepOpen = false

    private var broker: Broker? = null
    private var client: MqttClient? = null

    /** Objavi sporočilo in počaka, da posrednik potrdi prejem (QoS 1). */
    @Synchronized
    fun publish(broker: Broker, topic: String, message: JSONObject) {
        if (this.broker?.sameAs(broker) != true) close() // uporabnik je zamenjal posrednika
        val payload = message.toString().toByteArray()
        try {
            val open = client?.takeIf { it.isConnected }
            if (open != null) {
                try {
                    open.publish(topic, payload, 1, false)
                    return
                } catch (_: MqttException) {
                    // Povezava je med čakanjem lahko umrla (menjava omrežja), zato poskusimo z novo
                }
            }
            close()
            val fresh = broker.connect()
            this.broker = broker
            client = fresh
            fresh.publish(topic, payload, 1, false)
        } catch (e: MqttException) {
            close()
            throw BrokerException("MQTT ${e.reasonCode}", e)
        } finally {
            if (!keepOpen) close()
        }
    }

    @Synchronized
    fun closeIfUnused() {
        if (!keepOpen) close() // zajem je lahko medtem spet vklopljen
    }

    private fun close() {
        client?.let(::closeQuietly)
        client = null
        broker = null
    }

    companion object {
        /** Skupna vsem zaslonom in storitvi za zajem. */
        val shared = MqttPublisher()
    }
}
