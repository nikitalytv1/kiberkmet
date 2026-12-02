package si.um.feri.kiberkmet.regions;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Disposable;

import java.util.Collections;
import java.util.List;

import si.um.feri.kiberkmet.map.TileManager;

/** Izriše statistične regije kot barvna območja in omogoča izbiro regije s klikom. */
public class RegionLayer implements Disposable {

    private static final float FILL_ALPHA = 0.25f;
    private static final float HOVER_ALPHA = 0.40f;
    private static final float SELECTED_ALPHA = 0.50f;
    private static final float SELECTED_MIN_ALPHA = 0.08f; // rahel odtenek izbrane regije tudi od blizu
    private static final float FADE_START = 12f;           // nivo ploščic, kjer začne barva bledeti
    private static final float FADE_END = 15f;             // nivo, kjer barve ni več
    private static final float BORDER_WIDTH = 1.5f;          // piksli zaslona
    private static final float SELECTED_BORDER_WIDTH = 3.5f; // piksli zaslona

    private final List<Region> regions;
    private final ShapeRenderer shapes = new ShapeRenderer();
    private final Color tmp = new Color();
    private final Vector3 mouse = new Vector3();
    private Region selected;
    private Region hovered;

    public RegionLayer(List<Region> regions) {
        this.regions = regions;
    }

    public List<Region> getRegions() {
        return Collections.unmodifiableList(regions);
    }

    /** Regija pod točko (piksli zemljevida) ali null. */
    public Region regionAt(float x, float y) {
        for (Region r : regions) {
            if (r.contains(x, y)) return r;
        }
        return null;
    }

    public Region getSelected() {
        return selected;
    }

    public void setSelected(Region region) {
        selected = region;
    }

    public void render(OrthographicCamera camera) {
        // regija pod miško (za poudarek)
        camera.unproject(mouse.set(Gdx.input.getX(), Gdx.input.getY(), 0));
        hovered = regionAt(mouse.x, mouse.y);

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);

        // pri približevanju barvo regij postopoma skrijemo, sicer prekrije cel zemljevid;
        // polno do nivoja FADE_START, nič od nivoja FADE_END naprej (meje ostanejo vidne)
        float level = TileManager.MIN_LEVEL + (float) (Math.log(1.0 / camera.zoom) / Math.log(2));
        float fade = MathUtils.clamp((FADE_END - level) / (FADE_END - FADE_START), 0f, 1f);

        shapes.begin(ShapeRenderer.ShapeType.Filled);
        for (Region r : regions) {
            float alpha = r == selected ? SELECTED_ALPHA : r == hovered ? HOVER_ALPHA : FILL_ALPHA;
            alpha *= fade;
            if (r == selected) alpha = Math.max(alpha, SELECTED_MIN_ALPHA);
            if (alpha <= 0f) continue;
            shapes.setColor(tmp.set(r.color).mul(1f, 1f, 1f, alpha));
            float[] t = r.triangles;
            for (int i = 0; i < t.length; i += 6) {
                shapes.triangle(t[i], t[i + 1], t[i + 2], t[i + 3], t[i + 4], t[i + 5]);
            }
        }
        // meje: širina v pikslih zaslona, zato pomnožimo z zoomom
        for (Region r : regions) {
            if (r == selected) continue;
            shapes.setColor(tmp.set(r.color).mul(0.7f, 0.7f, 0.7f, 0.9f));
            drawBorders(r, BORDER_WIDTH * camera.zoom);
        }
        if (selected != null) { // izbrana regija na vrhu, da je meja v celoti vidna
            shapes.setColor(tmp.set(selected.color).mul(0.6f, 0.6f, 0.6f, 1f));
            drawBorders(selected, SELECTED_BORDER_WIDTH * camera.zoom);
        }
        shapes.end();

        Gdx.gl.glDisable(GL20.GL_BLEND);
    }

    private void drawBorders(Region r, float width) {
        for (Region.Part part : r.parts) {
            drawRing(part.outer, width);
            for (float[] hole : part.holes) drawRing(hole, width);
        }
    }

    private void drawRing(float[] ring, float width) {
        for (int i = 0, n = ring.length; i < n; i += 2) {
            int j = (i + 2) % n;
            shapes.rectLine(ring[i], ring[i + 1], ring[j], ring[j + 1], width);
        }
    }

    @Override
    public void dispose() {
        shapes.dispose();
    }
}
