package si.um.feri.kiberkmet

import android.content.Context
import androidx.core.content.edit
import org.json.JSONException
import java.io.IOException

/** Meje, od katerih naprej meritev pomeni ekstremni dogodek. */
const val EXTREME_LIGHT_LUX = 50_000f // neposredno poletno sonce
const val EXTREME_VIBRATION = 3f // m/s², močan sunek ali prevračanje

/** Isti vir objavi največ en dogodek na toliko časa, da ne zasujemo strežnika. */
const val AUTO_PAUSE_MILLIS = 10 * 60_000L

/** Tema dogodka, ki ga pomeni meritev, ali null, če je vrednost običajna. */
fun extremeTopic(source: DataSource, value: Float): EventTopic? = when {
    source == DataSource.LIGHT && value >= EXTREME_LIGHT_LUX -> EventTopic.DROUGHT
    source == DataSource.VIBRATION && value >= EXTREME_VIBRATION -> EventTopic.OTHER
    else -> null
}

/** Nastavitev samodejne objave in čas zadnje objave za vsak vir. */
class AutoPublish(context: Context) {
    private val preferences = context.getSharedPreferences("auto", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = preferences.getBoolean("enabled", true)
        set(value) = preferences.edit { putBoolean("enabled", value) }

    /** Rezervira objavo; false, če je od prejšnje minilo premalo časa. */
    fun claim(source: DataSource, now: Long): Boolean {
        if (now - preferences.getLong(source.name, 0) < AUTO_PAUSE_MILLIS) return false
        preferences.edit { putLong(source.name, now) }
        return true
    }

    /** Objava ni uspela, zato naj jo naslednja meritev poskusi znova. */
    fun release(source: DataSource) = preferences.edit { remove(source.name) }
}

/** Če je meritev ekstremna, objavi dogodek. Vrne true, če ga je objavil. */
suspend fun Context.publishIfExtreme(source: DataSource, data: CapturedData<Float>): Boolean {
    val topic = extremeTopic(source, data.value) ?: return false
    val auto = AutoPublish(this)
    if (!auto.enabled || !auto.claim(source, data.timestampMillis)) return false

    val text = if (source == DataSource.LIGHT) R.string.auto_light else R.string.auto_vibration
    val event = Event(topic, getString(text, data.value), data.timestampMillis, data.latitude, data.longitude)
    try {
        ServerSession(this).authorized { api, token -> api.publish(token, event) }
        return true
    } catch (e: IOException) {
        auto.release(source)
    } catch (e: JSONException) {
        auto.release(source)
    }
    return false
}
