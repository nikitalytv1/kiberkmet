package si.um.feri.kiberkmet.map;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Rectangle;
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
    private int next;
    private String summary = "";

    private static class Parcel {
        final MapPolygon polygon;
        final Color color;
        final boolean outlineOnly;

        Parcel(JSONObject data, ZoomXY beginTile) {
            JSONObject geometry = data.getJSONObject("coordinates");
            if (!"Polygon".equals(geometry.getString("type"))) {
                throw new IllegalArgumentException("Pričakovan je GeoJSON Polygon.");
            }
            polygon = new MapPolygon(geometry.getJSONArray("coordinates"), beginTile);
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
        parcels.clear();
        next = 0;
        int outside = 0;
        int outlines = 0;
        for (int i = 0; i < data.length(); i++) {
            try {
                Parcel parcel = new Parcel(data.getJSONObject(i), beginTile);
                if (mapBounds.overlaps(parcel.polygon.bounds)) {
                    parcels.add(parcel);
                    if (parcel.outlineOnly) outlines++;
                } else {
                    outside++;
                }
            } catch (JSONException | IllegalArgumentException e) {
                Gdx.app.error("Parcele", "Preskočena neveljavna parcela na indeksu " + i);
            }
        }
        int invalid = data.length() - parcels.size() - outside;
        summary = data.length() == 0 ? "" : "   Na zemljevidu: " + parcels.size();
        if (outside > 0) summary += "   Zunaj zemljevida: " + outside;
        if (outlines > 0) summary += "   Brez povrsine (samo obris): " + outlines;
        if (invalid > 0) summary += "   Neveljavne: " + invalid;
    }

    public String summary() {
        return summary;
    }

    public boolean hasParcels() {
        return !parcels.isEmpty();
    }

    public Rectangle nextBounds() {
        if (parcels.isEmpty()) return null;
        Rectangle bounds = parcels.get(next).polygon.bounds;
        next = (next + 1) % parcels.size();
        return bounds;
    }

    private static Color colorFor(String type) {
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
                shapes.setColor(c.r, c.g, c.b, 0.5f);
                parcel.polygon.fill(shapes);
                shapes.setColor(c.r * 0.7f, c.g * 0.7f, c.b * 0.7f, 1f);
                parcel.polygon.outline(shapes, 2f * camera.zoom);
            }
        }
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);
    }

    @Override
    public void dispose() {
        shapes.dispose();
    }
}
