package si.um.feri.kiberkmet

import org.json.JSONObject

/** Podatek za strežnik: [path] je pot za HTTP, [topic] tema MQTT, vsebina je pri obeh enaka. */
class Message(val path: String, val topic: String, val body: JSONObject)

fun measurementMessage(source: DataSource, data: CapturedData<Float>): Message {
    val type = source.name.lowercase()
    val body = JSONObject()
        .put("type", type)
        .put("value", data.value.toDouble())
        .put("latitude", data.latitude)
        .put("longitude", data.longitude)
        .put("timestamp", data.timestampMillis)
    return Message("/api/meritve", "kiberkmet/meritve/$type", body)
}

fun eventMessage(event: Event): Message {
    val body = JSONObject()
        .put("tema", event.topic.key)
        .put("opis", event.description)
        .put("latitude", event.latitude)
        .put("longitude", event.longitude)
        .put("timestamp", event.timestampMillis)
    return Message("/api/dogodki", "kiberkmet/dogodki/${event.topic.key}", body)
}
