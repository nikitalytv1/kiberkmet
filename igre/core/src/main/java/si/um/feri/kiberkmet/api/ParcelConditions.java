package si.um.feri.kiberkmet.api;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Net;
import org.json.JSONArray;
import org.json.JSONObject;
import si.um.feri.kiberkmet.map.utils.Geolocation;

import java.util.Locale;
import java.util.function.Consumer;

/** Open-Meteo za trenutno stanje in shranjena analiza SoilGrids iz /api/parcele. */
public final class ParcelConditions {
    private Net.HttpRequest pending;

    public void cancel() {
        Net.HttpRequest old = pending;
        pending = null;
        if (old != null) Gdx.net.cancelHttpRequest(old);
    }

    public void load(Geolocation location, Consumer<JSONObject> callback) {
        cancel();
        Net.HttpRequest request = new Net.HttpRequest(Net.HttpMethods.GET);
        pending = request;
        request.setTimeOut(10000);
        request.setUrl(String.format(Locale.ROOT,
            "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
            + "&current=temperature_2m,relative_humidity_2m,precipitation,soil_temperature_0cm,soil_moisture_0_to_1cm"
            + ",cloud_cover,wind_speed_10m,snowfall,is_day",
            location.lat, location.lng));
        Gdx.net.sendHttpRequest(request, new Net.HttpResponseListener() {
            private void finish(JSONObject data) {
                Gdx.app.postRunnable(() -> {
                    if (pending != request) return;
                    pending = null;
                    callback.accept(data);
                });
            }

            public void handleHttpResponse(Net.HttpResponse response) {
                try {
                    finish(response.getStatus().getStatusCode() == 200
                        ? new JSONObject(response.getResultAsString()).optJSONObject("current") : null);
                } catch (RuntimeException e) {
                    finish(null);
                }
            }

            public void failed(Throwable error) { finish(null); }
            public void cancelled() { }
        });
    }

    public static String value(JSONObject data, String key, double scale, String unit) {
        double n = data == null ? Double.NaN : data.optDouble(key, Double.NaN);
        return Double.isFinite(n) ? String.format(Locale.ROOT, "%.1f", n * scale).replace('.', ',') + unit : "-";
    }

    public static double mean(JSONObject source, String key) {
        if (source == null) return Double.NaN;
        JSONObject compact = source.optJSONObject(key);
        if (compact != null) return compact.optDouble("mean");
        if (source.has(key)) return source.optDouble(key);
        JSONObject properties = source == null ? null : source.optJSONObject("properties");
        JSONArray layers = properties == null ? null : properties.optJSONArray("layers");
        if (layers == null) return Double.NaN;
        for (int i = 0; i < layers.length(); i++) {
            JSONObject layer = layers.optJSONObject(i);
            if (layer == null || !key.equals(layer.optString("name"))) continue;
            JSONArray depths = layer.optJSONArray("depths");
            JSONObject first = depths == null ? null : depths.optJSONObject(0);
            JSONObject values = first == null ? null : first.optJSONObject("values");
            if (values != null) return values.optDouble("mean");
        }
        return Double.NaN;
    }

    private static String soil(JSONObject source, String key, String unit) {
        double n = mean(source, key);
        return Double.isFinite(n) ? String.format(Locale.ROOT, "%.1f", n / 10).replace('.', ',') + unit : "-";
    }

    public static String analysis(JSONObject data) {
        if (data == null) return "";
        JSONObject physical = data.optJSONObject("physicalSoil");
        String ph = soil(data.optJSONObject("chemicalProperties"), "phh2o", "");
        String clay = soil(physical, "clay", " %");
        String sand = soil(physical, "sand", " %");
        if (ph.equals("-") && clay.equals("-") && sand.equals("-")) return "";
        return "pH " + ph + "     Glina " + clay + "     Pesek " + sand;
    }
}
