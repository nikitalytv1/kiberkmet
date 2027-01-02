package si.um.feri.kiberkmet.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.Disposable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import si.um.feri.kiberkmet.regions.Region;

/** Kartica zgoraj levo (regija in stanje) ter vrstica z bližnjicami na dnu zaslona. */
public class RegionInfoLabel implements Disposable {

    private static final float PADDING = 16f;
    private static final float MARGIN = 14f;
    private static final float LINE = 22f;
    private static final float CHIP = 26f;
    private static final Set<String> KEYS = new HashSet<>(Arrays.asList(
        "Klik", "Dvoklik", "F5", "P", "B", "WASD / puščice", "Shift", "Space", "Enter", "ESC", "E", "R", "M", "V", "L"));

    private final SpriteBatch batch = new SpriteBatch();
    private final BitmapFont font = MapFonts.create(14);
    private final BitmapFont titleFont = MapFonts.create(20);
    private final GlyphLayout layout = new GlyphLayout();
    private String shownTitle = "";
    private float age; // čas od zadnje spremembe naslova (za pojavitev)
    private float appear; // pojavitev ob zagonu

    private float width(BitmapFont f, String s) {
        layout.setText(f, s);
        return layout.width;
    }

    /**
     * @param selected izbrana regija ali null
     * @param hint     navodila; deli "Tipka: opis" (ločeni s tremi presledki) gredo v spodnjo vrstico
     * @param status   stanje povezave s strežnikom
     */
    public void render(Region selected, String hint, String status) {
        List<String[]> keys = new ArrayList<>();
        List<String> info = new ArrayList<>();
        boolean drawing = false;
        for (String line : hint.split("\n")) {
            StringBuilder rest = new StringBuilder();
            for (String part : line.split(" {3,}")) {
                String segment = part.trim();
                if (segment.startsWith("RISANJE")) {
                    drawing = true;
                    segment = segment.substring("RISANJE".length()).trim();
                }
                int colon = segment.indexOf(": ");
                if (colon > 0 && KEYS.contains(segment.substring(0, colon))) {
                    keys.add(new String[]{segment.substring(0, colon), segment.substring(colon + 2)});
                } else if (!segment.isEmpty()) {
                    rest.append(rest.length() > 0 ? "   " : "").append(segment);
                }
            }
            if (rest.length() > 0) info.add(rest.toString());
        }

        String title = drawing ? "Risanje zemlje" : selected != null ? selected.name : "Kiberkmet";
        float delta = Gdx.graphics.getDeltaTime();
        if (!title.equals(shownTitle)) {
            shownTitle = title;
            age = 0f;
        }
        age += delta;
        appear = Math.min(1f, appear + delta * 2.5f);
        float fade = Math.min(1f, age * 4f);

        List<String> states = new ArrayList<>();
        for (String s : status.split(" {3,}")) if (!s.trim().isEmpty()) states.add(s.trim());
        String subtitle = selected != null ? "Statistična regija " + selected.code : "Digitalni dvojček kmetije";

        float boxW = Math.max(width(titleFont, title) + 22f, width(font, subtitle));
        for (String s : info) boxW = Math.max(boxW, width(font, s));
        for (String s : states) boxW = Math.max(boxW, width(font, s));
        boxW = Math.max(250f, boxW + PADDING * 2);
        float boxH = PADDING * 2 + 46f + info.size() * LINE + (states.isEmpty() ? 0f : states.size() * LINE + 10f);

        int screenW = Gdx.graphics.getWidth();
        int screenH = Gdx.graphics.getHeight();
        float x = MARGIN - (1f - appear) * 40f;
        float y = screenH - MARGIN - boxH;

        batch.getProjectionMatrix().setToOrtho2D(0, 0, screenW, screenH);
        batch.begin();
        Theme.draw(batch, Theme.SHADOW, 12, x + 2, y - 4, boxW, boxH, appear);
        Theme.draw(batch, Theme.PANEL, 12, x, y, boxW, boxH, appear);
        float top = y + boxH - PADDING;
        Theme.draw(batch, selected != null ? selected.color : Theme.ACCENT, 6, x + PADDING, top - 16, 12, 12, fade * appear);
        text(titleFont, title, Theme.TEXT, x + PADDING + 22, top - 1, fade * appear);
        text(font, subtitle, Theme.MUTED, x + PADDING, top - 27, appear);
        float line = top - 52;
        for (String s : info) {
            text(font, s, Theme.TEXT, x + PADDING, line, appear);
            line -= LINE;
        }
        if (!states.isEmpty()) {
            Theme.draw(batch, Theme.TILE, 1, x + PADDING, line, boxW - PADDING * 2, 3, appear);
            line -= 12f;
            for (String s : states) {
                text(font, s, Theme.MUTED, x + PADDING, line, appear);
                line -= LINE;
            }
        }
        drawKeys(keys, screenW);
        batch.end();
    }

    private void text(BitmapFont f, String s, Color color, float x, float y, float alpha) {
        f.setColor(color.r, color.g, color.b, alpha);
        f.draw(batch, s, x, y);
    }

    /** Bližnjice kot tipke na dnu zaslona; po potrebi v več vrsticah. */
    private void drawKeys(List<String[]> keys, int screenW) {
        float max = Math.max(300f, screenW - 180f);
        List<List<String[]>> rows = new ArrayList<>();
        List<Float> widths = new ArrayList<>();
        for (String[] key : keys) {
            float w = Math.max(CHIP, width(font, key[0]) + 16f) + 7f + width(font, key[1]) + 18f;
            int last = rows.size() - 1;
            if (last < 0 || widths.get(last) + w > max) {
                rows.add(new ArrayList<>());
                widths.add(0f);
                last++;
            }
            rows.get(last).add(key);
            widths.set(last, widths.get(last) + w);
        }
        float y = 34f - (1f - appear) * 30f;
        for (int r = rows.size() - 1; r >= 0; r--) {
            float rowW = widths.get(r) + 4f;
            float x = (screenW - rowW) / 2f;
            Theme.draw(batch, Theme.PANEL, 12, x, y, rowW, CHIP + 14f, appear);
            float cx = x + 11f;
            for (String[] key : rows.get(r)) {
                float kw = Math.max(CHIP, width(font, key[0]) + 16f);
                Theme.draw(batch, Theme.BUTTON, 6, cx, y + 7f, kw, CHIP, appear);
                text(font, key[0], Theme.ACCENT, cx + (kw - width(font, key[0])) / 2f, y + 25f, appear);
                cx += kw + 7f;
                text(font, key[1], Theme.TEXT, cx, y + 25f, appear);
                cx += width(font, key[1]) + 18f;
            }
            y += CHIP + 20f;
        }
    }

    @Override
    public void dispose() {
        batch.dispose();
        font.dispose();
        titleFont.dispose();
    }
}
