package si.um.feri.kiberkmet.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.Disposable;

/** Napis o avtorstvu podatkov zemljevida (zahteva licence OSM). */
public class AttributionLabel implements Disposable {

    private static final String TEXT = "© OpenStreetMap contributors";

    private final SpriteBatch batch = new SpriteBatch();
    private final BitmapFont font = MapFonts.create(12);
    private final GlyphLayout layout = new GlyphLayout();

    public void render() {
        batch.getProjectionMatrix().setToOrtho2D(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        batch.begin();
        layout.setText(font, TEXT);
        Theme.draw(batch, Theme.PANEL, 6, 6, 5, layout.width + 14, 20, 0.75f);
        font.setColor(Theme.MUTED);
        font.draw(batch, TEXT, 13, 19);
        batch.end();
    }

    @Override
    public void dispose() {
        batch.dispose();
        font.dispose();
    }
}
