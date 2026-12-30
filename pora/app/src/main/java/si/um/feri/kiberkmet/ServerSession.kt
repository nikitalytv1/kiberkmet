package si.um.feri.kiberkmet

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONException
import java.io.IOException

/** Izid zadnjega pošiljanja (id besedila), da ga zaslon lahko prikaže. */
object UploadStatus {
    val latest = MutableStateFlow<Int?>(null)
}

/** Prijava na strežnik. Shranimo samo naslov in žetona, gesla nikoli. */
class ServerSession(context: Context) {
    private val preferences = context.getSharedPreferences("server", Context.MODE_PRIVATE)

    val server get() = preferences.getString("server", null) ?: "http://10.0.2.2:5001"
    val loggedIn get() = preferences.getString("refresh", null) != null

    suspend fun login(server: String, email: String, password: String) = withContext(Dispatchers.IO) {
        val tokens = ApiClient(server).login(email, password)
        preferences.edit { putString("server", server) }
        save(tokens)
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
            // Dostopni žeton velja le 15 minut
            val tokens = try {
                api.refresh(preferences.getString("refresh", "")!!)
            } catch (refused: ApiException) {
                if (refused.code == 401) preferences.edit { remove("access").remove("refresh") }
                throw refused
            }
            save(tokens)
            call(api, tokens.access)
        }
    }

    /** Pošlje meritev in vrne besedilo z izidom. */
    suspend fun send(source: DataSource, data: CapturedData<Float>): Int = try {
        authorized { api, token -> api.send(token, source.name.lowercase(), data) }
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
}

/** Rezultat zajema prikaže na zaslonu in uspešno meritev pošlje na strežnik. */
suspend fun Context.publishAndSend(source: DataSource, result: CaptureResult) {
    CaptureStore.publish(source, result)
    if (result !is CaptureResult.Success) return
    UploadStatus.latest.value = ServerSession(this).send(source, result.data)
    if (publishIfExtreme(source, result.data)) UploadStatus.latest.value = R.string.auto_published
}
