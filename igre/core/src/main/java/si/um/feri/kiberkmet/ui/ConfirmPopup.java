package si.um.feri.kiberkmet.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Disposable;

/**
 * Pojavno okno z vprašanjem in gumboma "Da" / "Ne".
 * Potrditev: klik na "Da", Enter ali R. Preklic: klik na "Ne" ali ESC.
 * Dokler je odprto, prestreže tipke in klike (traktor in zemljevid mirujeta).
 */
public class ConfirmPopup extends InputAdapter implements Disposable {

    private static final float WIDTH = 440f;
    private static final float HEIGHT = 130f;
    private static final float BUTTON_W = 120f;
    private static final float BUTTON_H = 32f;

    private static final Color CONFIRM_COLOR = new Color(0.75f, 0.18f, 0.15f, 1f);
    private static final Color CONFIRM_HOVER = new Color(0.90f, 0.25f, 0.20f, 1f);
    private static final Color CANCEL_COLOR = new Color(0.35f, 0.35f, 0.35f, 1f);
    private static final Color CANCEL_HOVER = new Color(0.50f, 0.50f, 0.50f, 1f);

    private final SpriteBatch batch = new SpriteBatch();
    private final ShapeRenderer shapes = new ShapeRenderer();
    private final BitmapFont font = MapFonts.create(15);
    private final GlyphLayout layout = new GlyphLayout();
    private final Rectangle confirmButton = new Rectangle(); // koordinate zaslona, y navzgor
    private final Rectangle cancelButton = new Rectangle();

    private boolean active;
    private boolean justClosed;
    private boolean swallowTouchUp;
    private String question;
    private String confirmLabel;
    private Runnable onConfirm;

    /**
     * @param question     vprašanje (samo ASCII, privzeta pisava nima šumnikov)
     * @param confirmLabel napis na gumbu za potrditev, npr. "Odstrani"
     */
    public void open(String question, String confirmLabel, Runnable onConfirm) {
        this.question = question;
        this.confirmLabel = confirmLabel;
        this.onConfirm = onConfirm;
        active = true;
    }

    public boolean isActive() {
        return active;
    }

    /** True natanko en klic po zaprtju (tipka, ki je zaprla okno, se ne obravnava še enkrat). */
    public boolean consumeJustClosed() {
        boolean value = justClosed;
        justClosed = false;
        return value;
    }

    private void close(boolean confirmed) {
        active = false;
        justClosed = true;
        if (confirmed && onConfirm != null) onConfirm.run();
    }

    @Override
    public boolean keyDown(int keycode) {
        if (!active) return false;
        if (keycode == Input.Keys.ENTER || keycode == Input.Keys.NUMPAD_ENTER || keycode == Input.Keys.R) close(true);
        else if (keycode == Input.Keys.ESCAPE) close(false);
        return true;
    }

    @Override
    public boolean keyUp(int keycode) {
        return active;
    }

    @Override
    public boolean keyTyped(char character) {
        return active;
    }

    @Override
    public boolean touchDown(int screenX, int screenY, int pointer, int button) {
        if (!active) return false;
        swallowTouchUp = true;
        float y = Gdx.graphics.getHeight() - screenY; // dogodki imajo y navzdol, risanje navzgor
        if (confirmButton.contains(screenX, y)) close(true);
        else if (cancelButton.contains(screenX, y)) close(false);
        return true; // klik drugam ne gre na zemljevid
    }

    @Override
    public boolean touchUp(int screenX, int screenY, int pointer, int button) {
        // spust gumba, s katerim je bilo okno zaprto, ne sme do zemljevida (lažen klik)
        if (swallowTouchUp) {
            swallowTouchUp = false;
            return true;
        }
        return active;
    }

    @Override
    public boolean touchDragged(int screenX, int screenY, int pointer) {
        return active;
    }

    @Override
    public boolean scrolled(float amountX, float amountY) {
        return active;
    }

    public void render() {
        if (!active) return;
        int width = Gdx.graphics.getWidth();
        int height = Gdx.graphics.getHeight();
        float x = (width - WIDTH) / 2f;
        float y = (height - HEIGHT) / 2f;
        cancelButton.set(x + WIDTH / 2f - BUTTON_W - 10f, y + 18f, BUTTON_W, BUTTON_H);
        confirmButton.set(x + WIDTH / 2f + 10f, y + 18f, BUTTON_W, BUTTON_H);

        float mouseX = Gdx.input.getX();
        float mouseY = height - Gdx.input.getY();

        shapes.getProjectionMatrix().setToOrtho2D(0, 0, width, height);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(0f, 0f, 0f, 0.4f); // zatemnitev ozadja
        shapes.rect(0, 0, width, height);
        shapes.setColor(0.12f, 0.12f, 0.12f, 0.95f);
        shapes.rect(x, y, WIDTH, HEIGHT);
        shapes.setColor(cancelButton.contains(mouseX, mouseY) ? CANCEL_HOVER : CANCEL_COLOR);
        shapes.rect(cancelButton.x, cancelButton.y, cancelButton.width, cancelButton.height);
        shapes.setColor(confirmButton.contains(mouseX, mouseY) ? CONFIRM_HOVER : CONFIRM_COLOR);
        shapes.rect(confirmButton.x, confirmButton.y, confirmButton.width, confirmButton.height);
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        batch.getProjectionMatrix().setToOrtho2D(0, 0, width, height);
        batch.begin();
        font.setColor(Color.WHITE);
        layout.setText(font, question);
        font.draw(batch, layout, x + (WIDTH - layout.width) / 2f, y + HEIGHT - 24f);
        font.setColor(Color.LIGHT_GRAY);
        layout.setText(font, "Enter / R: potrdi   ESC: prekliči");
        font.draw(batch, layout, x + (WIDTH - layout.width) / 2f, y + HEIGHT - 50f);
        font.setColor(Color.WHITE);
        drawCentered("Prekliči", cancelButton);
        drawCentered(confirmLabel, confirmButton);
        batch.end();
    }

    private void drawCentered(String text, Rectangle r) {
        layout.setText(font, text);
        font.draw(batch, layout, r.x + (r.width - layout.width) / 2f, r.y + (r.height + layout.height) / 2f);
    }

    @Override
    public void dispose() {
        batch.dispose();
        shapes.dispose();
        font.dispose();
    }
}
