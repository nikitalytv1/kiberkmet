package si.um.feri.kiberkmet

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

class Tokens(val access: String, val refresh: String)

/** Strežnik je zahtevo zavrnil s kodo [code]. */
class ApiException(val code: Int) : IOException("HTTP $code")

/** Klici na zaledje. Funkcije blokirajo, zato jih kliči izven glavne niti. */
class ApiClient(private val server: String) {

    fun login(email: String, password: String): Tokens =
        tokens(post("/api/users/login", JSONObject().put("email", email).put("password", password)))

    fun refresh(refreshToken: String): Tokens =
        tokens(post("/api/users/refresh", JSONObject().put("refreshToken", refreshToken)))

    fun send(accessToken: String, type: String, data: CapturedData<Float>) {
        val body = JSONObject()
            .put("type", type)
            .put("value", data.value.toDouble())
            .put("latitude", data.latitude)
            .put("longitude", data.longitude)
            .put("timestamp", data.timestampMillis)
        post("/api/meritve", body, accessToken)
    }

    fun publish(accessToken: String, event: Event) {
        val body = JSONObject()
            .put("tema", event.topic.key)
            .put("opis", event.description)
            .put("latitude", event.latitude)
            .put("longitude", event.longitude)
            .put("timestamp", event.timestampMillis)
        post("/api/dogodki", body, accessToken)
    }

    /** Uporabnikovi dogodki, najnovejši najprej. */
    fun events(accessToken: String): List<Event> {
        val json = JSONArray(call(request("/api/dogodki", accessToken)))
        return (0 until json.length()).mapNotNull { i ->
            val item = json.getJSONObject(i)
            val topic = EventTopic.entries.find { it.key == item.getString("tema") } ?: return@mapNotNull null
            val time = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT)
                .apply { timeZone = TimeZone.getTimeZone("UTC") }
                .parse(item.getString("occurredAt"))?.time ?: return@mapNotNull null
            val description = if (item.isNull("opis")) "" else item.getString("opis")
            Event(topic, description, time, item.getDouble("latitude"), item.getDouble("longitude"))
        }
    }

    private fun tokens(json: JSONObject) = Tokens(json.getString("accessToken"), json.getString("refreshToken"))

    private fun post(path: String, body: JSONObject, accessToken: String? = null): JSONObject =
        JSONObject(call(request(path, accessToken).post(body.toString().toRequestBody(JSON))))

    private fun request(path: String, accessToken: String?): Request.Builder {
        val request = Request.Builder().url(server.trimEnd('/') + path)
        if (accessToken != null) request.header("Authorization", "Bearer $accessToken")
        return request
    }

    private fun call(request: Request.Builder): String =
        http.newCall(request.build()).execute().use { response ->
            if (!response.isSuccessful) throw ApiException(response.code)
            response.body!!.string()
        }

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
        val http = OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build()
    }
}
