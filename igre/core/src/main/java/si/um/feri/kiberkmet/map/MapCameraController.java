package si.um.feri.kiberkmet.map;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.input.GestureDetector;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.InputMultiplexer;
import com.badlogic.gdx.InputProcessor;

/** Premikanje in povečava kamere (tipke + miška) z omejitvijo na območje (npr. Slovenija). */
public class MapCameraController extends GestureDetector.GestureAdapter {

    // povečava je množilna: en klik kolesca vedno spremeni merilo za enak odstotek,
    // ne glede na to, ali gledamo celo Slovenijo ali eno njivo
    private static final float WHEEL_ZOOM_FACTOR = 1.2f;
    private static final float MOVE_SPEED = 400f; // piksli zaslona na sekundo
    // največja povečava = najbolj podroben nivo ploščic
    private static final float MIN_ZOOM = TileManager.minCameraZoom();

    private final OrthographicCamera camera;
    private final Rectangle bounds; // dovoljeno območje v pikslih zemljevida
    private final Vector3 touchPosition = new Vector3();
    private final Vector3 before = new Vector3();
    private final Vector3 after = new Vector3();

    /**
     * Klic ob kliku (ne ob vlečenju) z levim gumbom; koordinate so piksli zemljevida.
     * count = 1 pri enojnem kliku, 2 pri drugem kliku dvoklika.
     */
    public interface TapListener {
        void onTap(float mapX, float mapY, int count);
    }

    // kako hitro kamera dohiti cilj pri sledenju (večje = hitreje)
    private static final float FOLLOW_SPEED = 6f;

    private TapListener tapListener;
    private final Vector3 tapPosition = new Vector3();
    private Vector2 followTarget;   // null = prosta kamera
    private float followZoom = -1; // ciljni zoom ob zaklepu; -1 = ga ne vsiljujemo več
    private Vector2 flyTarget;     // animacija odmika na celo Slovenijo; null = ni animacije
    private float flyZoom;
    private Rectangle followArea;  // območje (regija), do katerega meja se med sledenjem lahko odmakneš
    private boolean zoomLocked;    // med sledenjem: kamera povsem približana, kolesce ne dela (risanje)

    public void setTapListener(TapListener listener) {
        this.tapListener = listener;
    }

    /**
     * Zaklene kamero na cilj (npr. traktor) in jo gladko približa na podani zoom.
     * Med sledenjem se s kolescem lahko odmakneš toliko, da je na zaslonu cel {@code area}.
     */
    public void follow(Vector2 target, float zoom, Rectangle area) {
        followArea = area;
        flyTarget = null;
        followTarget = target;
        followZoom = MathUtils.clamp(zoom, MIN_ZOOM, maxZoom());
    }

    /**
     * Med sledenjem: true kamero gladko povsem približa in onemogoči odmikanje s kolescem
     * (npr. v načinu risanja), false spet dovoli zoom.
     */
    public void setZoomLocked(boolean locked) {
        zoomLocked = locked;
        if (locked) followZoom = MIN_ZOOM;
    }

    /**
     * Kamero takoj (brez drsenja) postavi na cilj sledenja in jo povsem približa,
     * npr. po teleportu traktorja.
     */
    public void jumpToTarget() {
        if (followTarget == null) return;
        followZoom = -1; // morebitna animacija zooma ni več potrebna
        camera.zoom = MIN_ZOOM;
        camera.position.set(followTarget.x, followTarget.y, 0);
        clamp();
        camera.update();
    }

    public void stopFollowing() {
        followTarget = null;
        followZoom = -1;
        followArea = null;
        zoomLocked = false;
    }

    /** Gladko odmakne kamero na pogled cele Slovenije (kot ob zagonu). */
    public void animateShowAll() {
        stopFollowing();
        flyTarget = new Vector2(bounds.x + bounds.width / 2f, bounds.y + bounds.height / 2f);
        flyZoom = maxZoom();
    }

    private void cancelFly() {
        flyTarget = null; // igralec je prevzel kamero
    }

    public boolean isFollowing() {
        return followTarget != null;
    }

    public static float closestZoom() {
        return MIN_ZOOM;
    }

    @Override
    public boolean tap(float x, float y, int count, int button) {
        if (tapListener == null || button != Input.Buttons.LEFT) return false;
        camera.unproject(tapPosition.set(x, y, 0));
        tapListener.onTap(tapPosition.x, tapPosition.y, count);
        return true;
    }

    public InputProcessor createInputProcessor() {
        InputAdapter wheel = new InputAdapter() {
            @Override
            public boolean scrolled(float amountX, float amountY) {
                float factor = (float) Math.pow(WHEEL_ZOOM_FACTOR, amountY);
                if (isFollowing()) {
                    if (zoomLocked) return true; // risanje: ostane povsem približano
                    // med vožnjo je dovoljen le majhen odmik (traktor ostane na sredini);
                    // za pogled na celo Slovenijo je ESC
                    followZoom = -1; // igralec je prevzel zoom, animacija zaklepa se ustavi
                    camera.zoom = MathUtils.clamp(camera.zoom * factor, MIN_ZOOM, followMaxZoom());
                    return true;
                }
                cancelFly();
                zoomAt(Gdx.input.getX(), Gdx.input.getY(), factor);
                return true;
            }
        };
        return new InputMultiplexer(new GestureDetector(this), wheel);
    }

    private void zoomAt(float screenX, float screenY, float factor) {
        camera.unproject(before.set(screenX, screenY, 0)); // točka pod kazalcem PRED
        camera.zoom = MathUtils.clamp(camera.zoom * factor, MIN_ZOOM, maxZoom());
        camera.update();
        camera.unproject(after.set(screenX, screenY, 0)); // ista točka PO zoomu
        camera.translate(before.x - after.x, before.y - after.y);
        clamp();
        camera.update();
    }

    public MapCameraController(OrthographicCamera camera, Rectangle bounds) {
        this.camera = camera;
        this.bounds = bounds;
    }

    public void update() {
        float delta = Gdx.graphics.getDeltaTime();
        if (isFollowing()) {
            // gladko sledenje; puščice takrat krmilijo traktor, ne kamere
            float t = Math.min(1f, delta * FOLLOW_SPEED);
            camera.position.x += (followTarget.x - camera.position.x) * t;
            camera.position.y += (followTarget.y - camera.position.y) * t;
            if (followZoom > 0) {
                // v logaritemskem merilu, da je približevanje enakomerno (zoom se spremeni ~500x)
                camera.zoom *= (float) Math.pow(followZoom / camera.zoom, t);
                if (Math.abs(camera.zoom - followZoom) < followZoom * 0.01f) followZoom = -1;
            }
        } else {
            // hitrost je v pikslih zaslona, zato je enaka pri vsakem zoomu (sicer bi pri
            // največji povečavi en pritisk preskočil več sto metrov)
            float step = MOVE_SPEED * camera.zoom * delta;
            boolean moved = false;
            if (Gdx.input.isKeyPressed(Input.Keys.LEFT)) { camera.translate(-step, 0); moved = true; }
            if (Gdx.input.isKeyPressed(Input.Keys.RIGHT)) { camera.translate(step, 0); moved = true; }
            if (Gdx.input.isKeyPressed(Input.Keys.DOWN)) { camera.translate(0, -step); moved = true; }
            if (Gdx.input.isKeyPressed(Input.Keys.UP)) { camera.translate(0, step); moved = true; }
            if (moved) cancelFly();

            if (flyTarget != null) {
                float t = Math.min(1f, delta * FOLLOW_SPEED);
                camera.position.x += (flyTarget.x - camera.position.x) * t;
                camera.position.y += (flyTarget.y - camera.position.y) * t;
                camera.zoom *= (float) Math.pow(flyZoom / camera.zoom, t);
                if (Math.abs(camera.zoom - flyZoom) < flyZoom * 0.005f) {
                    camera.position.set(flyTarget.x, flyTarget.y, 0);
                    camera.zoom = flyZoom;
                    flyTarget = null;
                }
            }
        }

        clamp();
        camera.update();
    }

    /** Po spremembi velikosti okna: nova velikost pogleda, isti položaj, ponovna omejitev zooma in območja. */
    public void resize(int width, int height) {
        camera.viewportWidth = width;
        camera.viewportHeight = height;
        clamp();
        camera.update();
    }

    public void showAll() {
        camera.position.set(bounds.x + bounds.width / 2f, bounds.y + bounds.height / 2f, 0);
        camera.zoom = maxZoom();
        clamp();
        camera.update();
    }

    /** Približa parcelo z nekaj prostora okoli njenih mej. */
    public void showArea(Rectangle area) {
        cancelFly();
        camera.position.set(area.x + area.width / 2f, area.y + area.height / 2f, 0);
        camera.zoom = 1.6f * Math.max(area.width / camera.viewportWidth, area.height / camera.viewportHeight);
        clamp();
        camera.update();
    }

    /**
     * Največji odmik med sledenjem: cela regija (širina in višina) gre na zaslon.
     * Izračuna se sproti, ker se velikost okna lahko spremeni.
     */
    private float followMaxZoom() {
        if (followArea == null) return maxZoom();
        float fit = Math.max(followArea.width / camera.viewportWidth, followArea.height / camera.viewportHeight);
        return MathUtils.clamp(fit, MIN_ZOOM, maxZoom());
    }

    private float maxZoom() {
        return Math.min(bounds.width / camera.viewportWidth, bounds.height / camera.viewportHeight);
    }

    private void clamp() {
        camera.zoom = MathUtils.clamp(camera.zoom, MIN_ZOOM, maxZoom());
        float w = camera.viewportWidth * camera.zoom;
        float h = camera.viewportHeight * camera.zoom;
        camera.position.x = MathUtils.clamp(camera.position.x, bounds.x + w / 2f, bounds.x + bounds.width - w / 2f);
        camera.position.y = MathUtils.clamp(camera.position.y, bounds.y + h / 2f, bounds.y + bounds.height - h / 2f);
    }

    @Override
    public boolean touchDown(float x, float y, int pointer, int button) {
        touchPosition.set(x, y, 0);
        camera.unproject(touchPosition);
        return false;
    }

    @Override
    public boolean pan(float x, float y, float deltaX, float deltaY) {
        if (isFollowing()) return true; // zaklenjena kamera se z vlečenjem ne premika
        cancelFly();
        float scaleX = camera.viewportWidth * camera.zoom / Gdx.graphics.getWidth();
        float scaleY = camera.viewportHeight * camera.zoom / Gdx.graphics.getHeight();
        camera.translate(-deltaX * scaleX, deltaY * scaleY);
        return true;
    }
}
