package si.um.feri.kiberkmet

import android.content.Context
import android.security.NetworkSecurityPolicy
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.decodeBase64
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

/** Izid zadnjega pošiljanja (id besedila), da ga zaslon lahko prikaže. */
object UploadStatus {
    val latest = MutableStateFlow<Int?>(null)
}

/** Kdaj poteče žeton JWT; 0, če tega ni mogoče prebrati. */
fun tokenExpiryMillis(token: String): Long = try {
    JSONObject(token.split(".")[1].decodeBase64()!!.utf8()).getLong("exp") * 1000
} catch (_: RuntimeException) {
    0
} catch (_: JSONException) {
    0
}

/**
 * Prijava na strežnik. Shranimo naslov in žetona, gesla računa nikoli. Če je vpisan posrednik
 * MQTT, gredo meritve in dogodki prek njega, sicer prek HTTP. Prijava in branje sta vedno HTTP.
 */
class ServerSession(context: Context) {
    private val preferences = context.getSharedPreferences("server", Context.MODE_PRIVATE)

    val server get() = preferences.getString("server", null) ?: "http://10.0.2.2:5001"
    val loggedIn get() = preferences.getString("refresh", null) != null

    /** Naslov posrednika MQTT; prazno pomeni pošiljanje prek HTTP. */
    val broker get() = preferences.getString("broker", null).orEmpty()

    /** Skupno geslo telefonov za posrednika (ne geslo računa); potrebno je tudi za zajem v ozadju. */
    val brokerPassword get() = preferences.getString("brokerPassword", null).orEmpty()

    /** Preveri račun in posrednika; shrani šele, ko oba delujeta. */
    suspend fun login(server: String, email: String, password: String, broker: String, brokerPassword: String) =
        withContext(Dispatchers.IO) {
            val tokens = ApiClient(server).login(email, password)
            if (broker.isNotEmpty()) allowedBroker(broker, brokerPassword).check()
            preferences.edit {
                putString("server", server)
                putString("broker", broker)
                putString("brokerPassword", brokerPassword)
            }
            save(tokens)
        }

    /** Pošlje sporočilo na strežnik, prek posrednika MQTT ali neposredno prek HTTP. */
    suspend fun send(message: Message) {
        if (broker.isEmpty()) {
            authorized { api, token -> api.send(token, message) }
        } else withContext(Dispatchers.IO) {
            message.body.put("token", tokenForBroker())
            MqttPublisher.shared.publish(allowedBroker(broker, brokerPassword), message.topic, message.body)
        }
    }

    private fun allowedBroker(address: String, password: String): Broker {
        val broker = Broker(address, password)
        // Enako kot pri HTTP: brez šifriranja samo v razvojni različici
        if (!broker.secure && !NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted) {
            throw BrokerException("Povezava ni šifrirana")
        }
        return broker
    }

    /**
     * Posrednik poteklega žetona ne zavrne, zato ga osvežimo vnaprej. Če zaledje ne teče, pošljemo
     * starega: sporočilo počaka na posredniku, zaledje pa žeton sprejme še 24 ur po poteku.
     */
    private fun tokenForBroker(): String {
        val access = preferences.getString("access", null) ?: throw ApiException(401)
        val remaining = tokenExpiryMillis(access) - System.currentTimeMillis()
        if (remaining > MIN_REMAINING_MILLIS) return access
        return try {
            refresh(ApiClient(server))
        } catch (e: IOException) {
            if (e is ApiException && e.code == 401 || remaining < -MAX_EXPIRED_MILLIS) throw e
            access
        }
    }

    /** Dostopni žeton velja le 15 minut; ta vrne novega. */
    private fun refresh(api: ApiClient): String {
        val tokens = try {
            api.refresh(preferences.getString("refresh", "")!!)
        } catch (refused: ApiException) {
            if (refused.code == 401) preferences.edit { remove("access").remove("refresh") }
            throw refused
        }
        save(tokens)
        return tokens.access
    }

    /**
     * Izvede klic s prijavo in ob poteklem žetonu poskusi še enkrat z novim.
     * Če uporabnik ni prijavljen, vrže [ApiException] s kodo 401.
     */
    suspend fun <T> authorized(call: (ApiClient, String) -> T): T = withContext(Dispatchers.IO) {
        val access = preferences.getString("access", null) ?: throw ApiException(401)
        val api = ApiClient(server)
        try {
            call(api, access)
        } catch (e: ApiException) {
            if (e.code != 401) throw e
            call(api, refresh(api))
        }
    }

    /** Pošlje meritev in vrne besedilo z izidom. */
    suspend fun send(source: DataSource, data: CapturedData<Float>): Int = try {
        send(measurementMessage(source, data))
        R.string.upload_ok
    } catch (e: ApiException) {
        if (e.code == 401) R.string.upload_logged_out else R.string.upload_failed
    } catch (e: IOException) {
        R.string.upload_failed
    } catch (e: JSONException) {
        R.string.upload_failed
    }

    private fun save(tokens: Tokens) = preferences.edit {
        putString("access", tokens.access)
        putString("refresh", tokens.refresh)
    }

    private companion object {
        const val MIN_REMAINING_MILLIS = 60_000L
        const val MAX_EXPIRED_MILLIS = 23 * 60 * 60_000L // zaledje dovoli 24 ur, uro pustimo za dostavo
    }
}

/** Rezultat zajema prikaže na zaslonu in uspešno meritev pošlje na strežnik. */
suspend fun Context.publishAndSend(source: DataSource, result: CaptureResult) {
    CaptureStore.publish(source, result)
    if (result !is CaptureResult.Success) return
    UploadStatus.latest.value = ServerSession(this).send(source, result.data)
    if (publishIfExtreme(source, result.data)) UploadStatus.latest.value = R.string.auto_published
}
