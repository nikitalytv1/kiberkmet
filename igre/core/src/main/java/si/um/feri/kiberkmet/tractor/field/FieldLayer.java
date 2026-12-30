package si.um.feri.kiberkmet.tractor.field;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Intersector;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.FloatArray;
import com.badlogic.gdx.utils.TimeUtils;
import si.um.feri.kiberkmet.map.Land;
import si.um.feri.kiberkmet.ui.MapFonts;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Risanje zemlje s traktorjem in izris že narisanih zemelj.
 * <p>
 * V načinu risanja igralec s traktorjem obvozi zemljo in na vsakem oglišču postavi točko.
 * Ko je točk vsaj {@link #MIN_POINTS}, jih lahko zaključi v zemljo (poligon).
 * Stranice zemlje se ne smejo sekati, zato se točka ali zaključek, ki bi povzročil
 * križanje, zavrne. Zavrne se tudi vse, zaradi česar bi se zemlja prekrivala z že narisano.
 */
public class FieldLayer implements Disposable {

    public static final int MIN_POINTS = 3;

    private static final float POINT_RADIUS = 5f;   // piksli zaslona
    private static final float LINE_WIDTH = 2.5f;   // piksli zaslona
    private static final float MIN_POINT_GAP = 3f;  // piksli zaslona; bližje točke se ne dodajo (dvojni pritisk)
    private static final long MESSAGE_MS = 2500;    // kako dolgo je vidno sporočilo o zavrnitvi

    private static final float FIELD_FILL_ALPHA = 0.35f;
    private static final float GOLDEN_ANGLE = 137.508f; // zaporedne barve so si čim bolj različne

    private static final Color DRAFT_LINE = new Color(1f, 0.85f, 0.1f, 1f);
    private static final Color DRAFT_CLOSING = new Color(1f, 0.85f, 0.1f, 0.4f);
    private static final Color DRAFT_INVALID = new Color(0.95f, 0.1f, 0.1f, 1f);
    private static final Color DRAFT_POINT = new Color(0.9f, 0.2f, 0.1f, 1f);

    private final ShapeRenderer shapes = new ShapeRenderer();
    private final List<Field> fields = new ArrayList<>();
    private final List<Field> visible = new ArrayList<>();
    private List<? extends Land> online = Collections.emptyList(); // parcele s strežnika
    private java.util.function.Predicate<Field> match = f -> true;

    public void filter(java.util.function.Predicate<Field> match) {
        this.match = match;
        visible.clear();
        for (Field f : fields) if (match.test(f)) visible.add(f);
    }

    public List<Field> visibleFields() {
        return Collections.unmodifiableList(visible);
    }
    private final FloatArray draft = new FloatArray(); // točke zemlje, ki se riše
    private final Color tmp = new Color();
    private final SpriteBatch labelBatch = new SpriteBatch();
    private final BitmapFont labelFont = MapFonts.create(16);
    private final GlyphLayout labelLayout = new GlyphLayout();
    private final Vector3 screen = new Vector3();
    private boolean drawing;
    private String message;     // zadnje sporočilo (npr. zakaj točka ni bila dodana)
    private long messageTime;

    /** Parcele s strežnika, ki jih nova zemlja prav tako ne sme prekrivati. */
    public void setOnline(List<? extends Land> online) {
        this.online = online;
    }

    public List<Field> getFields() {
        return Collections.unmodifiableList(fields);
    }

    public boolean isDrawing() {
        return drawing;
    }

    public int draftPointCount() {
        return draft.size / 2;
    }

    /** Sporočilo za igralca, dokler je še aktualno, sicer null. */
    public String getMessage() {
        if (message == null || TimeUtils.timeSinceMillis(messageTime) > MESSAGE_MS) return null;
        return message;
    }

    public void startDrawing() {
        draft.clear();
        drawing = true;
        message = null;
    }

    /** Prekliče risanje; postavljene točke se zavržejo. */
    public void cancelDrawing() {
        draft.clear();
        drawing = false;
    }

    /**
     * Doda oglišče (piksli zemljevida). Točka tik ob prejšnji se ne doda, prav tako ne
     * točka, pri kateri bi nova stranica sekala že narisane ali segla na drugo zemljo.
     */
    public void addPoint(float x, float y, float cameraZoom) {
        if (!drawing) return;
        int n = draft.size;
        if (n >= 2) {
            float dx = x - draft.get(n - 2), dy = y - draft.get(n - 1);
            float minGap = MIN_POINT_GAP * cameraZoom;
            if (dx * dx + dy * dy < minGap * minGap) return;
        }
        String problem = pointProblem(x, y);
        if (problem != null) {
            showMessage("Točke ni mogoče postaviti: " + problem);
            return;
        }
        draft.add(x, y);
    }

    /**
     * Zaključi zemljo in vrne novo zemljo (s privzetim imenom "Zemlja N").
     * Vrne null, če je točk premalo ali bi zaključna stranica (zadnja -> prva točka)
     * sekala druge ali bi se zemlja prekrivala z drugo; risanje se takrat nadaljuje.
     */
    public Field finishDrawing() {
        if (!drawing || draftPointCount() < MIN_POINTS) return null;
        if (!canClose()) {
            showMessage("Zemlje ni mogoče zaključiti: zadnja črta bi sekala ostale");
            return null;
        }
        Land other = overlapOnClose();
        if (other != null) {
            showMessage("Zemlje ni mogoče zaključiti: prekrivala bi »" + other.name() + "«");
            return null;
        }
        Field field = addField("Zemlja " + (fields.size() + online.size() + 1), draft.toArray());
        Gdx.app.log("Zemlja", "dodana, " + field.pointCount() + " točk");
        cancelDrawing();
        return field;
    }

    /** Zemlja, na kateri leži točka (piksli zemljevida), ali null. Pri prekrivanju zadnja narisana. */
    public Field fieldAt(float x, float y) {
        for (int i = visible.size() - 1; i >= 0; i--) {
            if (visible.get(i).contains(x, y)) return visible.get(i);
        }
        return null;
    }

    public Field fieldOrLabelAt(float x, float y, float zoom) {
        for (int i = visible.size() - 1; i >= 0; i--) {
            Field f = visible.get(i);
            labelLayout.setText(labelFont, f.name);
            if (Math.abs(x - f.center().x) <= (labelLayout.width / 2 + 3) * zoom
                && Math.abs(y - f.center().y) <= (labelLayout.height / 2 + 3) * zoom) return f;
        }
        return fieldAt(x, y);
    }

    /** Odstrani vse zemlje in nedokončano risanje (menjava uporabnika). */
    public void clear() {
        fields.clear();
        visible.clear();
        cancelDrawing();
    }

    public void removeField(Field field) {
        fields.remove(field);
        visible.remove(field);
    }

    /** Doda že znano zemljo (npr. prebrano iz datoteke). */
    public Field addField(String name, float[] vertices) {
        Field field = new Field(name, vertices, nextFieldColor());
        fields.add(field);
        if (match.test(field)) visible.add(field);
        return field;
    }

    /** Zakaj točke (x, y) ni mogoče dodati, ali null, če jo je mogoče. */
    private String pointProblem(float x, float y) {
        int n = draftPointCount();
        // pri prvi točki stranice še ni, zato preverimo samo točko
        float lx = n > 0 ? draft.get(n * 2 - 2) : x, ly = n > 0 ? draft.get(n * 2 - 1) : y;
        // zadnja stranica (n-2 -> n-1) se z novo stika v skupni točki, zato je ne preverjamo
        for (int i = 0; i < n - 2; i++) {
            if (segmentsCross(lx, ly, x, y, i)) return "črte bi se sekale";
        }
        Land other = landTouching(lx, ly, x, y);
        return other == null ? null : "tam je že »" + other.name() + "«";
    }

    /** Zemlja, na katero sega daljica (ax, ay)-(bx, by), ali null. Upošteva tudi s filtrom skrite. */
    private Land landTouching(float ax, float ay, float bx, float by) {
        for (Land f : allLands()) {
            float[] v = f.ring();
            if (Intersector.isPointInPolygon(v, 0, v.length, bx, by)) return f;
            for (int i = 0; i < v.length; i += 2) {
                int j = (i + 2) % v.length;
                if (Intersector.intersectSegments(ax, ay, bx, by, v[i], v[i + 1], v[j], v[j + 1], null)) return f;
            }
        }
        return null;
    }

    private List<Land> allLands() {
        List<Land> all = new ArrayList<>(fields);
        all.addAll(online);
        return all;
    }

    /** Zemlja, ki bi jo osnutek po zaključku prekrival, ali null. */
    private Land overlapOnClose() {
        int n = draft.size;
        Land crossed = landTouching(draft.get(n - 2), draft.get(n - 1), draft.get(0), draft.get(1));
        if (crossed != null) return crossed;
        // stranice se ne sekajo, lahko pa osnutek drugo zemljo v celoti obkroži
        for (Land f : allLands()) {
            if (Intersector.isPointInPolygon(draft.items, 0, n, f.ring()[0], f.ring()[1])) return f;
        }
        return null;
    }

    /** Ali se zemlja lahko zapre z zaključno stranico zadnja -> prva točka. */
    private boolean canClose() {
        int n = draftPointCount();
        float lx = draft.get(n * 2 - 2), ly = draft.get(n * 2 - 1);
        float fx = draft.get(0), fy = draft.get(1);
        // prva (0 -> 1) in zadnja (n-2 -> n-1) stranica se z zaključno stikata v ogliščih
        for (int i = 1; i < n - 2; i++) {
            if (segmentsCross(lx, ly, fx, fy, i)) return false;
        }
        return true;
    }

    /** Ali daljica (ax, ay)-(bx, by) seka stranico osnutka od točke i do i+1. */
    private boolean segmentsCross(float ax, float ay, float bx, float by, int i) {
        return Intersector.intersectSegments(ax, ay, bx, by,
            draft.get(i * 2), draft.get(i * 2 + 1), draft.get(i * 2 + 2), draft.get(i * 2 + 3), null);
    }

    private void showMessage(String text) {
        message = text;
        messageTime = TimeUtils.millis();
    }

    /** Vsaka nova zemlja dobi drugo barvo (odtenki po zlatem kotu, da se sosednje razlikujejo). */
    private Color nextFieldColor() {
        float hue = (fields.size() * GOLDEN_ANGLE + 40f) % 360f;
        return new Color(1f, 1f, 1f, 1f).fromHsv(hue, 0.75f, 0.9f); // fromHsv ne nastavi alfe
    }

    /**
     * @param tractor položaj traktorja; v načinu risanja se od zadnje točke do traktorja
     *                riše predogled naslednje stranice
     */
    public void render(OrthographicCamera camera, Vector2 tractor) {
        if (fields.isEmpty() && !drawing) return;
        float lineWidth = LINE_WIDTH * camera.zoom;

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);

        for (Field f : visible) {
            shapes.setColor(tmp.set(f.color).mul(1f, 1f, 1f, FIELD_FILL_ALPHA));
            float[] t = f.triangles;
            for (int i = 0; i < t.length; i += 6) {
                shapes.triangle(t[i], t[i + 1], t[i + 2], t[i + 3], t[i + 4], t[i + 5]);
            }
            shapes.setColor(tmp.set(f.color).mul(0.6f, 0.6f, 0.6f, 1f));
            float[] v = f.vertices;
            for (int i = 0; i < v.length; i += 2) {
                int j = (i + 2) % v.length;
                shapes.rectLine(v[i], v[i + 1], v[j], v[j + 1], lineWidth);
            }
        }

        if (drawing) drawDraft(camera, tractor, lineWidth);

        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);
    }

    private void drawDraft(OrthographicCamera camera, Vector2 tractor, float lineWidth) {
        int n = draft.size;
        if (n >= 2) {
            // že postavljene stranice
            shapes.setColor(DRAFT_LINE);
            for (int i = 0; i + 3 < n; i += 2) {
                shapes.rectLine(draft.get(i), draft.get(i + 1), draft.get(i + 2), draft.get(i + 3), lineWidth);
            }
            // predogled: zadnja točka -> traktor; rdeče, če bi se tam točka zavrnila
            if (tractor != null) {
                shapes.setColor(pointProblem(tractor.x, tractor.y) == null ? DRAFT_LINE : DRAFT_INVALID);
                shapes.rectLine(draft.get(n - 2), draft.get(n - 1), tractor.x, tractor.y, lineWidth);
                // in kako bi se zemlja zaprla (traktor -> prva točka)
                if (n >= 4) {
                    shapes.setColor(DRAFT_CLOSING);
                    shapes.rectLine(tractor.x, tractor.y, draft.get(0), draft.get(1), lineWidth);
                }
            }
        }
        shapes.setColor(DRAFT_POINT);
        float radius = POINT_RADIUS * camera.zoom;
        for (int i = 0; i < n; i += 2) {
            shapes.circle(draft.get(i), draft.get(i + 1), radius, 16);
        }
    }

    /** Imena zemelj na sredini vsake zemlje (v pikslih zaslona, da so berljiva pri vsakem zoomu). */
    public void renderLabels(OrthographicCamera camera, List<Land> lands) {
        if (lands.isEmpty()) return;
        int width = Gdx.graphics.getWidth();
        int height = Gdx.graphics.getHeight();
        labelBatch.getProjectionMatrix().setToOrtho2D(0, 0, width, height);
        labelBatch.begin();
        for (Land f : lands) {
            Vector2 c = f.center();
            camera.project(screen.set(c.x, c.y, 0));
            if (screen.x < -200 || screen.x > width + 200 || screen.y < -50 || screen.y > height + 50) continue;
            // temna senca pod belim besedilom, da je berljivo na vsaki podlagi
            labelFont.setColor(0f, 0f, 0f, 0.8f);
            labelLayout.setText(labelFont, f.name());
            float x = screen.x - labelLayout.width / 2f;
            float y = screen.y + labelLayout.height / 2f;
            labelFont.draw(labelBatch, labelLayout, x + 1, y - 1);
            labelFont.setColor(Color.WHITE);
            labelLayout.setText(labelFont, f.name());
            labelFont.draw(labelBatch, labelLayout, x, y);
        }
        labelBatch.end();
    }

    @Override
    public void dispose() {
        shapes.dispose();
        labelBatch.dispose();
        labelFont.dispose();
    }
}
