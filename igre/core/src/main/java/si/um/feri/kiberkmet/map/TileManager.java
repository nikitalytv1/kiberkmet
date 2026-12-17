package si.um.feri.kiberkmet.map;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.TimeUtils;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import si.um.feri.kiberkmet.map.utils.Constants;
import si.um.feri.kiberkmet.map.utils.MapRasterTiles;
import si.um.feri.kiberkmet.map.utils.ZoomXY;

/**
 * Dinamično nalaganje rastrskih ploščic glede na pogled kamere (kot spletni zemljevidi).
 * <p>
 * Glede na povečavo kamere izbere nivo ploščic ({@link #MIN_LEVEL}..{@link #MAX_LEVEL}) in v ozadju
 * naloži samo ploščice, ki so vidne. Dokler se ostrejše ploščice ne naložijo, se pod njimi vidijo
 * že naložene ploščice nižjih nivojev.
 * <p>
 * Koordinate so piksli osnovnega nivoja ({@link Constants#ZOOM}) glede na {@code beginTile}, os y
 * kaže navzgor; enako kot {@link MapRasterTiles#getPixelPosition(double, double, int, int)}, zato
 * markerji in meje kamere delujejo nespremenjeno.
 */
public class TileManager implements Disposable {

    public static final int MIN_LEVEL = Constants.ZOOM;
    public static final int MAX_LEVEL = 17;

    private static final int MAX_TEXTURES = 150;       // ~1 MB grafičnega pomnilnika na ploščico
    private static final int LOADER_THREADS = 4;
    private static final long RETRY_AFTER_MS = 10_000; // ponoven poskus po napaki (npr. izpad interneta)

    private final double originX; // levi rob beginTile v pikslih osnovnega nivoja (svetovne koordinate)
    private final double originY; // zgornji rob beginTile
    private final SpriteBatch batch = new SpriteBatch();
    private final ExecutorService loader;

    // samo na OpenGL niti; vrstni red dostopa = LRU, najdlje neuporabljene teksture se sprostijo
    private final Map<Long, Texture> textures = new LinkedHashMap<Long, Texture>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Texture> eldest) {
            if (size() > MAX_TEXTURES) {
                eldest.getValue().dispose();
                return true;
            }
            return false;
        }
    };
    private final Map<Long, Long> failedAt = new HashMap<>(); // samo na OpenGL niti

    private final Set<Long> pending = ConcurrentHashMap.newKeySet();
    private volatile Set<Long> wanted = ConcurrentHashMap.newKeySet(); // ploščice, ki jih trenutno potrebujemo
    private volatile boolean disposed;

    public TileManager(ZoomXY beginTile) {
        originX = beginTile.x * (double) MapRasterTiles.TILE_SIZE;
        originY = beginTile.y * (double) MapRasterTiles.TILE_SIZE;
        loader = Executors.newFixedThreadPool(LOADER_THREADS, r -> {
            Thread t = new Thread(r, "map-tile-loader");
            t.setDaemon(true);
            return t;
        });
    }

    /** Nivo ploščic, pri katerem je ena ploščica na zaslonu velika približno TILE_SIZE pikslov. */
    public static int levelFor(float cameraZoom) {
        int level = MIN_LEVEL + Math.round((float) (Math.log(1.0 / cameraZoom) / Math.log(2)));
        return MathUtils.clamp(level, MIN_LEVEL, MAX_LEVEL);
    }

    /** Najmanjši zoom kamere, pri katerem se še uporablja MAX_LEVEL (največja smiselna povečava). */
    public static float minCameraZoom() {
        return 1f / (1 << (MAX_LEVEL - MIN_LEVEL));
    }

    public void render(OrthographicCamera camera) {
        int level = levelFor(camera.zoom);
        float halfW = camera.viewportWidth * camera.zoom / 2f;
        float halfH = camera.viewportHeight * camera.zoom / 2f;
        float left = camera.position.x - halfW;
        float right = camera.position.x + halfW;
        float bottom = camera.position.y - halfH;
        float top = camera.position.y + halfH;

        Set<Long> nowWanted = ConcurrentHashMap.newKeySet();
        wanted = nowWanted;

        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        // od grobih do ostrih: ostrejše ploščice se izrišejo čez grobe
        for (int z = MIN_LEVEL; z <= level; z++) {
            // osnovni nivo vedno nalagamo kot rezervo, vmesne le izrišemo, če jih že imamo
            boolean request = z == MIN_LEVEL || z == level;
            drawLevel(z, left, right, bottom, top, request, nowWanted);
        }
        batch.end();
    }

    private void drawLevel(int z, float left, float right, float bottom, float top,
                           boolean request, Set<Long> nowWanted) {
        double size = MapRasterTiles.TILE_SIZE / (double) (1 << (z - MIN_LEVEL)); // ploščica v osnovnih pikslih
        int max = (1 << z) - 1;
        int x0 = MathUtils.clamp((int) Math.floor((left + originX) / size), 0, max);
        int x1 = MathUtils.clamp((int) Math.floor((right + originX) / size), 0, max);
        // številke ploščic y naraščajo proti jugu, naša os y pa navzgor
        int y0 = MathUtils.clamp((int) Math.floor((Constants.MAP_HEIGHT - top + originY) / size), 0, max);
        int y1 = MathUtils.clamp((int) Math.floor((Constants.MAP_HEIGHT - bottom + originY) / size), 0, max);

        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                long key = key(z, x, y);
                Texture texture = textures.get(key);
                if (texture != null) {
                    float px = (float) (x * size - originX);
                    float py = (float) (Constants.MAP_HEIGHT - ((y + 1) * size - originY));
                    batch.draw(texture, px, py, (float) size, (float) size);
                } else if (request) {
                    nowWanted.add(key);
                    requestTile(z, x, y, key);
                }
            }
        }
    }

    private void requestTile(int z, int x, int y, long key) {
        Long failed = failedAt.get(key);
        if (failed != null && TimeUtils.timeSinceMillis(failed) < RETRY_AFTER_MS) return;
        if (!pending.add(key)) return; // že v teku
        loader.execute(() -> loadTile(z, x, y, key));
    }

    /** Teče v ozadju. */
    private void loadTile(int z, int x, int y, long key) {
        // medtem se je kamera premaknila drugam: ne porabljamo prenosov za nevidne ploščice
        if (disposed || !wanted.contains(key)) {
            pending.remove(key);
            return;
        }
        try {
            byte[] bytes = MapRasterTiles.getRasterTileBytes(z, x, y);
            Pixmap pixmap = new Pixmap(bytes, 0, bytes.length); // dekodiranje PNG izven glavne niti
            Gdx.app.postRunnable(() -> {
                pending.remove(key);
                if (disposed) {
                    pixmap.dispose();
                    return;
                }
                Texture texture = new Texture(pixmap); // teksture samo na OpenGL niti
                pixmap.dispose();
                texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
                textures.put(key, texture);
                failedAt.remove(key);
            });
        } catch (Exception e) { // IOException ali pokvarjena slika v predpomnilniku
            Gdx.app.error("Tiles", "Ploščice " + z + "/" + x + "/" + y + " ni bilo mogoče naložiti: " + e.getMessage());
            MapRasterTiles.deleteCachedTile(z, x, y);
            Gdx.app.postRunnable(() -> {
                pending.remove(key);
                failedAt.put(key, TimeUtils.millis());
            });
        }
    }

    private static long key(int z, int x, int y) {
        return ((long) z << 48) | ((long) x << 24) | y;
    }

    @Override
    public void dispose() {
        disposed = true;
        loader.shutdownNow();
        for (Texture t : textures.values()) t.dispose();
        textures.clear();
        batch.dispose();
    }
}
