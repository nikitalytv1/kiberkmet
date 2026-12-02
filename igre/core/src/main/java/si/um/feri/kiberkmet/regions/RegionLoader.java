package si.um.feri.kiberkmet.regions;

import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.EarClippingTriangulator;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.FloatArray;
import com.badlogic.gdx.utils.ShortArray;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

import si.um.feri.kiberkmet.map.utils.MapRasterTiles;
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
        EarClippingTriangulator triangulator = new EarClippingTriangulator();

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
            triangulate(region, triangulator);
            regions.add(region);
        }
        return regions;
    }

    private static Color colorFor(String code) {
        int index = Integer.parseInt(code) - 1;
        return Color.valueOf(COLORS[Math.floorMod(index, COLORS.length)]);
    }

    /** polygon = [zunanji obroč, luknja1, luknja2, ...] v GeoJSON (lng, lat). */
    private static void addPart(Region region, JSONArray polygon, ZoomXY beginTile) {
        float[] outer = toPixels(polygon.getJSONArray(0), beginTile);
        Region.Part part = new Region.Part(makeWinding(outer, true));
        for (int h = 1; h < polygon.length(); h++) {
            part.holes.add(makeWinding(toPixels(polygon.getJSONArray(h), beginTile), false));
        }
        region.parts.add(part);

        if (region.parts.size() == 1) region.bounds.set(outer[0], outer[1], 0, 0);
        for (int i = 0; i < outer.length; i += 2) {
            region.bounds.merge(outer[i], outer[i + 1]);
        }
    }

    private static float[] toPixels(JSONArray ring, ZoomXY beginTile) {
        int n = ring.length();
        // GeoJSON obroč ponovi prvo točko na koncu; za izris in trikotnike je ne rabimo
        JSONArray first = ring.getJSONArray(0);
        JSONArray last = ring.getJSONArray(n - 1);
        if (n > 1 && first.getDouble(0) == last.getDouble(0) && first.getDouble(1) == last.getDouble(1)) n--;

        float[] out = new float[n * 2];
        for (int i = 0; i < n; i++) {
            JSONArray c = ring.getJSONArray(i);
            Vector2 p = MapRasterTiles.getPixelPosition(c.getDouble(1), c.getDouble(0), beginTile.x, beginTile.y);
            out[i * 2] = p.x;
            out[i * 2 + 1] = p.y;
        }
        return out;
    }

    /** Zunanji robovi v nasprotni smeri urinega kazalca, luknje v smeri urinega kazalca. */
    private static float[] makeWinding(float[] ring, boolean counterClockwise) {
        double area = 0;
        for (int i = 0, n = ring.length; i < n; i += 2) {
            int j = (i + 2) % n;
            area += (double) ring[i] * ring[j + 1] - (double) ring[j] * ring[i + 1];
        }
        boolean isCcw = area > 0;
        if (isCcw == counterClockwise) return ring;
        float[] reversed = new float[ring.length];
        for (int i = 0, n = ring.length / 2; i < n; i++) {
            reversed[i * 2] = ring[(n - 1 - i) * 2];
            reversed[i * 2 + 1] = ring[(n - 1 - i) * 2 + 1];
        }
        return reversed;
    }

    private static void triangulate(Region region, EarClippingTriangulator triangulator) {
        FloatArray triangles = new FloatArray();
        for (Region.Part part : region.parts) {
            float[] polygon = part.outer;
            for (float[] hole : part.holes) {
                polygon = bridgeHole(polygon, hole);
            }
            ShortArray indices = triangulator.computeTriangles(polygon);
            for (int i = 0; i < indices.size; i++) {
                int v = indices.get(i) * 2;
                triangles.add(polygon[v], polygon[v + 1]);
            }
        }
        region.triangles = triangles.toArray();
    }

    /**
     * EarClippingTriangulator ne pozna lukenj, zato luknjo povežemo z zunanjim robom
     * z "mostom" med najbližjima ogliščema; nastane en sam (enostaven) poligon.
     */
    private static float[] bridgeHole(float[] outer, float[] hole) {
        int bestO = 0, bestH = 0;
        double bestDist = Double.MAX_VALUE;
        for (int o = 0; o < outer.length; o += 2) {
            for (int h = 0; h < hole.length; h += 2) {
                double dx = outer[o] - hole[h], dy = outer[o + 1] - hole[h + 1];
                double d = dx * dx + dy * dy;
                if (d < bestDist) {
                    bestDist = d;
                    bestO = o;
                    bestH = h;
                }
            }
        }
        // outer[0..bestO], hole[bestH..] + hole[..bestH], hole[bestH], outer[bestO..]
        FloatArray result = new FloatArray(outer.length + hole.length + 4);
        result.addAll(outer, 0, bestO + 2);
        for (int i = 0; i <= hole.length; i += 2) {
            int h = (bestH + i) % hole.length;
            result.add(hole[h], hole[h + 1]);
        }
        result.addAll(outer, bestO, outer.length - bestO);
        return result.toArray();
    }
}
