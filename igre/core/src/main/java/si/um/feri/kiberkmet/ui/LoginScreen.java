package si.um.feri.kiberkmet.ui;

import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.CheckBox;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.TextField;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.gdx.utils.viewport.ScreenViewport;

import si.um.feri.kiberkmet.api.BackendData;

/**
 * Prijava in registracija nad zatemnjenim zemljevidom; račun je isti kot v spletni aplikaciji.
 * Dokler je zaslon odprt, prestreže tipke in miško. Enter potrdi, Tab gre na naslednje polje,
 * ESC nadaljuje brez prijave.
 */
public final class LoginScreen implements Disposable {

    private static final float WIDTH = 340f;
    private static final int MIN_PASSWORD = 8; // enako kot zaledje

    public final Stage stage = new Stage(new ScreenViewport());
    private final BackendData backend;
    private final BitmapFont font = MapFonts.create(16);
    private final BitmapFont small = MapFonts.create(13);
    private final BitmapFont big = MapFonts.create(26);
    private final Table root = new Table();
    private final Table card = new Table();
    private final TextField name = field("name", false);
    private final TextField email = field("email", false);
    private final TextField password = field("password", true);
    private final TextField repeated = field("repeated", true);
    private final CheckBox remember;
    private final Label message = new Label("", new Label.LabelStyle(small, Color.valueOf("FF9A90")));
    private final TextButton submit = button("", Theme.HOVER);
    private boolean registering;
    private boolean busy;
    private boolean justClosed;

    public LoginScreen(BackendData backend) {
        this.backend = backend;

        CheckBox.CheckBoxStyle check = new CheckBox.CheckBoxStyle();
        check.font = font;
        check.fontColor = Theme.TEXT;
        check.checkboxOff = box(Theme.TILE);
        check.checkboxOn = box(Theme.ACCENT);
        remember = new CheckBox("  Ostani prijavljen", check);
        remember.setName("remember");

        message.setName("message");
        message.setWrap(true);
        submit.setName("submit");
        submit.addListener(click(this::submit));

        card.setBackground(Theme.round(Theme.PANEL, 14));
        card.pad(24, 28, 22, 28);
        root.setFillParent(true);
        root.setBackground(Theme.round(new Color(0f, 0f, 0f, 0.55f), 1));
        root.setTouchable(Touchable.enabled); // klik ob kartici ne gre na zemljevid
        root.add(card);
        root.setVisible(false);
        stage.addActor(root);
        stage.addListener(new InputListener() {
            @Override
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                return isOpen();
            }

            @Override
            public boolean scrolled(InputEvent event, float x, float y, float amountX, float amountY) {
                return isOpen();
            }

            @Override
            public boolean keyDown(InputEvent event, int keycode) {
                if (!isOpen()) return false;
                if (keycode == Input.Keys.ENTER || keycode == Input.Keys.NUMPAD_ENTER) submit();
                else if (keycode == Input.Keys.ESCAPE) close();
                return true;
            }
        });
    }

    /** @param reason sporočilo, npr. da je seja potekla, ali null */
    public void open(String reason) {
        busy = false;
        root.setVisible(true);
        show(false);
        message.setText(reason == null ? "" : reason);
    }

    public boolean isOpen() {
        return root.isVisible();
    }

    /** True natanko en klic po zaprtju, da ESC ne odstrani še traktorja. */
    public boolean consumeJustClosed() {
        boolean value = justClosed;
        justClosed = false;
        return value;
    }

    private void close() {
        password.setText("");
        repeated.setText("");
        stage.unfocusAll();
        root.setVisible(false);
        justClosed = true;
    }

    /** Sestavi kartico za prijavo ali registracijo; vpisana e-pošta ostane. */
    private void show(boolean register) {
        registering = register;
        message.setText("");
        password.setText("");
        repeated.setText("");
        card.clearChildren();
        card.defaults().width(WIDTH).left();
        card.add(new Label(register ? "Ustvari račun" : "Prijava", new Label.LabelStyle(big, Theme.TEXT))).row();
        card.add(new Label("Isti račun kot v spletni aplikaciji Kiberkmet.", new Label.LabelStyle(small, Theme.MUTED)))
            .padBottom(14).row();
        if (register) addField("Ime in priimek", name);
        addField("E-pošta", email);
        addField(register ? "Geslo (vsaj " + MIN_PASSWORD + " znakov)" : "Geslo", password);
        if (register) addField("Ponovi geslo", repeated);
        card.add(remember).width(remember.getPrefWidth()).padTop(2).row();
        card.add(message).padTop(8).padBottom(8).row();
        updateSubmit();
        card.add(submit).height(42).row();

        TextButton other = button(register ? "Že imaš račun? Prijavi se" : "Nimaš računa? Registriraj se", Theme.TILE);
        other.setName("switch");
        other.addListener(click(() -> {
            if (!busy) show(!registering);
        }));
        card.add(other).height(36).padTop(10).row();
        TextButton skip = button("Nadaljuj brez prijave  [ESC]", Theme.TILE);
        skip.setName("skip");
        skip.addListener(click(this::close));
        card.add(skip).height(36).padTop(8);
        stage.setKeyboardFocus(register ? name : email);
    }

    private void addField(String title, TextField field) {
        card.add(new Label(title, new Label.LabelStyle(small, Theme.ACCENT))).padBottom(4).row();
        card.add(field).height(38).padBottom(10).row();
    }

    private void updateSubmit() {
        submit.setText(busy ? "Počakaj ..." : registering ? "Ustvari račun" : "Prijavi se");
        submit.setDisabled(busy);
    }

    private void submit() {
        if (busy) return;
        String problem = problem();
        if (problem != null) {
            message.setText(problem);
            return;
        }
        busy = true;
        message.setText("");
        updateSubmit();
        if (registering) {
            backend.register(name.getText().trim(), email.getText().trim(), password.getText(),
                remember.isChecked(), this::finished);
        } else {
            backend.signIn(email.getText().trim(), password.getText(), remember.isChecked(), this::finished);
        }
    }

    /** Kaj je v obrazcu narobe, ali null. Preveri isto kot zaledje, da ne čakamo na odgovor. */
    private String problem() {
        if (registering && name.getText().trim().isEmpty()) return "Vpiši ime in priimek.";
        if (!email.getText().trim().matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) return "Vpiši veljavno e-pošto.";
        if (password.getText().isEmpty()) return "Vpiši geslo.";
        if (!registering) return null;
        if (password.getText().length() < MIN_PASSWORD) return "Geslo mora imeti vsaj " + MIN_PASSWORD + " znakov.";
        return password.getText().equals(repeated.getText()) ? null : "Gesli se ne ujemata.";
    }

    /** @param error besedilo napake ali null, če je prijava uspela */
    private void finished(String error) {
        busy = false;
        updateSubmit();
        if (error != null) message.setText(error);
        else if (isOpen()) close();
    }

    public void render(float delta) {
        if (!isOpen()) return;
        stage.act(delta);
        stage.getViewport().apply();
        stage.draw();
    }

    public void resize(int width, int height) {
        stage.getViewport().update(width, height, true);
    }

    private TextField field(String id, boolean secret) {
        NinePatchDrawable normal = Theme.round(Theme.TILE, 8), focused = Theme.round(Theme.BUTTON, 8);
        for (NinePatchDrawable d : new NinePatchDrawable[]{normal, focused}) {
            d.setLeftWidth(12);
            d.setRightWidth(12);
        }
        NinePatchDrawable cursor = Theme.round(Theme.ACCENT, 1);
        cursor.setMinWidth(2);
        TextField.TextFieldStyle style =
            new TextField.TextFieldStyle(font, Theme.TEXT, cursor, Theme.round(Theme.HOVER, 1), normal);
        style.focusedBackground = focused;
        TextField field = new TextField("", style);
        field.setName(id);
        field.setMaxLength(100);
        field.setAlignment(Align.left);
        if (secret) {
            field.setPasswordCharacter('*');
            field.setPasswordMode(true);
        }
        return field;
    }

    private TextButton button(String text, Color color) {
        TextButton.TextButtonStyle style = new TextButton.TextButtonStyle(
            Theme.round(color, 8), Theme.round(Theme.BUTTON, 8), null, font);
        style.over = Theme.round(Theme.BUTTON, 8);
        style.fontColor = Theme.TEXT;
        style.disabledFontColor = Theme.MUTED;
        return new TextButton(text, style);
    }

    private static NinePatchDrawable box(Color color) {
        NinePatchDrawable drawable = Theme.round(color, 5);
        drawable.setMinWidth(20);
        drawable.setMinHeight(20);
        return drawable;
    }

    private static ClickListener click(Runnable action) {
        return new ClickListener() {
            @Override
            public void clicked(InputEvent event, float x, float y) {
                action.run();
            }
        };
    }

    @Override
    public void dispose() {
        stage.dispose();
        font.dispose();
        small.dispose();
        big.dispose();
    }
}
