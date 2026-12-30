package si.um.feri.kiberkmet.map;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.TimeUtils;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import si.um.feri.kiberkmet.api.ParcelConditions;
import si.um.feri.kiberkmet.map.utils.Geolocation;
import si.um.feri.kiberkmet.map.utils.MapRasterTiles;
import si.um.feri.kiberkmet.map.utils.ZoomXY;

/**
 * Animirano vreme nad parcelami in njivami: dež, sneg, plavajoči oblaki in vrteče se sonce.
 * Za vsako zemljišče posebej se iz Open-Meteo preberejo padavine, temperatura, oblačnost in veter.
 */
public class WeatherLayer implements Disposable {

    /** Tipka V: za predstavitev lahko vreme nastavimo ročno. */
    public enum Mode {
        AUTO("samodejno"), SUN("sonce"), CLOUDS("oblačno"), RAIN("dež"), SNOW("sneg");

        public final String label;

        Mode(String label) { this.label = label; }
    }

    private static final long REFRESH_MS = 10 * 60 * 1000L;
    private static final float MIN_SIZE = 90f;  // velikost prizora v pikslih zaslona
    private static final float MAX_SIZE = 460f;

    /** Zadnje znano vreme enega zemljišča. */
    private static final class State {
        final ParcelConditions conditions = new ParcelConditions();
        long loadedAt;
        boolean known;
        float rain, snow, temperature, clouds, wind;
        boolean day = true;
    }

    /** Zemljišče, nad katerim rišemo v tem okvirju. */
    private static final class Spot {
        float x, y, w, h;
        State state;
    }

    private final ZoomXY beginTile;
    private final Map<String, State> states = new HashMap<>();
    private final List<Spot> spots = new ArrayList<>();
    private final ShapeRenderer shapes = new ShapeRenderer();
    private final SpriteBatch batch = new SpriteBatch();
    private final Texture cloud = cloudTexture();
    private final Vector3 screen = new Vector3();
    private Mode mode = Mode.AUTO;
    private float time;

    public WeatherLayer(ZoomXY beginTile) {
        this.beginTile = beginTile;
    }

    public void nextMode() {
        mode = Mode.values()[(mode.ordinal() + 1) % Mode.values().length];
    }

    public Mode mode() { return mode; }

    public void setMode(Mode mode) { this.mode = mode; }

    /** Nevarno vreme zemljišča ali null. Tipka V velja tudi tukaj. */
    public ParcelState warning(String key) {
        if (mode == Mode.RAIN) return ParcelState.RAIN;
        if (mode == Mode.SNOW) return ParcelState.FROST;
        State state = states.get(key);
        if (mode != Mode.AUTO || state == null || !state.known) return null;
        if (state.snow > 0f || state.temperature <= 0f) return ParcelState.FROST;
        if (state.rain > 0f) return ParcelState.RAIN;
        return state.temperature >= 30f ? ParcelState.HEAT : null;
    }

    /** Pred dodajanjem zemljišč v vsakem okvirju. */
    public void begin() {
        spots.clear();
    }

    public void add(String key, Vector2 point, Rectangle area, OrthographicCamera camera) {
        camera.project(screen.set(point, 0));
        int width = Gdx.graphics.getWidth(), height = Gdx.graphics.getHeight();
        float w = MathUtils.clamp(area.width / camera.zoom, MIN_SIZE, MAX_SIZE);
        float h = MathUtils.clamp(area.height / camera.zoom, MIN_SIZE, MAX_SIZE);
        if (screen.x < -w || screen.x > width + w || screen.y < -h || screen.y > height + h) return;
        for (Spot other : spots) { // na oddaljenem pogledu se prizori ne smejo prekrivati
            if (Math.abs(other.x - screen.x) < (other.w + w) * 0.3f
                && Math.abs(other.y - screen.y) < (other.h + h) * 0.3f) return;
        }
        Spot spot = new Spot();
        spot.x = screen.x;
        spot.y = screen.y;
        spot.w = w;
        spot.h = h;
        spot.state = state(key, point);
        spots.add(spot);
    }

    private State state(String key, Vector2 point) {
        State state = states.computeIfAbsent(key, k -> new State());
        if (state.loadedAt == 0 || TimeUtils.timeSinceMillis(state.loadedAt) > REFRESH_MS) {
            state.loadedAt = TimeUtils.millis();
            Geolocation location = MapRasterTiles.getGeolocation(point.x, point.y, beginTile.x, beginTile.y);
            state.conditions.load(location, current -> apply(state, current));
        }
        return state;
    }

    private static void apply(State state, JSONObject current) {
        if (current == null) return;
        state.rain = (float) current.optDouble("precipitation", 0);
        state.snow = (float) current.optDouble("snowfall", 0);
        state.temperature = (float) current.optDouble("temperature_2m", 10);
        state.clouds = (float) current.optDouble("cloud_cover", 0);
        state.wind = (float) current.optDouble("wind_speed_10m", 0);
        state.day = current.optInt("is_day", 1) == 1;
        state.known = true;
    }

    public void render() {
        time += Math.min(Gdx.graphics.getDeltaTime(), 1f / 20f);
        for (Spot s : spots) {
            State st = s.state;
            if (mode == Mode.AUTO && !st.known) continue;
            boolean precipitation = mode == Mode.RAIN || mode == Mode.SNOW
                || mode == Mode.AUTO && st.rain > 0f;
            boolean snow = mode == Mode.SNOW
                || mode == Mode.AUTO && (st.snow > 0f || precipitation && st.temperature <= 1f);
            float clouds = mode == Mode.SUN ? 0f : mode == Mode.CLOUDS ? 90f
                : mode == Mode.AUTO ? st.clouds : 100f;
            float wind = mode == Mode.AUTO ? st.wind : 12f;
            boolean day = mode != Mode.AUTO || st.day;
            float amount = mode == Mode.AUTO ? MathUtils.clamp(0.4f + st.rain / 3f, 0.4f, 1.5f) : 1f;

            if (!precipitation && clouds < 75f) drawSky(s, day, 1f - clouds / 150f);
            if (precipitation) {
                if (snow) drawSnow(s, amount);
                else drawRain(s, amount, wind);
            }
            if (precipitation || clouds >= 25f) drawClouds(s, clouds, wind, precipitation && !snow);
        }
    }

    private void beginShapes() {
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.getProjectionMatrix().setToOrtho2D(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        shapes.updateMatrices();
        shapes.begin(ShapeRenderer.ShapeType.Filled);
    }

    private void endShapes() {
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);
    }

    /** Sonce z vrtečimi se žarki, ponoči luna in utripajoče zvezde. */
    private void drawSky(Spot s, boolean day, float strength) {
        float r = MathUtils.clamp(Math.min(s.w, s.h) * 0.09f, 13f, 30f);
        float x = s.x + s.w * 0.27f, y = s.y + s.h * 0.27f;
        beginShapes();
        if (day) {
            float breathe = 1f + 0.08f * MathUtils.sin(time * 2f);
            for (int i = 4; i >= 1; i--) {
                shapes.setColor(1f, 0.85f, 0.25f, 0.07f * strength);
                shapes.circle(x, y, r * (1f + i * 0.45f) * breathe, 40);
            }
            for (int i = 0; i < 10; i++) {
                float a = time * 35f + i * 36f;
                float length = r * (i % 2 == 0 ? 2.3f : 1.85f) * breathe;
                shapes.setColor(1f, 0.72f, 0.08f, 0.95f * strength);
                shapes.triangle(
                    x + MathUtils.cosDeg(a - 8f) * r * 1.2f, y + MathUtils.sinDeg(a - 8f) * r * 1.2f,
                    x + MathUtils.cosDeg(a + 8f) * r * 1.2f, y + MathUtils.sinDeg(a + 8f) * r * 1.2f,
                    x + MathUtils.cosDeg(a) * length, y + MathUtils.sinDeg(a) * length);
            }
            shapes.setColor(1f, 0.72f, 0.08f, strength);
            shapes.circle(x, y, r, 40);
            shapes.setColor(1f, 0.89f, 0.35f, strength);
            shapes.circle(x, y, r * 0.75f, 40);
        } else {
            shapes.setColor(0.08f, 0.13f, 0.28f, 0.6f * strength);
            shapes.circle(x, y, r * 1.9f, 40);
            shapes.setColor(0.96f, 0.95f, 0.78f, strength);
            // srp: pas med levim robom kroga in ožjo elipso
            for (int a = -90; a < 90; a += 10) {
                float c1 = MathUtils.cosDeg(a), s1 = MathUtils.sinDeg(a);
                float c2 = MathUtils.cosDeg(a + 10), s2 = MathUtils.sinDeg(a + 10);
                float ox1 = x - r * c1, ox2 = x - r * c2, ix1 = x - r * 0.35f * c1, ix2 = x - r * 0.35f * c2;
                shapes.triangle(ox1, y + r * s1, ix1, y + r * s1, ox2, y + r * s2);
                shapes.triangle(ix1, y + r * s1, ix2, y + r * s2, ox2, y + r * s2);
            }
            for (int i = 0; i < 7; i++) {
                shapes.setColor(1f, 1f, 0.9f, strength * (0.4f + 0.6f * Math.abs(MathUtils.sin(time * 1.7f + i))));
                shapes.circle(x + (hash(i, 1) - 0.5f) * r * 5f, y + (hash(i, 2) - 0.5f) * r * 4f, 2f, 8);
            }
        }
        endShapes();
    }

    private void drawRain(Spot s, float amount, float wind) {
        float left = s.x - s.w / 2f, bottom = s.y - s.h / 2f;
        float slant = MathUtils.clamp(wind / 60f, 0.08f, 0.45f);
        int drops = (int) (MathUtils.clamp(s.w * s.h / 1300f, 14f, 120f) * amount);
        beginShapes();
        for (int i = 0; i < drops; i++) {
            float fall = (time * (1.1f + hash(i, 3) * 0.6f) + hash(i, 2)) % 1f;
            float y = bottom + s.h * (1f - fall);
            float x = left + s.w * hash(i, 1) + slant * s.h * (0.5f - fall);
            float alpha = 0.85f * Math.min(1f, Math.min(fall, 1f - fall) * 6f);
            shapes.setColor(0.13f, 0.42f, 0.85f, alpha);
            shapes.rectLine(x, y, x + slant * 14f, y + 14f, 2f);
        }
        // kolobarji, kjer kaplje zadenejo tla
        for (int i = 0; i < drops / 4; i++) {
            float phase = time * 1.4f + hash(i, 4);
            int round = (int) phase;
            float t = phase - round;
            shapes.setColor(0.13f, 0.42f, 0.85f, 0.45f * (1f - t));
            float x = left + s.w * hash(i + round * 17, 5), y = bottom + s.h * 0.8f * hash(i + round * 17, 6);
            float rx = 3f + 9f * t;
            for (int k = 0; k < 10; k++) {
                float a = k * 36f, b = a + 36f;
                shapes.rectLine(x + MathUtils.cosDeg(a) * rx, y + MathUtils.sinDeg(a) * rx * 0.5f,
                    x + MathUtils.cosDeg(b) * rx, y + MathUtils.sinDeg(b) * rx * 0.5f, 1.3f);
            }
        }
        endShapes();
    }

    private void drawSnow(Spot s, float amount) {
        float left = s.x - s.w / 2f, bottom = s.y - s.h / 2f;
        int flakes = (int) (MathUtils.clamp(s.w * s.h / 1500f, 14f, 100f) * amount);
        beginShapes();
        shapes.setColor(0.93f, 0.96f, 1f, 0.35f); // tanka snežna odeja
        shapes.rect(left, bottom, s.w, s.h);
        for (int i = 0; i < flakes; i++) {
            float fall = (time * (0.18f + hash(i, 3) * 0.16f) + hash(i, 2)) % 1f;
            float y = bottom + s.h * (1f - fall);
            float x = left + s.w * hash(i, 1) + 9f * MathUtils.sin(time * 1.5f + i);
            float alpha = Math.min(1f, Math.min(fall, 1f - fall) * 6f);
            float r = 2f + 2.5f * hash(i, 4);
            shapes.setColor(0.35f, 0.5f, 0.7f, 0.55f * alpha); // rob, da je viden na svetli karti
            shapes.circle(x, y, r + 1.2f, 10);
            shapes.setColor(1f, 1f, 1f, alpha);
            shapes.circle(x, y, r, 10);
        }
        endShapes();
    }

    private void drawClouds(Spot s, float cover, float wind, boolean dark) {
        int count = cover > 70f ? 3 : cover > 40f ? 2 : 1;
        float width = MathUtils.clamp(s.w * 0.45f, 70f, 170f);
        float travel = s.w + width;
        batch.getProjectionMatrix().setToOrtho2D(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        batch.begin();
        for (int i = 0; i < count; i++) {
            float progress = (time * (0.035f + wind / 600f) + i / (float) count + hash(i, 7) * 0.15f) % 1f;
            float x = s.x - s.w / 2f - width + travel * progress;
            float y = s.y + s.h * 0.5f - width * 0.35f - i % 2 * width * 0.28f
                + 3f * MathUtils.sin(time * 1.3f + i);
            float alpha = 0.92f * Math.min(1f, Math.min(progress, 1f - progress) * 5f);
            batch.setColor(0f, 0f, 0f, 0.14f * alpha); // senca na tleh
            batch.draw(cloud, x + 14f, y - s.h * 0.28f, width, width * 0.6f);
            Color tone = dark ? Color.valueOf("8495AC") : Color.WHITE;
            batch.setColor(tone.r, tone.g, tone.b, alpha);
            batch.draw(cloud, x, y, width, width * 0.6f);
        }
        batch.setColor(Color.WHITE);
        batch.end();
    }

    /** Oblak iz več krogov z glajenim robom in rahlo temnejšim spodnjim delom. */
    private static Texture cloudTexture() {
        int w = 200, h = 120;
        float[][] circles = {{52, 72, 34}, {96, 52, 42}, {142, 68, 36}, {96, 80, 34}, {166, 82, 22}, {32, 86, 22}};
        Pixmap pixmap = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        pixmap.setBlending(Pixmap.Blending.None);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                float alpha = 0f;
                for (float[] c : circles) {
                    alpha = Math.max(alpha, c[2] - (float) Math.hypot(x - c[0], y - c[1]));
                }
                alpha = MathUtils.clamp(alpha / 1.5f, 0f, 1f);
                float shade = 1f - 0.14f * MathUtils.clamp((y - 62f) / 45f, 0f, 1f);
                pixmap.drawPixel(x, y, Color.rgba8888(shade, shade, Math.min(1f, shade + 0.02f), alpha));
            }
        }
        Texture texture = new Texture(pixmap);
        texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
        pixmap.dispose();
        return texture;
    }

    /** Stalna psevdonaključna vrednost 0..1 za delec i. */
    private static float hash(int i, int salt) {
        double v = Math.sin(i * 127.1 + salt * 311.7) * 43758.5453;
        return (float) (v - Math.floor(v));
    }

    @Override
    public void dispose() {
        for (State state : states.values()) state.conditions.cancel();
        shapes.dispose();
        batch.dispose();
        cloud.dispose();
    }
}
