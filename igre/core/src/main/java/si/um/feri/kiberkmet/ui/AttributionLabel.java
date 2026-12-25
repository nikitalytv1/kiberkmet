package si.um.feri.kiberkmet.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.Disposable;

/** Napis o avtorstvu podatkov zemljevida (zahteva licence OSM). */
public class AttributionLabel implements Disposable {

    private static final String TEXT = "(c) OpenStreetMap contributors";

    private final SpriteBatch batch = new SpriteBatch();
    private final BitmapFont font = MapFonts.create(14);

    public void render() {
        batch.getProjectionMatrix().setToOrtho2D(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        batch.begin();
        font.setColor(Color.DARK_GRAY);
        font.draw(batch, TEXT, 8, 20);
        batch.end();
    }

    @Override
    public void dispose() {
        batch.dispose();
        font.dispose();
    }
}
