package si.um.feri.kiberkmet

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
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

    private fun tokens(json: JSONObject) = Tokens(json.getString("accessToken"), json.getString("refreshToken"))

    private fun post(path: String, body: JSONObject, accessToken: String? = null): JSONObject {
        val request = Request.Builder()
            .url(server.trimEnd('/') + path)
            .post(body.toString().toRequestBody(JSON))
        if (accessToken != null) request.header("Authorization", "Bearer $accessToken")
        http.newCall(request.build()).execute().use { response ->
            if (!response.isSuccessful) throw ApiException(response.code)
            return JSONObject(response.body!!.string())
        }
    }

    private companion object {
        val JSON = "application/json; charset=utf-8".toMediaType()
        val http = OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build()
    }
}
