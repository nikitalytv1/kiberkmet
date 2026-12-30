package si.um.feri.kiberkmet.tractor;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Disposable;

import si.um.feri.kiberkmet.regions.Region;

/**
 * Traktor, ki se pojavi v izbrani regiji; igralec ga lahko vozi čez meje regij, a ne iz Slovenije.
 * Položaj je v pikslih osnovnega nivoja zemljevida (kot markerji in regije).
 * Krmiljenje: W/puščica gor = naprej, S/puščica dol = vzvratno, A/D ali levo/desno = zavijanje,
 * Shift = preklop hitrosti (normalno / hitro / zelo hitro).
 */
public class Tractor implements Disposable {

    /** Hitrostni načini; Shift preklopi na naslednjega. Hitrost = BASE_SCREEN_SPEED * factor. */
    public enum SpeedMode {
        NORMAL("Normalno", 1f),
        FAST("Hitro", 2f),
        VERY_FAST("Zelo hitro", 4f);

        public final String label; // samo ASCII, privzeta pisava nima šumnikov
        public final float factor;

        SpeedMode(String label, float factor) {
            this.label = label;
            this.factor = factor;
        }

        SpeedMode next() {
            SpeedMode[] all = values();
            return all[(ordinal() + 1) % all.length];
        }
    }

    private static final String TEXTURE_FILE = "tractor.png";
    private static final float SIZE = 40f;         // piksli zaslona (enako velik pri vsakem zoomu)
    // hitrost v pikslih ZASLONA na sekundo pri načinu NORMAL: na zaslonu je enaka pri vsakem zoomu,
    // zato odmaknjen traktor prevozi več terena (~360 px/s je prej 150 m/s pri največji povečavi)
    private static final float BASE_SCREEN_SPEED = 360f;
    private static final float REVERSE_FACTOR = 0.4f; // vzvratno je počasneje
    private static final float TURN_SPEED_DEG = 120f; // stopinj na sekundo

    /** Območje, po katerem se traktor sme voziti (piksli zemljevida). */
    public interface DrivableArea {
        boolean contains(float x, float y);
    }

    private final Region region;       // regija, v kateri se je traktor pojavil
    private final DrivableArea area;   // kje se sme voziti (npr. cela Slovenija)
    private final Vector2 next = new Vector2();
    private final Vector2 position = new Vector2();
    private final Texture texture;
    private float headingDeg; // 0 = proti severu, pozitivno = v nasprotni smeri urinega kazalca
    private SpeedMode speedMode = SpeedMode.NORMAL;

    public Tractor(Region region, DrivableArea area, float x, float y) {
        this.region = region;
        this.area = area;
        this.position.set(x, y);
        // slika 256x256 v assets/, sprednji del obrnjen navzgor (proti severu); z mipmapi,
        // ker se riše precej manjša (SIZE pikslov) in bi bila brez njih nazobčana
        this.texture = new Texture(Gdx.files.internal(TEXTURE_FILE), true);
        this.texture.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear);
    }

    /** Naključna točka znotraj regije (za postavitev traktorja). */
    public static Vector2 randomPointIn(Region region) {
        Rectangle b = region.getBounds();
        for (int i = 0; i < 1000; i++) {
            float x = MathUtils.random(b.x, b.x + b.width);
            float y = MathUtils.random(b.y, b.y + b.height);
            if (region.contains(x, y)) return new Vector2(x, y);
        }
        return new Vector2(b.x + b.width / 2f, b.y + b.height / 2f); // ne bi smelo zgoditi
    }

    public Region getRegion() {
        return region;
    }

    /** Položaj v pikslih zemljevida; kamera mu sledi. */
    public Vector2 getPosition() {
        return position;
    }

    /** Takojšen premik (npr. teleport na shranjeno zemljo); smer vožnje ostane. */
    public void teleport(float x, float y) {
        position.set(x, y);
    }

    /** Smer vožnje v stopinjah (0 = sever). */
    public float getHeading() {
        return headingDeg;
    }

    public void setHeading(float degrees) {
        headingDeg = degrees;
    }

    public SpeedMode getSpeedMode() {
        return speedMode;
    }

    /** @param cameraZoom trenutni zoom kamere (pikslov zemljevida na piksel zaslona) */
    public void update(float delta, float cameraZoom) {
        // Shift (levi ali desni) preklopi: Normalno -> Hitro -> Zelo hitro -> Normalno
        if (Gdx.input.isKeyJustPressed(Input.Keys.SHIFT_LEFT) || Gdx.input.isKeyJustPressed(Input.Keys.SHIFT_RIGHT)) {
            speedMode = speedMode.next();
        }

        if (left()) headingDeg += TURN_SPEED_DEG * delta;
        if (right()) headingDeg -= TURN_SPEED_DEG * delta;

        float maxSpeed = BASE_SCREEN_SPEED * speedMode.factor;
        float speed = 0f;
        if (forward()) speed = maxSpeed;
        else if (backward()) speed = -maxSpeed * REVERSE_FACTOR;
        if (speed == 0f) return;

        float distance = speed * cameraZoom * delta; // piksli zaslona -> piksli zemljevida
        float rad = headingDeg * MathUtils.degreesToRadians;
        next.set(position.x - MathUtils.sin(rad) * distance, position.y + MathUtils.cos(rad) * distance);
        // čez meje regij lahko, iz Slovenije pa ne
        if (area.contains(next.x, next.y)) position.set(next);
    }

    public void render(SpriteBatch batch, OrthographicCamera camera) {
        float size = SIZE * camera.zoom;
        batch.setProjectionMatrix(camera.combined);
        batch.begin();
        batch.draw(texture, position.x - size / 2f, position.y - size / 2f, size / 2f, size / 2f,
            size, size, 1f, 1f, headingDeg, 0, 0, texture.getWidth(), texture.getHeight(), false, false);
        batch.end();
    }

    private static boolean forward() {
        return Gdx.input.isKeyPressed(Input.Keys.W) || Gdx.input.isKeyPressed(Input.Keys.UP);
    }

    private static boolean backward() {
        return Gdx.input.isKeyPressed(Input.Keys.S) || Gdx.input.isKeyPressed(Input.Keys.DOWN);
    }

    private static boolean left() {
        return Gdx.input.isKeyPressed(Input.Keys.A) || Gdx.input.isKeyPressed(Input.Keys.LEFT);
    }

    private static boolean right() {
        return Gdx.input.isKeyPressed(Input.Keys.D) || Gdx.input.isKeyPressed(Input.Keys.RIGHT);
    }

    @Override
    public void dispose() {
        texture.dispose();
    }
}
