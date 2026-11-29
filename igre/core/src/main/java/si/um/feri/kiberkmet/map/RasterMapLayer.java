package si.um.feri.kiberkmet.map;

import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.maps.tiled.TiledMap;
import com.badlogic.gdx.maps.tiled.TiledMapTileLayer;
import com.badlogic.gdx.maps.tiled.renderers.OrthogonalTiledMapRenderer;
import com.badlogic.gdx.maps.tiled.tiles.StaticTiledMapTile;
import com.badlogic.gdx.utils.Disposable;

import java.io.IOException;

import si.um.feri.kiberkmet.map.utils.Geolocation;
import si.um.feri.kiberkmet.map.utils.MapRasterTiles;
import si.um.feri.kiberkmet.map.utils.ZoomXY;

/** Naloži rastrske ploščice okoli središča in jih izriše kot TiledMap. */
public class RasterMapLayer implements Disposable {

    private final Texture[] tiles;
    private final ZoomXY beginTile; // zgornja leva ploščica
    private final TiledMap tiledMap;
    private final OrthogonalTiledMapRenderer renderer;

    public RasterMapLayer(Geolocation center, int zoom, int numTiles) throws IOException {
        ZoomXY centerTile = MapRasterTiles.getTileNumber(center.lat, center.lng, zoom);
        tiles = MapRasterTiles.getRasterTileZone(centerTile, numTiles);
        beginTile = new ZoomXY(zoom,
            centerTile.x - ((numTiles - 1) / 2),
            centerTile.y - ((numTiles - 1) / 2));

        tiledMap = new TiledMap();
        TiledMapTileLayer layer = new TiledMapTileLayer(numTiles, numTiles,
            MapRasterTiles.TILE_SIZE, MapRasterTiles.TILE_SIZE);
        int index = 0;
        for (int j = numTiles - 1; j >= 0; j--) {
            for (int i = 0; i < numTiles; i++) {
                TiledMapTileLayer.Cell cell = new TiledMapTileLayer.Cell();
                cell.setTile(new StaticTiledMapTile(new TextureRegion(tiles[index],
                    MapRasterTiles.TILE_SIZE, MapRasterTiles.TILE_SIZE)));
                layer.setCell(i, j, cell);
                index++;
            }
        }
        tiledMap.getLayers().add(layer);
        renderer = new OrthogonalTiledMapRenderer(tiledMap);
    }

    public ZoomXY getBeginTile() {
        return beginTile;
    }

    public void render(OrthographicCamera camera) {
        renderer.setView(camera);
        renderer.render();
    }

    @Override
    public void dispose() {
        renderer.dispose();
        tiledMap.dispose();
        for (Texture t : tiles) t.dispose();
    }
}
