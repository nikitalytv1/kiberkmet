package si.um.feri.kiberkmet;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.ScreenUtils;

import si.um.feri.kiberkmet.map.MapCameraController;
import si.um.feri.kiberkmet.map.MarkerLayer;
import si.um.feri.kiberkmet.map.TileManager;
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
    private TileManager tileManager;
    private MarkerLayer markerLayer;
    private MapCameraController cameraController;
    private AttributionLabel attribution;

    @Override
    public void create() {
        camera = new OrthographicCamera();
        camera.setToOrtho(false, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        camera.update();

        // izhodišče koordinat: zgornja leva ploščica mreže NUM_TILES x NUM_TILES okoli središča Slovenije
        ZoomXY centerTile = MapRasterTiles.getTileNumber(SLOVENIA_CENTER.lat, SLOVENIA_CENTER.lng, Constants.ZOOM);
        int offset = (Constants.NUM_TILES - 1) / 2;
        ZoomXY bt = new ZoomXY(Constants.ZOOM, centerTile.x - offset, centerTile.y - offset);

        // ploščice se nalagajo sproti v ozadju glede na pogled kamere
        tileManager = new TileManager(bt);

        markerLayer = new MarkerLayer(bt);
        markerLayer.add(MARIBOR);

        Vector2 nw = MapRasterTiles.getPixelPosition(SLO_NW.lat, SLO_NW.lng, bt.x, bt.y);
        Vector2 se = MapRasterTiles.getPixelPosition(SLO_SE.lat, SLO_SE.lng, bt.x, bt.y);
        Rectangle sloveniaBounds = new Rectangle(nw.x, se.y, se.x - nw.x, nw.y - se.y);

        cameraController = new MapCameraController(camera, sloveniaBounds);
        cameraController.showAll();
        Gdx.input.setInputProcessor(cameraController.createInputProcessor());

        attribution = new AttributionLabel();
    }

    @Override
    public void render() {
        ScreenUtils.clear(0, 0, 0, 1);
        cameraController.update();

        tileManager.render(camera);
        markerLayer.render(camera);
        attribution.render();
    }

    @Override
    public void resize(int width, int height) {
        // pri minimiziranju na Windows je velikost 0x0
        if (cameraController == null || width <= 0 || height <= 0) return;
        cameraController.resize(width, height);
    }

    @Override
    public void dispose() {
        if (tileManager != null) tileManager.dispose();
        if (markerLayer != null) markerLayer.dispose();
        if (attribution != null) attribution.dispose();
    }
}
