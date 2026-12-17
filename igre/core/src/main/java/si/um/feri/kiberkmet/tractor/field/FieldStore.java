package si.um.feri.kiberkmet.tractor.field;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.math.Vector2;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;

import si.um.feri.kiberkmet.map.utils.Geolocation;
import si.um.feri.kiberkmet.map.utils.MapRasterTiles;
import si.um.feri.kiberkmet.map.utils.ZoomXY;

/**
 * Shranjevanje narisanih zemelj na disk, da ostanejo tudi po ponovnem zagonu igre.
 * <p>
 * Datoteka je GeoJSON (FeatureCollection poligonov z lastnostjo "name") v domači mapi
 * uporabnika, poleg predpomnilnika ploščic: ~/.kiberkmet/fields.geojson.
 * Koordinate so [dolžina, širina] kot v spletni aplikaciji, zato jih je kasneje mogoče
 * poslati tudi v backend.
 */
public final class FieldStore {

    private static final String FILE = ".kiberkmet/fields.geojson";

    private FieldStore() {
    }

    private static FileHandle file() {
        return Gdx.files.external(FILE);
    }

    /** Prebere shranjene zemlje v layer. Pokvarjena ali manjkajoča datoteka ne ustavi igre. */
    public static void load(FieldLayer layer, ZoomXY beginTile) {
        FileHandle file = file();
        if (!file.exists()) return;
        try {
            JSONArray features = new JSONObject(file.readString("UTF-8")).getJSONArray("features");
            for (int f = 0; f < features.length(); f++) {
                JSONObject feature = features.getJSONObject(f);
                String name = feature.getJSONObject("properties").optString("name", "Zemlja " + (f + 1));
                JSONArray ring = feature.getJSONObject("geometry").getJSONArray("coordinates").getJSONArray(0);
                int n = ring.length() - 1; // GeoJSON ponovi prvo točko na koncu
                if (n < FieldLayer.MIN_POINTS) continue;
                float[] vertices = new float[n * 2];
                for (int i = 0; i < n; i++) {
                    JSONArray c = ring.getJSONArray(i);
                    Vector2 p = MapRasterTiles.getPixelPosition(c.getDouble(1), c.getDouble(0), beginTile.x, beginTile.y);
                    vertices[i * 2] = p.x;
                    vertices[i * 2 + 1] = p.y;
                }
                layer.addField(name, vertices);
            }
            Gdx.app.log("Zemlje", "naloženih " + layer.getFields().size() + " iz " + file.path());
        } catch (Exception e) {
            Gdx.app.error("Zemlje", "Shranjenih zemelj ni bilo mogoče prebrati", e);
        }
    }

    public static void save(List<Field> fields, ZoomXY beginTile) {
        JSONArray features = new JSONArray();
        for (Field field : fields) {
            float[] v = field.getVertices();
            JSONArray ring = new JSONArray();
            for (int i = 0; i <= v.length; i += 2) {
                int k = i % v.length; // zadnja točka = prva (zaprt obroč)
                Geolocation g = MapRasterTiles.getGeolocation(v[k], v[k + 1], beginTile.x, beginTile.y);
                ring.put(new JSONArray().put(round(g.lng)).put(round(g.lat)));
            }
            features.put(new JSONObject()
                .put("type", "Feature")
                .put("properties", new JSONObject().put("name", field.name))
                .put("geometry", new JSONObject()
                    .put("type", "Polygon")
                    .put("coordinates", new JSONArray().put(ring))));
        }
        JSONObject geojson = new JSONObject().put("type", "FeatureCollection").put("features", features);
        try {
            // najprej v začasno datoteko, da ob prekinitvi ne ostane pokvarjena datoteka
            FileHandle tmp = file().sibling("fields.geojson.tmp");
            tmp.writeString(geojson.toString(2), false, "UTF-8");
            tmp.moveTo(file());
        } catch (Exception e) {
            Gdx.app.error("Zemlje", "Zemelj ni bilo mogoče shraniti", e);
        }
    }

    private static double round(double value) {
        return Math.round(value * 1e7) / 1e7; // ~1 cm natančnost
    }
}
