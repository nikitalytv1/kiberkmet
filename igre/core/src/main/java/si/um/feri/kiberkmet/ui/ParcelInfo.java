package si.um.feri.kiberkmet.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.*;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.scenes.scene2d.*;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.*;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.viewport.ScreenViewport;
import org.json.JSONObject;
import si.um.feri.kiberkmet.api.ParcelConditions;
import si.um.feri.kiberkmet.map.ParcelLayer;
import si.um.feri.kiberkmet.map.utils.Geolocation;
import si.um.feri.kiberkmet.regions.Region;

import java.util.List;
import java.util.Locale;
import static si.um.feri.kiberkmet.api.ParcelConditions.value;

/** Okno s podatki o izbrani parceli ali njivi; pojavi se z drsenjem s strani. */
public class ParcelInfo implements Disposable {
    public static final float WIDTH = 344f;
    private static final float INNER = WIDTH - 36f;

    public final Stage stage = new Stage(new ScreenViewport());
    private final BitmapFont small = MapFonts.create(12);
    private final BitmapFont font = MapFonts.create(15);
    private final BitmapFont titleFont = MapFonts.create(21);
    private final Table window = new Table();
    private final ParcelConditions conditions = new ParcelConditions();
    private final ShapeRenderer marker = new ShapeRenderer();
    private final Vector2 point = new Vector2();
    private final Vector3 screen = new Vector3();
    private boolean left;
    private boolean open;
    private float time;

    private final Label name, badgeText, area, region;
    private final Table badge = new Table();
    private final Table cropList = new Table();
    private final Label ph, clay, sand, soilTemp, soilWater, air, humidity, rain, note;

    public ParcelInfo() {
        window.setBackground(Theme.round(Theme.PANEL, 12));
        window.pad(16, 18, 16, 18);
        window.setTouchable(Touchable.enabled);
        window.addListener(new InputListener() {
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) { return true; }
            public boolean scrolled(InputEvent event, float x, float y, float ax, float ay) { return true; }
        });
        window.defaults().left();

        badgeText = label(small, "", Color.WHITE);
        badge.add(badgeText).pad(3, 10, 3, 10);
        window.add(badge).left().padBottom(8).row();
        name = label(titleFont, "", Theme.TEXT);
        name.setEllipsis(true);
        window.add(name).width(INNER).padBottom(12).row();

        Table top = new Table();
        area = tile(top, "POVRŠINA", (INNER - 8) / 2, 0);
        region = tile(top, "REGIJA", (INNER - 8) / 2, 8);
        window.add(top).row();

        heading("TLA");
        Table soil = new Table();
        float third = (INNER - 16) / 3;
        ph = tile(soil, "pH", third, 0);
        clay = tile(soil, "GLINA", third, 8);
        sand = tile(soil, "PESEK", third, 8);
        window.add(soil).padBottom(8).row();
        Table surface = new Table();
        soilTemp = tile(surface, "TEMPERATURA TAL", (INNER - 8) / 2, 0);
        soilWater = tile(surface, "VLAGA TAL", (INNER - 8) / 2, 8);
        window.add(surface).row();

        heading("PRIPOROČENI PRIDELKI");
        window.add(cropList).left().width(INNER).row();

        heading("VREME ZDAJ");
        Table sky = new Table();
        air = tile(sky, "ZRAK", third, 0);
        humidity = tile(sky, "VLAGA", third, 8);
        rain = tile(sky, "PADAVINE", third, 8);
        window.add(sky).row();
        note = label(small, "", Theme.MUTED);
        window.add(note).padTop(6).row();

        TextButton close = new TextButton("Zapri   (Esc)", new TextButton.TextButtonStyle(
            Theme.round(Theme.BUTTON, 8), Theme.round(Theme.TILE, 8), null, font));
        close.getStyle().over = Theme.round(Theme.HOVER, 8);
        close.addListener(new ClickListener() {
            public void clicked(InputEvent event, float x, float y) { close(); }
        });
        window.add(close).fillX().height(34).padTop(10);
        stage.addActor(window);
        window.setVisible(false);
    }

    private Label label(BitmapFont f, String s, Color color) {
        return new Label(s, new Label.LabelStyle(f, color));
    }

    /** Ploščica z naslovom in vrednostjo; vrne oznako za vrednost. */
    private Label tile(Table row, String title, float width, float gap) {
        Table tile = new Table();
        tile.setBackground(Theme.round(Theme.TILE, 8));
        tile.pad(6, 10, 7, 10);
        tile.add(label(small, title, Theme.MUTED)).left().row();
        Label result = label(font, "-", Theme.TEXT);
        result.setEllipsis(true);
        tile.add(result).left().width(width - 20);
        row.add(tile).width(width).padLeft(gap);
        return result;
    }

    private void heading(String title) {
        window.add(label(small, title, Theme.ACCENT)).padTop(12).padBottom(6).row();
    }

    private void showCrops(List<String> crops) {
        cropList.clearChildren();
        if (crops.isEmpty()) {
            cropList.add(label(font, "Ni podatkov o tleh.", Theme.MUTED)).left().expandX();
            return;
        }
        Table row = new Table();
        float used = 0;
        for (int i = 0; i < crops.size(); i++) {
            Table chip = new Table();
            chip.setBackground(Theme.round(i == 0 ? Theme.HOVER : Theme.BUTTON, 8));
            chip.add(label(font, crops.get(i), Theme.TEXT)).pad(4, 10, 4, 10);
            chip.pack();
            if (used > 0 && used + chip.getWidth() > INNER) {
                cropList.add(row).left().padBottom(6).row();
                row = new Table();
                used = 0;
            }
            row.add(chip).padRight(6);
            used += chip.getWidth() + 6;
            chip.setTransform(false);
            chip.getColor().a = 0;
            chip.addAction(Actions.delay(0.12f + i * 0.07f, Actions.fadeIn(0.25f)));
        }
        cropList.add(row).left().expandX();
    }

    public void show(String title, double ha, String type, Region r, Vector2 position,
                     Geolocation location, JSONObject saved, List<String> recommended) {
        point.set(position);
        name.setText(title.trim().isEmpty() ? "Neimenovana parcela" : title);
        area.setText(!Double.isFinite(ha) ? "-" : String.format(Locale.ROOT,
            ha < 0.1 ? "%.0f m²" : "%.2f ha", ha < 0.1 ? ha * 10000 : ha).replace('.', ','));
        badgeText.setText(type.toUpperCase(Locale.ROOT));
        badge.setBackground(Theme.round(ParcelLayer.colorFor(type).cpy().mul(0.8f, 0.8f, 0.8f, 1f), 8));
        region.setText(r == null ? "-" : r.name);

        ph.setText("-");
        clay.setText("-");
        sand.setText("-");
        for (String part : ParcelConditions.analysis(saved).split(" {3,}")) {
            if (part.startsWith("pH ")) ph.setText(part.substring(3));
            else if (part.startsWith("Glina ")) clay.setText(part.substring(6));
            else if (part.startsWith("Pesek ")) sand.setText(part.substring(6));
        }
        showCrops(recommended);
        for (Label l : new Label[]{soilTemp, soilWater, air, humidity, rain}) l.setText("...");
        note.setText("Nalagam ...");

        boolean wasOpen = open;
        open = true;
        window.setVisible(true);
        window.clearActions();
        layout();
        if (!wasOpen) {
            float x = window.getX();
            window.setX(x + (left ? -60 : 60));
            window.getColor().a = 0;
            window.addAction(Actions.parallel(Actions.fadeIn(0.22f),
                Actions.moveTo(x, window.getY(), 0.32f, Interpolation.pow3Out)));
        } else {
            window.getColor().a = 1;
        }

        conditions.load(location, current -> {
            if (current == null) {
                for (Label l : new Label[]{soilTemp, soilWater, air, humidity, rain}) l.setText("-");
                note.setText("Vreme trenutno ni na voljo.");
            } else {
                soilTemp.setText(value(current, "soil_temperature_0cm", 1, " °C"));
                soilWater.setText(value(current, "soil_moisture_0_to_1cm", 100, " %"));
                air.setText(value(current, "temperature_2m", 1, " °C"));
                humidity.setText(value(current, "relative_humidity_2m", 1, " %"));
                rain.setText(value(current, "precipitation", 1, " mm"));
                note.setText("Vir: Open-Meteo");
            }
        });
    }

    private void layout() {
        window.setWidth(WIDTH);
        window.invalidate();
        window.setHeight(window.getPrefHeight());
        float w = stage.getWidth(), h = stage.getHeight();
        window.setPosition(left ? 14 : w - WIDTH - 14, Math.max(8, (h - window.getHeight()) / 2), Align.bottomLeft);
        window.validate();
    }

    public void resize(int w, int h) {
        ScreenViewport v = (ScreenViewport) stage.getViewport();
        v.setUnitsPerPixel(Math.max(1f, Math.max(380f / w, 700f / h)));
        v.update(w, h, true);
        if (open) {
            window.clearActions();
            window.getColor().a = 1;
            layout();
        }
    }

    public boolean visible() { return open; }

    /** Levi rob odprtega okna na desni strani (v enotah stage), sicer širina zaslona. */
    public float rightEdge() {
        return open && !left ? stage.getWidth() - WIDTH - 14 : stage.getWidth();
    }

    public void close() {
        if (!open) return;
        open = false;
        conditions.cancel();
        window.clearActions();
        window.addAction(Actions.sequence(
            Actions.parallel(Actions.fadeOut(0.16f),
                Actions.moveBy(left ? -40 : 40, 0, 0.16f, Interpolation.pow2In)),
            Actions.visible(false)));
    }

    public void renderMarker(OrthographicCamera camera) {
        if (!open) return;
        camera.project(screen.set(point, 0));
        float fraction = screen.x / Gdx.graphics.getWidth();
        boolean placeLeft = fraction > 0.7f || (left && fraction > 0.6f);
        if (placeLeft != left) {
            left = placeLeft;
            window.clearActions();
            window.getColor().a = 1;
            layout();
        }
        time += Gdx.graphics.getDeltaTime();
        float pulse = (time % 1.6f) / 1.6f;
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        marker.setProjectionMatrix(camera.combined);
        marker.begin(ShapeRenderer.ShapeType.Filled);
        marker.setColor(1f, 1f, 1f, 0.5f * (1f - pulse));
        marker.circle(point.x, point.y, (8 + 18 * pulse) * camera.zoom, 32);
        marker.setColor(Color.WHITE);
        marker.circle(point.x, point.y, 8 * camera.zoom, 24);
        marker.setColor(0.08f, 0.43f, 0.32f, 1f);
        marker.circle(point.x, point.y, 5.5f * camera.zoom, 24);
        marker.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);
    }

    public void render() {
        stage.act();
        stage.draw();
    }

    public void dispose() {
        conditions.cancel();
        stage.dispose();
        small.dispose();
        font.dispose();
        titleFont.dispose();
        marker.dispose();
    }
}
