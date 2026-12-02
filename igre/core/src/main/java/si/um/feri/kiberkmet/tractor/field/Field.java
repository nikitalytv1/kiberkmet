package si.um.feri.kiberkmet.tractor.field;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.EarClippingTriangulator;
import com.badlogic.gdx.math.Intersector;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.ShortArray;

/** Zemlja (njiva), ki jo igralec obriše s traktorjem. Oglišča so v pikslih zemljevida. */
public class Field {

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

    public float[] getVertices() {
        return vertices;
    }

    public boolean contains(float x, float y) {
        return Intersector.isPointInPolygon(vertices, 0, vertices.length, x, y);
    }

    /** Točka znotraj zemlje (za napis in teleport traktorja). */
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
