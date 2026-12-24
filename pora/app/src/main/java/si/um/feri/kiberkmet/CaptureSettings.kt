package si.um.feri.kiberkmet

import android.content.Context
import androidx.core.content.edit

/** Vrstni red se ujema s seznamom interval_units v strings.xml. */
enum class IntervalUnit(val millis: Long) {
    SECONDS(1_000),
    MINUTES(60_000),
    HOURS(3_600_000)
}

/** Krajši interval nima smisla: tresenje se meri 2 sekundi, nato čakamo še na lokacijo. */
const val MIN_INTERVAL_MILLIS = 5_000L

/** Interval v milisekundah ali null, če vnos ni celo število ali je interval prekratek. */
fun intervalMillis(amount: String, unit: IntervalUnit): Long? =
    amount.trim().toIntOrNull()
        ?.let { it * unit.millis }
        ?.takeIf { it >= MIN_INTERVAL_MILLIS }

data class CaptureSetting(val enabled: Boolean, val amount: String, val unit: IntervalUnit) {
    val intervalMillis: Long? get() = intervalMillis(amount, unit)
}

/** Trajne nastavitve zajema, za vsak vir posebej. */
class CaptureSettings(context: Context) {
    private val preferences = context.getSharedPreferences("capture", Context.MODE_PRIVATE)

    operator fun get(source: DataSource) = CaptureSetting(
        enabled = preferences.getBoolean("${source.name}_enabled", false),
        amount = preferences.getString("${source.name}_amount", null) ?: "10",
        unit = IntervalUnit.entries.find { it.name == preferences.getString("${source.name}_unit", null) }
            ?: IntervalUnit.MINUTES
    )

    operator fun set(source: DataSource, setting: CaptureSetting) = preferences.edit {
        putBoolean("${source.name}_enabled", setting.enabled)
        putString("${source.name}_amount", setting.amount)
        putString("${source.name}_unit", setting.unit.name)
    }

    fun anyEnabled() = DataSource.entries.any { this[it].enabled }
}
