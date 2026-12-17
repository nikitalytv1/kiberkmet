package si.um.feri.kiberkmet.regions;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

import si.um.feri.kiberkmet.map.MapPolygon;
import si.um.feri.kiberkmet.map.utils.ZoomXY;

/**
 * Prebere statistične regije iz GeoJSON datoteke v assets/regions/.
 * <p>
 * Datoteka je izvleček iz istega vira kot v spletni aplikaciji (GISCO NUTS3, glej
 * backend/services/region.service.js), z enakimi kodami (01..12) in imeni regij.
 */
public final class RegionLoader {

    public static final String DEFAULT_FILE = "regions/slovenia_regions.geojson";

    // ena barva na regijo, po kodi 01..12
    private static final String[] COLORS = {
        "4E79A7", // 01 Pomurska
        "F28E2B", // 02 Podravska
        "E15759", // 03 Koroska
        "76B7B2", // 04 Savinjska
        "59A14F", // 05 Zasavska
        "EDC948", // 06 Posavska
        "B07AA1", // 07 Jugovzhodna Slovenija
        "FF9DA7", // 08 Osrednjeslovenska
        "9C755F", // 09 Gorenjska
        "2F9E44", // 10 Primorsko-notranjska
        "845EF7", // 11 Goriska
        "1C7ED6", // 12 Obalno-kraska
    };

    private RegionLoader() {
    }

    public static List<Region> load(FileHandle file, ZoomXY beginTile) {
        JSONObject geojson = new JSONObject(file.readString("UTF-8"));
        JSONArray features = geojson.getJSONArray("features");
        List<Region> regions = new ArrayList<>();

        for (int f = 0; f < features.length(); f++) {
            JSONObject feature = features.getJSONObject(f);
            JSONObject props = feature.getJSONObject("properties");
            String code = props.getString("regionCode");
            Region region = new Region(code, props.getString("regionName"),
                props.optString("nutsId", null), colorFor(code));

            JSONObject geometry = feature.getJSONObject("geometry");
            JSONArray coords = geometry.getJSONArray("coordinates");
            if ("Polygon".equals(geometry.getString("type"))) {
                addPart(region, coords, beginTile);
            } else { // MultiPolygon
                for (int p = 0; p < coords.length(); p++) {
                    addPart(region, coords.getJSONArray(p), beginTile);
                }
            }
            regions.add(region);
        }
        return regions;
    }

    private static Color colorFor(String code) {
        int index = Integer.parseInt(code) - 1;
        return Color.valueOf(COLORS[Math.floorMod(index, COLORS.length)]);
    }

    private static void addPart(Region region, JSONArray rings, ZoomXY beginTile) {
        MapPolygon part = new MapPolygon(rings, beginTile);
        if (region.parts.isEmpty()) region.bounds.set(part.bounds);
        else region.bounds.merge(part.bounds);
        region.parts.add(part);
    }
}
