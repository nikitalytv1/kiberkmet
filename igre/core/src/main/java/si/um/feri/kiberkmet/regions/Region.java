package si.um.feri.kiberkmet.regions;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Rectangle;

import java.util.ArrayList;
import java.util.List;

import si.um.feri.kiberkmet.map.MapPolygon;

/**
 * Statistična regija Slovenije (enake kode in imena kot backend STATISTICAL_REGIONS).
 * Vse koordinate so v pikslih osnovnega nivoja zemljevida (kot MapRasterTiles.getPixelPosition).
 */
public class Region {

    public final String code;   // "01".."12", enako kot SURS / backend
    public final String name;
    public final String nutsId; // npr. "SI032"
    public final Color color;

    final List<MapPolygon> parts = new ArrayList<>();
    final Rectangle bounds = new Rectangle();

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
        for (MapPolygon part : parts) {
            if (part.contains(x, y)) return true;
        }
        return false;
    }

    @Override
    public String toString() {
        return name + " (" + code + ")";
    }
}
