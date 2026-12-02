package si.um.feri.kiberkmet.regions;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Intersector;
import com.badlogic.gdx.math.Rectangle;

import java.util.ArrayList;
import java.util.List;

/**
 * Statistična regija Slovenije (enake kode in imena kot backend STATISTICAL_REGIONS).
 * Vse koordinate so v pikslih osnovnega nivoja zemljevida (kot MapRasterTiles.getPixelPosition).
 */
public class Region {

    /** En del regije: zunanji rob in morebitne luknje. */
    static final class Part {
        final float[] outer;            // x0, y0, x1, y1, ...
        final List<float[]> holes = new ArrayList<>();

        Part(float[] outer) {
            this.outer = outer;
        }
    }

    public final String code;   // "01".."12", enako kot SURS / backend
    public final String name;
    public final String nutsId; // npr. "SI032"
    public final Color color;

    final List<Part> parts = new ArrayList<>();
    final Rectangle bounds = new Rectangle();
    float[] triangles = new float[0]; // trikotniki za zapolnitev: x1,y1,x2,y2,x3,y3,...

    Region(String code, String name, String nutsId, Color color) {
        this.code = code;
        this.name = name;
        this.nutsId = nutsId;
        this.color = color;
    }

    /** Pravokotnik, ki obsega regijo (piksli zemljevida). */
    public Rectangle getBounds() {
        return bounds;
    }

    /** Ali točka (v pikslih zemljevida) leži v regiji. */
    public boolean contains(float x, float y) {
        if (!bounds.contains(x, y)) return false;
        for (Part part : parts) {
            if (!Intersector.isPointInPolygon(part.outer, 0, part.outer.length, x, y)) continue;
            boolean inHole = false;
            for (float[] hole : part.holes) {
                if (Intersector.isPointInPolygon(hole, 0, hole.length, x, y)) {
                    inHole = true;
                    break;
                }
            }
            if (!inHole) return true;
        }
        return false;
    }

    @Override
    public String toString() {
        return name + " (" + code + ")";
    }
}
