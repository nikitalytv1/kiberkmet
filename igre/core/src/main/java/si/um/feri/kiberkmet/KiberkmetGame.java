package si.um.feri.kiberkmet;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.ScreenUtils;

import java.io.IOException;

import si.um.feri.kiberkmet.map.MapCameraController;
import si.um.feri.kiberkmet.map.MarkerLayer;
import si.um.feri.kiberkmet.map.RasterMapLayer;
import si.um.feri.kiberkmet.map.utils.Constants;
import si.um.feri.kiberkmet.map.utils.Geolocation;
import si.um.feri.kiberkmet.map.utils.MapRasterTiles;
import si.um.feri.kiberkmet.map.utils.ZoomXY;
import si.um.feri.kiberkmet.ui.AttributionLabel;

public class KiberkmetGame extends ApplicationAdapter {

    private static final Geolocation SLOVENIA_CENTER = new Geolocation(46.12, 14.82);
    private static final Geolocation MARIBOR = new Geolocation(46.5547, 15.6459);
    // okvir Slovenije (severozahod, jugovzhod)
    private static final Geolocation SLO_NW = new Geolocation(46.88, 13.37);
    private static final Geolocation SLO_SE = new Geolocation(45.42, 16.61);

    private OrthographicCamera camera;
    private RasterMapLayer mapLayer;
    private MarkerLayer markerLayer;
    private MapCameraController cameraController;
    private AttributionLabel attribution;

    @Override
    public void create() {
        camera = new OrthographicCamera();
        camera.setToOrtho(false, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        camera.update();

        try {
            mapLayer = new RasterMapLayer(SLOVENIA_CENTER, Constants.ZOOM, Constants.NUM_TILES);
        } catch (IOException e) {
            Gdx.app.error("Map", "Ploščic ni bilo mogoče naložiti", e);
            Gdx.app.exit();
            return;
        }

        markerLayer = new MarkerLayer(mapLayer.getBeginTile());
        markerLayer.add(MARIBOR);

        ZoomXY bt = mapLayer.getBeginTile();
        Vector2 nw = MapRasterTiles.getPixelPosition(SLO_NW.lat, SLO_NW.lng, bt.x, bt.y);
        Vector2 se = MapRasterTiles.getPixelPosition(SLO_SE.lat, SLO_SE.lng, bt.x, bt.y);
        Rectangle sloveniaBounds = new Rectangle(nw.x, se.y, se.x - nw.x, nw.y - se.y);
        Rectangle mapBounds = new Rectangle(0, 0, Constants.MAP_WIDTH, Constants.MAP_HEIGHT);

        cameraController = new MapCameraController(camera, sloveniaBounds);
        cameraController.showAll();
        Gdx.input.setInputProcessor(cameraController.createInputProcessor());

        attribution = new AttributionLabel();
    }

    @Override
    public void render() {
        if (mapLayer == null) return;

        ScreenUtils.clear(0, 0, 0, 1);
        cameraController.update();

        mapLayer.render(camera);
        markerLayer.render(camera);
        attribution.render();
    }

    @Override
    public void dispose() {
        if (mapLayer != null) mapLayer.dispose();
        if (markerLayer != null) markerLayer.dispose();
        if (attribution != null) attribution.dispose();
    }
}
