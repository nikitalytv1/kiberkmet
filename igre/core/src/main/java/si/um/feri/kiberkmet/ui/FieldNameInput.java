package si.um.feri.kiberkmet.ui;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.TimeUtils;

import java.util.function.Consumer;

/**
 * Okno za vnos imena zemlje. Dokler je odprto, prestreže vse tipke (traktor se ne premika).
 * Enter shrani vpisano ime, ESC (ali prazno ime) obdrži privzeto ime.
 * <p>
 * Lwjgl3 nima sistemskega okna za vnos besedila (Gdx.input.getTextInput tam ne deluje),
 * zato je vnos narejen v igri.
 */
public class FieldNameInput extends InputAdapter implements Disposable {

    private static final int MAX_LENGTH = 30;
    private static final float WIDTH = 420f;
    private static final float HEIGHT = 110f;

    private final SpriteBatch batch = new SpriteBatch();
    private final ShapeRenderer shapes = new ShapeRenderer();
    private final BitmapFont font = MapFonts.create(15);
    private final StringBuilder text = new StringBuilder();

    private boolean active;
    private boolean justClosed;
    private String defaultName;
    private Consumer<String> onDone;

    /** Odpre vnos; onDone dobi končno ime (vpisano ali privzeto). */
    public void open(String defaultName, Consumer<String> onDone) {
        open(defaultName, "", onDone);
    }

    /**
     * Odpre vnos z že vpisanim besedilom (npr. trenutno ime pri preimenovanju).
     * ESC ali prazno besedilo vrne defaultName.
     */
    public void open(String defaultName, String initialText, Consumer<String> onDone) {
        this.defaultName = defaultName;
        this.onDone = onDone;
        text.setLength(0);
        text.append(initialText.length() > MAX_LENGTH ? initialText.substring(0, MAX_LENGTH) : initialText);
        active = true;
    }

    public boolean isActive() {
        return active;
    }

    /**
     * True natanko en klic po zaprtju. Igra tako v istem okvirju ne obravnava še enkrat
     * tipke (Enter/ESC), s katero je bil vnos zaprt.
     */
    public boolean consumeJustClosed() {
        boolean value = justClosed;
        justClosed = false;
        return value;
    }

    private void close(boolean useTyped) {
        String name = text.toString().trim();
        if (!useTyped || name.isEmpty()) name = defaultName;
        active = false;
        justClosed = true;
        if (onDone != null) onDone.accept(name);
    }

    @Override
    public boolean keyDown(int keycode) {
        if (!active) return false;
        if (keycode == Input.Keys.ENTER || keycode == Input.Keys.NUMPAD_ENTER) close(true);
        else if (keycode == Input.Keys.ESCAPE) close(false);
        else if (keycode == Input.Keys.BACKSPACE && text.length() > 0) text.setLength(text.length() - 1);
        return true; // med vnosom tipke ne gredo naprej (npr. kameri)
    }

    @Override
    public boolean keyUp(int keycode) {
        return active;
    }

    @Override
    public boolean keyTyped(char c) {
        if (!active) return false;
        // samo znaki, ki jih privzeta pisava zna izrisati (ASCII, brez šumnikov)
        if (c >= 32 && c != 127 && text.length() < MAX_LENGTH && font.getData().hasGlyph(c)) text.append(c);
        return true;
    }

    public void render() {
        if (!active) return;
        int width = Gdx.graphics.getWidth();
        int height = Gdx.graphics.getHeight();
        float x = (width - WIDTH) / 2f;
        float y = (height - HEIGHT) / 2f;

        shapes.getProjectionMatrix().setToOrtho2D(0, 0, width, height);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(0f, 0f, 0f, 0.8f);
        shapes.rect(x, y, WIDTH, HEIGHT);
        shapes.setColor(1f, 1f, 1f, 0.15f); // polje za besedilo
        shapes.rect(x + 16, y + 38, WIDTH - 32, 28);
        shapes.end();
        Gdx.gl.glDisable(GL20.GL_BLEND);

        boolean cursorOn = (TimeUtils.millis() / 500) % 2 == 0;
        String shown = text.length() == 0 && !cursorOn ? "" : text + (cursorOn ? "_" : "");

        batch.getProjectionMatrix().setToOrtho2D(0, 0, width, height);
        batch.begin();
        font.setColor(Color.WHITE);
        font.draw(batch, "Ime zemlje:", x + 16, y + HEIGHT - 14);
        if (text.length() == 0) {
            font.setColor(Color.GRAY);
            font.draw(batch, defaultName, x + 24, y + 58);
        }
        font.setColor(Color.WHITE);
        font.draw(batch, shown, x + 24, y + 58);
        font.setColor(Color.LIGHT_GRAY);
        font.draw(batch, "Enter: shrani   ESC: privzeto ime", x + 16, y + 24);
        batch.end();
    }

    @Override
    public void dispose() {
        batch.dispose();
        shapes.dispose();
        font.dispose();
    }
}
