package si.um.feri.kiberkmet.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.TimeUtils;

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

    private static final Color CONFIRM_HOVER = new Color(0.90f, 0.25f, 0.20f, 1f);

    private final SpriteBatch batch = new SpriteBatch();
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
        openedAt = TimeUtils.millis();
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

    private long openedAt;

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

        float alpha = Math.min(1f, (TimeUtils.millis() - openedAt) / 180f);
        batch.getProjectionMatrix().setToOrtho2D(0, 0, width, height);
        batch.begin();
        Theme.draw(batch, Theme.SHADOW, 2, 0, 0, width, height, alpha * 2f);
        Theme.draw(batch, Theme.PANEL, 12, x, y, WIDTH, HEIGHT, alpha);
        Theme.draw(batch, cancelButton.contains(mouseX, mouseY) ? Theme.HOVER : Theme.TILE, 8,
            cancelButton.x, cancelButton.y, cancelButton.width, cancelButton.height, alpha);
        Theme.draw(batch, confirmButton.contains(mouseX, mouseY) ? CONFIRM_HOVER : Theme.DANGER, 8,
            confirmButton.x, confirmButton.y, confirmButton.width, confirmButton.height, alpha);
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
        font.dispose();
    }
}
