package si.um.feri.kiberkmet.map;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.input.GestureDetector;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.InputMultiplexer;
import com.badlogic.gdx.InputProcessor;

/** Premikanje in povečava kamere (tipke + miška) z omejitvijo na območje (npr. Slovenija). */
public class MapCameraController extends GestureDetector.GestureAdapter {

    private static final float WHEEL_ZOOM_STEP = 0.1f;
    private static final float MOVE_STEP = 3f;
    private static final float MIN_ZOOM = 0.5f;

    private final OrthographicCamera camera;
    private final Rectangle bounds; // dovoljeno območje v pikslih zemljevida
    private final Vector3 touchPosition = new Vector3();
    private final Vector3 before = new Vector3();
    private final Vector3 after = new Vector3();

    public InputProcessor createInputProcessor() {
        InputAdapter wheel = new InputAdapter() {
            @Override
            public boolean scrolled(float amountX, float amountY) {
                zoomAt(Gdx.input.getX(), Gdx.input.getY(), amountY * WHEEL_ZOOM_STEP);
                return true;
            }
        };
        return new InputMultiplexer(new GestureDetector(this), wheel);
    }

    private void zoomAt(float screenX, float screenY, float delta) {
        camera.unproject(before.set(screenX, screenY, 0)); // točka pod kazalcem PRED
        camera.zoom = MathUtils.clamp(camera.zoom + delta, MIN_ZOOM, maxZoom());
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
        if (Gdx.input.isKeyPressed(Input.Keys.LEFT)) camera.translate(-MOVE_STEP, 0);
        if (Gdx.input.isKeyPressed(Input.Keys.RIGHT)) camera.translate(MOVE_STEP, 0);
        if (Gdx.input.isKeyPressed(Input.Keys.DOWN)) camera.translate(0, -MOVE_STEP);
        if (Gdx.input.isKeyPressed(Input.Keys.UP)) camera.translate(0, MOVE_STEP);

        clamp();
        camera.update();
    }

    public void showAll() {
        camera.position.set(bounds.x + bounds.width / 2f, bounds.y + bounds.height / 2f, 0);
        camera.zoom = maxZoom();
        clamp();
        camera.update();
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
        float scaleX = camera.viewportWidth * camera.zoom / Gdx.graphics.getWidth();
        float scaleY = camera.viewportHeight * camera.zoom / Gdx.graphics.getHeight();
        camera.translate(-deltaX * scaleX, deltaY * scaleY);
        return true;
    }
}
