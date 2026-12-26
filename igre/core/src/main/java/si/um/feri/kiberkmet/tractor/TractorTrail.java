package si.um.feri.kiberkmet.tractor;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Disposable;
import org.json.JSONObject;

import si.um.feri.kiberkmet.api.ParcelConditions;
import si.um.feri.kiberkmet.map.utils.Geolocation;

/**
 * Sled za traktorjem, odvisna od podatkov: vlaga tal iz Open-Meteo določi, ali se za kolesi
 * dviga prah (suha tla) ali škropi blato (mokra tla), in kako temna je kolesnica.
 */
public class TractorTrail implements Disposable {

    /** Tipka M: za predstavitev lahko vlago nastavimo ročno. */
    public enum Mode {
        AUTO, DRY, WET;

        Mode next() { return values()[(ordinal() + 1) % values().length]; }
    }

    private static final float DRY_BELOW = 0.20f; // m3/m3
    private static final float WET_ABOVE = 0.35f;
    private static final float TRACK_LIFE = 9f;   // sekunde
    private static final float RELOAD_S = 60f;
    private static final Color DUST = Color.valueOf("B99A6B");
    private static final Color MUD = Color.valueOf("4A2F1B");
    private static final Color SOIL = Color.valueOf("7A5C3A");

    /** Kos kolesnice med dvema položajema traktorja. */
    private static final class Segment {
        float x1, y1, x2, y2, width, age;
        Color color;
    }

    private static final class Particle {
        float x, y, vx, vy, size, age, life;
        boolean mud;
    }

    private final ParcelConditions conditions = new ParcelConditions();
    private final ShapeRenderer shapes = new ShapeRenderer();
    private final Array<Segment> track = new Array<>();
    private final Array<Particle> particles = new Array<>();
    private final Vector2 last = new Vector2();
    private final Vector2 leftWheel = new Vector2();
    private final Vector2 rightWheel = new Vector2();
    private boolean hasLast;
    private float moisture = Float.NaN;
    private float sinceLoad = RELOAD_S;
    private float emit;
    private Mode mode = Mode.AUTO;

    public void nextMode() { mode = mode.next(); }

    private float effectiveMoisture() {
        if (mode == Mode.DRY) return 0.08f;
        if (mode == Mode.WET) return 0.45f;
        return moisture;
    }

    /** Besedilo za kartico: stanje tal in vrednost. */
    public String status() {
        float m = effectiveMoisture();
        if (Float.isNaN(m)) return "Tla: podatek se nalaga";
        String state = m < DRY_BELOW ? "suha (prah)" : m > WET_ABOVE ? "mokra (blato)" : "vlažna";
        return "Tla: " + state + ", vlaga " + Math.round(m * 100) + " %" + (mode == Mode.AUTO ? "" : " (ročno)");
    }

    /** Po teleportu ne povežemo starega in novega mesta s kolesnico. */
    public void jump() {
        hasLast = false;
        sinceLoad = RELOAD_S;
    }

    public void update(Tractor tractor, Geolocation location, float cameraZoom) {
        float delta = Math.min(Gdx.graphics.getDeltaTime(), 1f / 20f);
        sinceLoad += delta;
        if (sinceLoad >= RELOAD_S) {
            sinceLoad = 0f;
            conditions.load(location, current -> {
                if (current != null) moisture = (float) current.optDouble("soil_moisture_0_to_1cm", moisture);
            });
        }

        Vector2 p = tractor.getPosition();
        float rad = tractor.getHeading() * MathUtils.degreesToRadians;
        float fx = -MathUtils.sin(rad), fy = MathUtils.cos(rad); // smer naprej
        float back = 11f * cameraZoom, side = 12f * cameraZoom;
        float cx = p.x - fx * back, cy = p.y - fy * back;
        float moved = hasLast ? last.dst(p) / cameraZoom : 0f; // piksli zaslona
        if (moved > 200f) hasLast = false; // skok (teleport)

        if (!hasLast) {
            hasLast = true;
            last.set(p);
            leftWheel.set(cx - fy * side, cy + fx * side);
            rightWheel.set(cx + fy * side, cy - fx * side);
        } else if (moved > 3f) {
            float m = effectiveMoisture();
            boolean wet = m > WET_ABOVE;
            boolean dry = m < DRY_BELOW;
            Color color = wet ? MUD : SOIL;
            addSegment(leftWheel, cx - fy * side, cy + fx * side, 6f * cameraZoom, color);
            addSegment(rightWheel, cx + fy * side, cy - fx * side, 6f * cameraZoom, color);
            last.set(p);

            emit += moved * (dry ? 0.22f : wet ? 0.3f : 0.07f);
            while (emit >= 1f) {
                emit -= 1f;
                Vector2 wheel = MathUtils.randomBoolean() ? leftWheel : rightWheel;
                Particle q = new Particle();
                q.mud = !dry;
                float spread = (wet ? 70f : 28f) * cameraZoom;
                q.x = wheel.x + MathUtils.random(-4f, 4f) * cameraZoom;
                q.y = wheel.y + MathUtils.random(-4f, 4f) * cameraZoom;
                q.vx = -fx * spread + MathUtils.random(-spread, spread);
                q.vy = -fy * spread + MathUtils.random(-spread, spread);
                q.size = (dry ? MathUtils.random(4f, 8f) : MathUtils.random(1.8f, wet ? 4.5f : 3f)) * cameraZoom;
                q.life = dry ? MathUtils.random(0.9f, 1.6f) : MathUtils.random(0.4f, 0.9f);
                particles.add(q);
            }
        }

        for (int i = track.size - 1; i >= 0; i--) {
            Segment s = track.get(i);
            s.age += delta;
            if (s.age >= TRACK_LIFE) track.removeIndex(i);
        }
        for (int i = particles.size - 1; i >= 0; i--) {
            Particle q = particles.get(i);
            q.age += delta;
            if (q.age >= q.life) {
                particles.removeIndex(i);
                continue;
            }
            float drag = q.mud ? 4f : 1.8f;
            q.x += q.vx * delta;
            q.y += q.vy * delta;
            q.vx -= q.vx * drag * delta;
            q.vy -= q.vy * drag * delta;
        }
    }

    private void addSegment(Vector2 wheel, float x, float y, float width, Color color) {
        Segment s = new Segment();
        s.x1 = wheel.x;
        s.y1 = wheel.y;
        s.x2 = x;
        s.y2 = y;
        s.width = width;
        s.color = color;
        track.add(s);
        wheel.set(x, y);
    }

    public void render(OrthographicCamera camera) {
        if (track.size == 0 && particles.size == 0) return;
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        for (Segment s : track) {
            float alpha = 0.6f * Math.min(1f, (TRACK_LIFE - s.age) / 3f);
            shapes.setColor(s.color.r, s.color.g, s.color.b, alpha);
            shapes.rectLine(s.x1, s.y1, s.x2, s.y2, s.width);
        }
        for (Particle q : particles) {
            float t = q.age / q.life;
            Color c = q.mud ? MUD : DUST;
            shapes.setColor(c.r, c.g, c.b, (q.mud ? 0.95f : 0.55f) * (1f - t));
            // prah se med dvigovanjem širi, blatne kaplje pa se manjšajo
            shapes.circle(q.x, q.y, q.size * (q.mud ? 1f - 0.4f * t : 1f + 1.8f * t), 12);
        }
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);
    }

    @Override
    public void dispose() {
        conditions.cancel();
        shapes.dispose();
    }
}
