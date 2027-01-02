package si.um.feri.kiberkmet.tractor.field;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.EarClippingTriangulator;
import com.badlogic.gdx.math.Intersector;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.ShortArray;
import si.um.feri.kiberkmet.map.Land;
import si.um.feri.kiberkmet.map.utils.Constants;
import si.um.feri.kiberkmet.map.utils.Geolocation;
import si.um.feri.kiberkmet.map.utils.MapRasterTiles;

/** Zemlja (njiva), ki jo igralec obriše s traktorjem. Oglišča so v pikslih zemljevida. */
public class Field implements Land {

    public String name;
    final float[] vertices;  // x0, y0, x1, y1, ...
    final float[] triangles; // za zapolnitev: x1,y1,x2,y2,x3,y3,...
    public final Color color; // vsaka zemlja ima svojo barvo
    private final Vector2 center;

    Field(String name, float[] vertices, Color color) {
        this.name = name;
        this.vertices = vertices;
        this.color = color;
        ShortArray indices = new EarClippingTriangulator().computeTriangles(vertices);
        triangles = new float[indices.size * 2];
        for (int i = 0; i < indices.size; i++) {
            int v = indices.get(i) * 2;
            triangles[i * 2] = vertices[v];
            triangles[i * 2 + 1] = vertices[v + 1];
        }
        center = computeCenter();
    }

    public int pointCount() {
        return vertices.length / 2;
    }

    public Rectangle bounds() {
        Rectangle box = new Rectangle(vertices[0], vertices[1], 0, 0);
        for (int i = 2; i < vertices.length; i += 2) box.merge(vertices[i], vertices[i + 1]);
        return box;
    }

    // Približek na lokalnem merilu Mercatorjeve projekcije.
    public double hectares(double latitude) {
        double metres = 40075016.686 * Math.cos(Math.toRadians(latitude))
            / (MapRasterTiles.TILE_SIZE * Math.pow(2, Constants.ZOOM));
        double twiceArea = 0;
        for (int i = 0; i < vertices.length; i += 2) {
            int j = (i + 2) % vertices.length;
            twiceArea += (double) vertices[i] * vertices[j+1] - (double) vertices[j] * vertices[i+1];
        }
        return Math.abs(twiceArea) * metres * metres / 20000;
    }

    /** Površina v hektarih iz geografskih oglišč na sferi Zemlje. */
    public double hectares(int beginTileX, int beginTileY) {
        final double earth = 6371008.8;
        double sum = 0;
        for (int i = 0; i < vertices.length; i += 2) {
            int j = (i + 2) % vertices.length;
            Geolocation a = MapRasterTiles.getGeolocation(vertices[i], vertices[i+1], beginTileX, beginTileY);
            Geolocation b = MapRasterTiles.getGeolocation(vertices[j], vertices[j+1], beginTileX, beginTileY);
            sum += Math.toRadians(b.lng - a.lng) * (2 + Math.sin(Math.toRadians(a.lat))
                + Math.sin(Math.toRadians(b.lat)));
        }
        return Math.abs(sum) * earth * earth / 20000;
    }

    public float[] getVertices() {
        return vertices;
    }

    public boolean contains(float x, float y) {
        return Intersector.isPointInPolygon(vertices, 0, vertices.length, x, y);
    }

    @Override
    public String name() { return name; }

    @Override
    public float[] ring() { return vertices; }

    @Override
    public Vector2 center() {
        return center;
    }

    /**
     * Težišče poligona; pri močno vbočeni obliki lahko leži zunaj, takrat vzamemo
     * težišče največjega trikotnika, ki je vedno znotraj.
     */
    private Vector2 computeCenter() {
        double area = 0, cx = 0, cy = 0;
        for (int i = 0, n = vertices.length; i < n; i += 2) {
            int j = (i + 2) % n;
            double cross = (double) vertices[i] * vertices[j + 1] - (double) vertices[j] * vertices[i + 1];
            area += cross;
            cx += (vertices[i] + vertices[j]) * cross;
            cy += (vertices[i + 1] + vertices[j + 1]) * cross;
        }
        if (Math.abs(area) > 1e-9) {
            Vector2 c = new Vector2((float) (cx / (3 * area)), (float) (cy / (3 * area)));
            if (contains(c.x, c.y)) return c;
        }
        float best = -1;
        Vector2 c = new Vector2(vertices[0], vertices[1]);
        for (int i = 0; i + 5 < triangles.length; i += 6) {
            float a = Math.abs((triangles[i + 2] - triangles[i]) * (triangles[i + 5] - triangles[i + 1])
                - (triangles[i + 4] - triangles[i]) * (triangles[i + 3] - triangles[i + 1]));
            if (a > best) {
                best = a;
                c.set((triangles[i] + triangles[i + 2] + triangles[i + 4]) / 3f,
                    (triangles[i + 1] + triangles[i + 3] + triangles[i + 5]) / 3f);
            }
        }
        return c;
    }
}
