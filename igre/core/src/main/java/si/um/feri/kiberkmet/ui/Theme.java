package si.um.feri.kiberkmet.ui;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable;

import java.util.HashMap;
import java.util.Map;

/** Barve in zaobljene podlage, ki jih uporablja ves vmesnik. */
public final class Theme {
    public static final Color PANEL = Color.valueOf("0F2722F2");
    public static final Color TILE = Color.valueOf("1B3B34FF");
    public static final Color BUTTON = Color.valueOf("24594CFF");
    public static final Color HOVER = Color.valueOf("327664FF");
    public static final Color ACCENT = Color.valueOf("95E3BDFF");
    public static final Color MUTED = Color.valueOf("9FBBB3FF");
    public static final Color TEXT = Color.valueOf("F4FAF8FF");
    public static final Color DANGER = Color.valueOf("C2453CFF");
    public static final Color SHADOW = new Color(0f, 0f, 0f, 0.22f);

    private static final Map<Integer, Texture> textures = new HashMap<>();

    private Theme() {}

    /** Bel zaobljen kvadrat z glajenim robom, raztegljiv na poljubno velikost. */
    private static NinePatch patch(int radius) {
        Texture texture = textures.get(radius);
        if (texture == null) {
            int size = radius * 2 + 2;
            Pixmap pixmap = new Pixmap(size, size, Pixmap.Format.RGBA8888);
            pixmap.setBlending(Pixmap.Blending.None);
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    float dx = Math.max(0f, Math.max(radius - (x + 0.5f), (x + 0.5f) - (size - radius)));
                    float dy = Math.max(0f, Math.max(radius - (y + 0.5f), (y + 0.5f) - (size - radius)));
                    float alpha = Math.max(0f, Math.min(1f, radius + 0.5f - (float) Math.hypot(dx, dy)));
                    pixmap.drawPixel(x, y, Color.rgba8888(1f, 1f, 1f, alpha));
                }
            }
            texture = new Texture(pixmap);
            texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            pixmap.dispose();
            textures.put(radius, texture);
        }
        return new NinePatch(texture, radius, radius, radius, radius);
    }

    public static NinePatchDrawable round(Color color, int radius) {
        NinePatchDrawable drawable = new NinePatchDrawable(patch(radius)).tint(color);
        drawable.setMinWidth(0);
        drawable.setMinHeight(0);
        drawable.setLeftWidth(0);
        drawable.setRightWidth(0);
        drawable.setTopHeight(0);
        drawable.setBottomHeight(0);
        return drawable;
    }

    /** Za HUD, ki riše neposredno s SpriteBatch (med begin in end). */
    public static void draw(SpriteBatch batch, Color color, int radius, float x, float y, float w, float h, float alpha) {
        NinePatch patch = patch(radius);
        patch.setColor(new Color(color.r, color.g, color.b, color.a * alpha));
        patch.draw(batch, x, y, w, h);
    }

    public static void dispose() {
        for (Texture t : textures.values()) t.dispose();
        textures.clear();
    }
}
