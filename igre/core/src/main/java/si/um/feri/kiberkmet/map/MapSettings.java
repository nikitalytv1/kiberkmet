package si.um.feri.kiberkmet.map;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;

import org.json.JSONObject;

/**
 * Nastavitve zemljevida, ki ostanejo po ponovnem zagonu: pogled, traktor, filtri in način vremena.
 * Shranjene so poleg narisanih zemelj, v ~/.kiberkmet/settings.json.
 */
public final class MapSettings {

    private static final String FILE = ".kiberkmet/settings.json";

    /** Središče pogleda in povečava kamere; NaN, dokler pogled še ni bil shranjen. */
    public double lat = Double.NaN;
    public double lng = Double.NaN;
    public double zoom = Double.NaN;

    /** Položaj in smer traktorja; NaN, če ob zadnjem shranjevanju igralec ni bil v traktorju. */
    public double tractorLat = Double.NaN;
    public double tractorLng = Double.NaN;
    public double tractorHeading;

    /** Izbrani filtri; null pomeni brez filtra. */
    public String use;
    public String region;
    public String crop;

    public WeatherLayer.Mode weather = WeatherLayer.Mode.AUTO;

    private String saved = ""; // vsebina datoteke, da ne pišemo brez sprememb

    public boolean hasView() {
        return !Double.isNaN(lat) && !Double.isNaN(lng) && zoom > 0;
    }

    public boolean hasTractor() {
        return !Double.isNaN(tractorLat) && !Double.isNaN(tractorLng);
    }

    /** Pokvarjena ali manjkajoča datoteka ne ustavi igre, ostanejo privzete nastavitve. */
    public static MapSettings load() {
        MapSettings settings = new MapSettings();
        FileHandle file = Gdx.files.external(FILE);
        if (!file.exists()) return settings;
        try {
            JSONObject json = new JSONObject(file.readString("UTF-8"));
            settings.lat = json.optDouble("lat");
            settings.lng = json.optDouble("lng");
            settings.zoom = json.optDouble("zoom");
            JSONObject tractor = json.optJSONObject("tractor");
            if (tractor != null) {
                settings.tractorLat = tractor.optDouble("lat");
                settings.tractorLng = tractor.optDouble("lng");
                settings.tractorHeading = tractor.optDouble("heading", 0);
            }
            settings.use = json.optString("use", null);
            settings.region = json.optString("region", null);
            settings.crop = json.optString("crop", null);
            settings.weather = json.optEnum(WeatherLayer.Mode.class, "weather", WeatherLayer.Mode.AUTO);
            settings.saved = settings.toJson();
        } catch (RuntimeException e) {
            Gdx.app.error("Nastavitve", "Nastavitev zemljevida ni bilo mogoče prebrati", e);
            return new MapSettings();
        }
        return settings;
    }

    /** Zapiše nastavitve, če so se od zadnjega zapisa spremenile. */
    public void save() {
        String json = toJson();
        if (json.equals(saved)) return;
        saved = json; // tudi ob napaki, da je ne ponavljamo ob vsakem klicu
        try {
            // najprej v začasno datoteko, da ob prekinitvi ne ostane pokvarjena
            FileHandle file = Gdx.files.external(FILE);
            FileHandle tmp = file.sibling(file.name() + ".tmp");
            tmp.writeString(json, false, "UTF-8");
            tmp.moveTo(file);
        } catch (RuntimeException e) {
            Gdx.app.error("Nastavitve", "Nastavitev zemljevida ni bilo mogoče shraniti", e);
        }
    }

    private String toJson() {
        JSONObject json = new JSONObject();
        if (hasView()) json.put("lat", lat).put("lng", lng).put("zoom", zoom);
        if (hasTractor()) {
            json.put("tractor", new JSONObject()
                .put("lat", tractorLat).put("lng", tractorLng).put("heading", tractorHeading));
        }
        // JSONObject.put s vrednostjo null polja ne zapiše
        return json.put("use", use).put("region", region).put("crop", crop).put("weather", weather.name()).toString(2);
    }
}
