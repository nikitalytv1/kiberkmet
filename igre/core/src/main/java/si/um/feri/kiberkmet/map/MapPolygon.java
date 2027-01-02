package si.um.feri.kiberkmet.map;

import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.EarClippingTriangulator;
import com.badlogic.gdx.math.Intersector;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.FloatArray;
import com.badlogic.gdx.utils.ShortArray;
import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;

import si.um.feri.kiberkmet.map.utils.MapRasterTiles;
import si.um.feri.kiberkmet.map.utils.ZoomXY;

/** En poligon GeoJSON v koordinatah zemljevida. Regije in parcele uporabljajo isti izris. */
public final class MapPolygon {
    private final float[] outer;
    private final List<float[]> holes = new ArrayList<>();
    private final float[] triangles;
    public final Rectangle bounds = new Rectangle();

    public MapPolygon(JSONArray rings, ZoomXY beginTile) {
        outer = makeWinding(toPixels(rings.getJSONArray(0), beginTile), true);
        bounds.set(outer[0], outer[1], 0, 0);
        for (int i = 2; i < outer.length; i += 2) bounds.merge(outer[i], outer[i + 1]);

        // Trikotnike pripravimo samo ob nalaganju, robove pa ohranimo za obris.
        float[] polygon = outer;
        for (int i = 1; i < rings.length(); i++) {
            float[] hole = makeWinding(toPixels(rings.getJSONArray(i), beginTile), false);
            holes.add(hole);
            polygon = bridgeHole(polygon, hole);
        }
        ShortArray indices = new EarClippingTriangulator().computeTriangles(polygon);
        triangles = new float[indices.size * 2];
        for (int i = 0; i < indices.size; i++) {
            int v = indices.get(i) * 2;
            triangles[i * 2] = polygon[v];
            triangles[i * 2 + 1] = polygon[v + 1];
        }
    }

    /** Oglišča zunanjega roba (x, y, x, y ...). */
    public float[] ring() { return outer; }

    public boolean contains(float x, float y) {
        if (!Intersector.isPointInPolygon(outer, 0, outer.length, x, y)) return false;
        for (float[] hole : holes) {
            if (Intersector.isPointInPolygon(hole, 0, hole.length, x, y)) return false;
        }
        return true;
    }

    public boolean nearEdge(float x, float y, float tolerance) {
        for (int i = 0, j = outer.length - 2; i < outer.length; j = i, i += 2) {
            if (Intersector.distanceSegmentPoint(outer[j], outer[j+1], outer[i], outer[i+1], x, y)
                <= tolerance) return true;
        }
        return false;
    }

    public boolean intersects(float[] other) {
        for (int i = 0; i < other.length; i += 2) {
            if (contains(other[i], other[i + 1])) return true;
        }
        for (int i = 0; i < outer.length; i += 2) {
            if (Intersector.isPointInPolygon(other, 0, other.length, outer[i], outer[i + 1])) return true;
        }
        java.util.List<float[]> rings = new java.util.ArrayList<>(holes);
        rings.add(outer);
        for(float[] edge:rings) for(int i=0;i<edge.length;i+=2) for(int j=0;j<other.length;j+=2) {
            int a=(i+2)%edge.length,b=(j+2)%other.length;
            if(Intersector.intersectSegments(edge[i],edge[i+1],edge[a],edge[a+1],
                other[j],other[j+1],other[b],other[b+1],null)) return true;
        }
        return false;
    }

    public boolean inside(float[] area) {
        for (int i = 0; i < outer.length; i += 2) {
            if (!Intersector.isPointInPolygon(area, 0, area.length, outer[i], outer[i + 1])) return false;
        }
        return true;
    }

    // Pri majhni oznaki uporabimo točko na parceli, ne mesta klika ob oznaki.
    public Vector2 samplePoint() {
        Vector2 p = bounds.getCenter(new Vector2());
        if (contains(p.x, p.y)) return p;
        for (int i = 0; i < triangles.length; i += 6) {
            p.set((triangles[i]+triangles[i+2]+triangles[i+4])/3f,
                  (triangles[i+1]+triangles[i+3]+triangles[i+5])/3f);
            if (contains(p.x, p.y)) return p;
        }
        return p.set(outer[0], outer[1]);
    }

    public void fill(ShapeRenderer shapes) {
        float[] t = triangles;
        for (int i = 0; i < t.length; i += 6) {
            shapes.triangle(t[i], t[i + 1], t[i + 2], t[i + 3], t[i + 4], t[i + 5]);
        }
    }

    public void outline(ShapeRenderer shapes, float width) {
        drawRing(shapes, outer, width);
        for (float[] hole : holes) drawRing(shapes, hole, width);
    }

    private static void drawRing(ShapeRenderer shapes, float[] ring, float width) {
        for (int i = 0, n = ring.length; i < n; i += 2) {
            int j = (i + 2) % n;
            shapes.rectLine(ring[i], ring[i + 1], ring[j], ring[j + 1], width);
        }
    }

    private static float[] toPixels(JSONArray ring, ZoomXY beginTile) {
        int n = ring.length();
        // GeoJSON obroč ponovi prvo točko na koncu; za izris in trikotnike je ne rabimo
        JSONArray first = ring.getJSONArray(0);
        JSONArray last = ring.getJSONArray(n - 1);
        if (n > 1 && first.getDouble(0) == last.getDouble(0) && first.getDouble(1) == last.getDouble(1)) n--;

        if (n < 3) throw new IllegalArgumentException("Poligon potrebuje vsaj tri oglišča.");
        float[] out = new float[n * 2];
        for (int i = 0; i < n; i++) {
            JSONArray c = ring.getJSONArray(i);
            double lng = c.getDouble(0), lat = c.getDouble(1);
            if (!(lng >= -180 && lng <= 180 && lat >= -90 && lat <= 90)) {
                throw new IllegalArgumentException("Neveljavne koordinate GeoJSON.");
            }
            Vector2 p = MapRasterTiles.getPixelPosition(lat, lng, beginTile.x, beginTile.y);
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
