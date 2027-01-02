package si.um.feri.kiberkmet.map;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Disposable;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

import si.um.feri.kiberkmet.map.utils.ZoomXY;

/** Parcele prijavljenega uporabnika. Lokalna zemljišča traktorja so v FieldLayer. */
public class ParcelLayer implements Disposable {
    private final ZoomXY beginTile;
    private final Rectangle mapBounds;
    private final ShapeRenderer shapes = new ShapeRenderer();
    private final List<Parcel> parcels = new ArrayList<>();
    private final List<Parcel> all = new ArrayList<>();
    private String summary = "";
    private float shown; // 0..1, parcele se ob nalaganju postopno pokažejo
    private float time;

    public static class Parcel implements Land {
        public final JSONObject data;
        public final List<String> crops = new ArrayList<>();
        /** Priporočila z oceno, npr. "Pšenica 91 %". */
        public final List<String> rated = new ArrayList<>();
        public final Vector2 point;
        public final String key;
        /** Ocena primernosti s strežnika ali null. */
        final Integer suitability;
        ParcelState state = ParcelState.UNKNOWN;
        final MapPolygon polygon;
        final Color color;
        final boolean outlineOnly;

        @Override
        public String name() { return data.optString("name", "Parcela"); }

        @Override
        public Vector2 center() { return point; }

        @Override
        public float[] ring() { return polygon.ring(); }

        public String id() { return data.optString("id"); }

        public Rectangle area() { return polygon.bounds; }
        public boolean intersects(float[] ring) { return polygon.intersects(ring); }
        public boolean inside(float[] ring) { return polygon.inside(ring); }

        Parcel(JSONObject data, ZoomXY beginTile) {
            this.data = data;
            JSONObject geometry = data.getJSONObject("coordinates");
            if (!"Polygon".equals(geometry.getString("type"))) {
                throw new IllegalArgumentException("Pričakovan je GeoJSON Polygon.");
            }
            polygon = new MapPolygon(geometry.getJSONArray("coordinates"), beginTile);
            point = polygon.samplePoint();
            JSONArray recommended = data.optJSONArray("priporocila");
            for (int i = 0; recommended != null && i < recommended.length(); i++) {
                JSONObject crop = recommended.getJSONObject(i);
                crops.add(crop.getString("name"));
                rated.add(crop.getString("name") + " " + crop.getInt("score") + " %");
            }
            key = data.optString("id", point.toString());
            suitability = data.has("primernost") && !data.isNull("primernost") ? data.getInt("primernost") : null;
            color = colorFor(data.optString("typeOfUse", "Ostalo"));
            // Če se rob vrne po isti poti, ima parcela v PostGIS površino 0.
            outlineOnly = data.optDouble("areaHectares", Double.NaN) == 0;
        }
    }

    public ParcelLayer(ZoomXY beginTile, Rectangle mapBounds) {
        this.beginTile = beginTile;
        this.mapBounds = mapBounds;
    }

    /** Po prijavi in F5 zamenjamo celoten seznam, da izginejo tudi izbrisane parcele. */
    public void setParcels(JSONArray data) {
        if (all.isEmpty()) shown = 0f;
        all.clear();
        int outside = 0;
        int outlines = 0;
        for (int i = 0; i < data.length(); i++) {
            try {
                Parcel parcel = new Parcel(data.getJSONObject(i), beginTile);
                if (mapBounds.overlaps(parcel.polygon.bounds)) {
                    all.add(parcel);
                    if (parcel.outlineOnly) outlines++;
                } else {
                    outside++;
                }
            } catch (JSONException | IllegalArgumentException e) {
                Gdx.app.error("Parcele", "Preskočena neveljavna parcela na indeksu " + i);
            }
        }
        filter(p -> true);
        int invalid = data.length() - all.size() - outside;
        summary = "";
        if (outside > 0) summary += "   Zunaj zemljevida: " + outside;
        if (outlines > 0) summary += "   Brez površine (samo obris): " + outlines;
        if (invalid > 0) summary += "   Neveljavne: " + invalid;
    }

    public String summary() {
        return (all.isEmpty() ? "" : "   Vidne spletne parcele: " + parcels.size()) + summary;
    }

    public List<Parcel> visibleParcels() { return java.util.Collections.unmodifiableList(parcels); }

    public List<Parcel> allParcels() { return java.util.Collections.unmodifiableList(all); }

    public void filter(java.util.function.Predicate<Parcel> match) {
        parcels.clear();
        for (Parcel p : all) if (match.test(p)) parcels.add(p);
    }

    public int size() {
        return parcels.size();
    }

    public Parcel parcelAt(float x, float y, float zoom) {
        for (int i = parcels.size() - 1; i >= 0; i--) {
            Parcel p = parcels.get(i);
            Rectangle b = p.polygon.bounds;
            if (Math.max(b.width, b.height) < 6f * zoom) {
                if (Math.hypot(x - b.x - b.width/2, y - b.y - b.height/2) <= 7 * zoom) return p;
            } else if (p.outlineOnly ? p.polygon.nearEdge(x, y, 5 * zoom) : p.polygon.contains(x, y)) {
                return p;
            }
        }
        return null;
    }

    public Rectangle boundsAt(int index) {
        return parcels.get(index).polygon.bounds;
    }

    public static Color colorFor(String type) {
        switch (type) {
            case "Njiva":     return Color.valueOf("E8AC23");
            case "Travnik":   return Color.valueOf("85CC41");
            case "Vinograd":  return Color.valueOf("9752CD");
            case "Sadovnjak": return Color.valueOf("F0683B");
            case "Gozd":      return Color.valueOf("137347");
            case "Vrt":       return Color.valueOf("149FBE");
            default:          return Color.valueOf("8290A2"); // Ostalo
        }
    }

    public void render(OrthographicCamera camera) {
        if (parcels.isEmpty()) return;
        shown = Math.min(1f, shown + Gdx.graphics.getDeltaTime() * 1.6f);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        for (Parcel parcel : parcels) {
            Color c = parcel.color;
            Rectangle b = parcel.polygon.bounds;
            // Ko je obris manjši od nekaj pikslov, lokacijo označimo s piko.
            if (Math.max(b.width, b.height) < 6f * camera.zoom) {
                float x = b.x + b.width / 2, y = b.y + b.height / 2;
                shapes.setColor(Color.WHITE);
                shapes.circle(x, y, 4f * camera.zoom, 12);
                shapes.setColor(c);
                shapes.circle(x, y, 3f * camera.zoom, 12);
            } else if (parcel.outlineOnly) {
                shapes.setColor(Color.WHITE);
                parcel.polygon.outline(shapes, 6f * camera.zoom);
                shapes.setColor(c);
                parcel.polygon.outline(shapes, 4f * camera.zoom);
            } else {
                shapes.setColor(c.r, c.g, c.b, 0.45f * shown);
                parcel.polygon.fill(shapes);
                Color edge = parcel.state.color;
                shapes.setColor(edge.r, edge.g, edge.b, shown);
                parcel.polygon.outline(shapes, 4f * camera.zoom);
            }
        }
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);
    }

    /** Vsaki vidni parceli določi stanje in nanjo nariše ikono. */
    public void renderStates(OrthographicCamera camera, java.util.function.Function<String, ParcelState> weather) {
        if (parcels.isEmpty()) return;
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        for (Parcel parcel : parcels) {
            parcel.state = ParcelState.of(weather.apply(parcel.key), parcel.suitability);
            // Nad točko parcele, da je ne prekrije oznaka izbire.
            parcel.state.draw(shapes, parcel.point.x, parcel.point.y + 26f * camera.zoom, camera.zoom);
        }
        shapes.end();
    }

    /** Utripajoč rob in oglišča izbranega zemljišča. */
    public void renderSelection(OrthographicCamera camera, float[] ring) {
        if (ring == null) return;
        time += Gdx.graphics.getDeltaTime();
        float pulse = 0.5f + 0.5f * (float) Math.sin(time * 4f);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        for (int i = 0; i < ring.length; i += 2) {
            int j = (i + 2) % ring.length;
            shapes.setColor(1f, 1f, 1f, 0.25f + 0.25f * pulse);
            shapes.rectLine(ring[i], ring[i + 1], ring[j], ring[j + 1], (7f + 3f * pulse) * camera.zoom);
            shapes.setColor(Color.WHITE);
            shapes.rectLine(ring[i], ring[i + 1], ring[j], ring[j + 1], 2.5f * camera.zoom);
        }
        for (int i = 0; i < ring.length; i += 2) {
            shapes.setColor(Color.WHITE);
            shapes.circle(ring[i], ring[i + 1], 7f * camera.zoom, 20);
            shapes.setColor(0.08f, 0.43f, 0.32f, 1f);
            shapes.circle(ring[i], ring[i + 1], 4f * camera.zoom, 16);
        }
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);
    }

    @Override
    public void dispose() {
        shapes.dispose();
    }
}
