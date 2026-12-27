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

    /** Pošlje meritev in vrne besedilo z izidom. */
    suspend fun send(source: DataSource, data: CapturedData<Float>): Int = withContext(Dispatchers.IO) {
        val access = preferences.getString("access", null) ?: return@withContext R.string.upload_logged_out
        val api = ApiClient(server)
        val type = source.name.lowercase()
        try {
            try {
                api.send(access, type, data)
            } catch (e: ApiException) {
                if (e.code != 401) throw e
                // Dostopni žeton velja le 15 minut: pridobimo novega in poskusimo še enkrat
                val tokens = api.refresh(preferences.getString("refresh", "")!!)
                save(tokens)
                api.send(tokens.access, type, data)
            }
            R.string.upload_ok
        } catch (e: ApiException) {
            if (e.code != 401) return@withContext R.string.upload_failed
            preferences.edit { remove("access").remove("refresh") }
            R.string.upload_logged_out
        } catch (e: IOException) {
            R.string.upload_failed
        } catch (e: JSONException) {
            R.string.upload_failed
        }
    }

    private fun save(tokens: Tokens) = preferences.edit {
        putString("access", tokens.access)
        putString("refresh", tokens.refresh)
    }
}

/** Rezultat zajema prikaže na zaslonu in uspešno meritev pošlje na strežnik. */
suspend fun Context.publishAndSend(source: DataSource, result: CaptureResult) {
    CaptureStore.publish(source, result)
    if (result is CaptureResult.Success) UploadStatus.latest.value = ServerSession(this).send(source, result.data)
}
