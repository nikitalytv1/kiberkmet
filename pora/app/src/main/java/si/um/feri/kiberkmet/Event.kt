package si.um.feri.kiberkmet

import androidx.annotation.StringRes

/** Teme dogodkov; [key] je ime, ki ga pozna strežnik. */
enum class EventTopic(val key: String, @param:StringRes val title: Int) {
    HAIL("toca", R.string.topic_hail),
    FROST("pozeba", R.string.topic_frost),
    DROUGHT("susa", R.string.topic_drought),
    FLOOD("poplava", R.string.topic_flood),
    PESTS("skodljivci", R.string.topic_pests),
    OTHER("drugo", R.string.topic_other)
}

data class Event(
    val topic: EventTopic,
    val description: String,
    val timestampMillis: Long,
    val latitude: Double,
    val longitude: Double
)
