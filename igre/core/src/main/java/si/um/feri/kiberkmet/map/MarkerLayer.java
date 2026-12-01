package si.um.feri.kiberkmet.map;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;

import si.um.feri.kiberkmet.map.utils.Geolocation;
import si.um.feri.kiberkmet.map.utils.MapRasterTiles;
import si.um.feri.kiberkmet.map.utils.ZoomXY;

/** Izriše markerje (geolokacije) na rastrskem zemljevidu. */
public class MarkerLayer implements Disposable {

    private static final float RADIUS = 10f;  // piksli zaslona
    private static final int SEGMENTS = 24;   // fiksno, ker samodejno število pri majhnem polmeru izrodi krog

    private final ZoomXY beginTile;
    private final ShapeRenderer shapeRenderer = new ShapeRenderer();
    private final Array<Geolocation> markers = new Array<>();

    public MarkerLayer(ZoomXY beginTile) {
        this.beginTile = beginTile;
    }

    public void add(Geolocation location) {
        markers.add(location);
    }

    public void render(OrthographicCamera camera) {
        shapeRenderer.setProjectionMatrix(camera.combined);
        shapeRenderer.setColor(Color.RED);
        shapeRenderer.begin(ShapeRenderer.ShapeType.Filled);
        for (Geolocation g : markers) {
            Vector2 p = MapRasterTiles.getPixelPosition(g.lat, g.lng, beginTile.x, beginTile.y);
            // polmer v pikslih zaslona, da je marker enako velik pri vsakem zoomu
            shapeRenderer.circle(p.x, p.y, RADIUS * camera.zoom, SEGMENTS);
        }
        shapeRenderer.end();
    }

    @Override
    public void dispose() {
        shapeRenderer.dispose();
    }
}
