package si.um.feri.kiberkmet.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.*;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.scenes.scene2d.*;
import com.badlogic.gdx.scenes.scene2d.ui.*;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.viewport.ScreenViewport;
import org.json.JSONObject;
import si.um.feri.kiberkmet.api.ParcelConditions;
import si.um.feri.kiberkmet.map.utils.Geolocation;
import si.um.feri.kiberkmet.regions.Region;

import java.util.List;
import java.util.Locale;
import static si.um.feri.kiberkmet.api.ParcelConditions.value;

public class ParcelInfo implements Disposable {
    public final Stage stage = new Stage(new ScreenViewport());
    private final BitmapFont font = MapFonts.create(16);
    private final BitmapFont titleFont = MapFonts.create(21);
    private final Texture pixel;
    private final Window window;
    private final ParcelConditions conditions = new ParcelConditions();
    private final ShapeRenderer marker = new ShapeRenderer();
    private final Vector2 point = new Vector2();
    private final Vector3 screen = new Vector3();
    private boolean left;
    private final Label name, area, use, region, soil, weather, analysis, crops;
    private static final Color MINT = Color.valueOf("95E3BD");
    private static final Color MUTED = Color.valueOf("BAD1CB");

    public ParcelInfo() {
        Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pixmap.setColor(Color.WHITE);
        pixmap.fill();
        pixel = new Texture(pixmap);
        pixmap.dispose();
        TextureRegionDrawable white = new TextureRegionDrawable(pixel);
        window = new Window("PODATKI O PARCELI", new Window.WindowStyle(font, MINT, white.tint(Color.valueOf("102D29FA"))));
        window.pad(48, 20, 18, 20);
        window.setMovable(false);
        window.defaults().left().padBottom(9);
        name = new Label("", new Label.LabelStyle(titleFont, Color.WHITE));
        name.setEllipsis(true);
        window.add(name).colspan(2).width(300).padBottom(16).row();
        area = row("Površina");
        use = row("Vrsta rabe");
        region = row("Regija");
        heading("TLA");
        soil = line();
        analysis = line();
        heading("PRIPOROČENI PRIDELKI");
        crops = line();
        heading("VREME");
        weather = line();
        window.add(label("Vir: Open-Meteo", MUTED)).colspan(2).padTop(4).row();
        TextButton close = new TextButton("Zapri   (Esc)", new TextButton.TextButtonStyle(
            white.tint(Color.valueOf("24594C")), white.tint(Color.valueOf("357963")), null, font));
        close.addListener(new ClickListener() {
            public void clicked(InputEvent event, float x, float y) { close(); }
        });
        window.add(close).colspan(2).fillX().height(36).padTop(10).padBottom(0);
        stage.addActor(window);
        window.setVisible(false);
    }

    private String text(String s) {
        if (font.getData().getGlyph('š') != null) return s;
        return s.replace('š','s').replace('č','c').replace('ž','z')
            .replace('Š','S').replace('Č','C').replace('Ž','Z').replace("°", " ");
    }

    private Label label(String s, Color color) {
        return new Label(text(s), new Label.LabelStyle(font, color));
    }

    private Label row(String key) {
        window.add(label(key, MUTED)).width(106);
        Label result = label("", Color.WHITE);
        result.setEllipsis(true);
        window.add(result).width(194).row();
        return result;
    }

    private void heading(String title) {
        window.add(label(title, MINT)).colspan(2).padTop(9).row();
    }

    private Label line() {
        Label result = label("", Color.WHITE);
        result.setWrap(true);
        window.add(result).colspan(2).width(300).row();
        return result;
    }

    public void show(String title, double ha, String type, Region r, Vector2 position,
                     Geolocation location, JSONObject saved, List<String> recommended) {
        point.set(position);
        name.setText(text(title.trim().isEmpty() ? "Neimenovana parcela" : title));
        area.setText(!Double.isFinite(ha) ? "-" : String.format(Locale.ROOT,
            ha < 0.1 ? "%.1f m²" : "%.3f ha", ha < 0.1 ? ha * 10000 : ha).replace('.', ','));
        use.setText(text(type));
        region.setText(r == null ? "-" : text(r.name));
        analysis.setText(ParcelConditions.analysis(saved));
        crops.setText(recommended.isEmpty() ? "Ni podatkov o tleh." : text(String.join(", ", recommended)));
        soil.setText("Nalagam ...");
        weather.setText("Nalagam ...");
        window.setVisible(true);
        layout();
        conditions.load(location, current -> {
            if (current == null) {
                soil.setText("Trenutno stanje ni na voljo.");
                weather.setText("Napoved ni na voljo.");
            } else {
                soil.setText(text("Površje  " + value(current, "soil_temperature_0cm", 1, " °C")
                    + "     Vlaga  " + value(current, "soil_moisture_0_to_1cm", 100, " %")));
                weather.setText(text("Zrak  " + value(current, "temperature_2m", 1, " °C")
                    + "     Vlaga  " + value(current, "relative_humidity_2m", 1, " %")
                    + "\nPadavine  " + value(current, "precipitation", 1, " mm")));
            }
            layout();
        });
    }

    private void layout() {
        window.pack();
        float w = stage.getWidth(), h = stage.getHeight();
        window.setPosition(left ? 16 : w - window.getWidth() - 16, (h - window.getHeight()) / 2);
    }

    public void resize(int w, int h) {
        ScreenViewport v = (ScreenViewport) stage.getViewport();
        v.setUnitsPerPixel(Math.max(1f, Math.max(380f/w, 660f/h)));
        v.update(w, h, true);
        layout();
    }

    public boolean visible() { return window.isVisible(); }

    public void close() {
        window.setVisible(false);
        conditions.cancel();
    }

    public void renderMarker(OrthographicCamera camera) {
        if (!visible()) return;
        camera.project(screen.set(point, 0));
        float fraction = screen.x / Gdx.graphics.getWidth();
        boolean placeLeft = fraction > 0.55f || (left && fraction > 0.45f);
        if (placeLeft != left) {
            left = placeLeft;
            layout();
        }
        marker.setProjectionMatrix(camera.combined);
        marker.begin(ShapeRenderer.ShapeType.Filled);
        marker.setColor(Color.WHITE);
        marker.circle(point.x, point.y, 7 * camera.zoom, 24);
        marker.setColor(0.08f, 0.43f, 0.32f, 1f);
        marker.circle(point.x, point.y, 5 * camera.zoom, 24);
        marker.end();
    }

    public void render() {
        stage.act();
        stage.draw();
    }

    public void dispose() {
        close();
        stage.dispose();
        font.dispose();
        titleFont.dispose();
        pixel.dispose();
        marker.dispose();
    }
}
