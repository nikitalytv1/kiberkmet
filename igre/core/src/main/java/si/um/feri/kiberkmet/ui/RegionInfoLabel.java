package si.um.feri.kiberkmet.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.Disposable;

import si.um.feri.kiberkmet.regions.Region;

/** Okvirček v zgornjem levem kotu: izbrana regija in navodila za upravljanje. */
public class RegionInfoLabel implements Disposable {

    private static final float PADDING = 11f;
    private static final float MARGIN = 10f;
    private static final float LINE_GAP = 6f;
    private static final float SWATCH = 12f;

    private final SpriteBatch batch = new SpriteBatch();
    private final ShapeRenderer shapes = new ShapeRenderer();
    private final BitmapFont font = MapFonts.create(15);
    private final GlyphLayout titleLayout = new GlyphLayout();
    private final GlyphLayout hintLayout = new GlyphLayout();

    /**
     * @param selected izbrana regija ali null
     * @param hint     navodilo (samo ASCII, privzeta pisava nima šumnikov)
     */
    public void render(Region selected, String hint) {
        int width = Gdx.graphics.getWidth();
        int height = Gdx.graphics.getHeight();

        // GlyphLayout si barvo zapomni ob setText, zato barvo nastavimo pred tem
        boolean hasTitle = selected != null;
        if (hasTitle) {
            font.setColor(Color.WHITE);
            titleLayout.setText(font, "Regija: " + selected.name + " (" + selected.code + ")");
        }
        font.setColor(Color.LIGHT_GRAY);
        hintLayout.setText(font, hint);

        float titleW = hasTitle ? titleLayout.width + SWATCH + 6f : 0f;
        float boxW = Math.max(titleW, hintLayout.width) + PADDING * 2;
        float boxH = PADDING * 2 + hintLayout.height + (hasTitle ? titleLayout.height + LINE_GAP : 0f);
        float boxX = MARGIN;
        float boxY = height - MARGIN - boxH;
        float titleBaseline = boxY + boxH - PADDING;              // zgornja vrstica
        float hintBaseline = boxY + PADDING + hintLayout.height;  // spodnja vrstica

        shapes.getProjectionMatrix().setToOrtho2D(0, 0, width, height);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(0f, 0f, 0f, 0.6f);
        shapes.rect(boxX, boxY, boxW, boxH);
        if (hasTitle) { // barvni kvadratek regije
            shapes.setColor(selected.color);
            shapes.rect(boxX + PADDING, titleBaseline - titleLayout.height / 2f - SWATCH / 2f, SWATCH, SWATCH);
        }
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        batch.getProjectionMatrix().setToOrtho2D(0, 0, width, height);
        batch.begin();
        if (hasTitle) font.draw(batch, titleLayout, boxX + PADDING + SWATCH + 6f, titleBaseline);
        font.draw(batch, hintLayout, boxX + PADDING, hintBaseline);
        batch.end();
    }

    @Override
    public void dispose() {
        batch.dispose();
        shapes.dispose();
        font.dispose();
    }
}
