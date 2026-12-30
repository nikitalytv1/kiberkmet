package si.um.feri.kiberkmet.ui;

import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.scenes.scene2d.*;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.scenes.scene2d.ui.*;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Disposable;
import si.um.feri.kiberkmet.map.ParcelLayer;
import si.um.feri.kiberkmet.map.ParcelState;

import java.util.LinkedHashSet;
import java.util.Set;

/** Gumbi za povečavo in legenda barv parcel v spodnjem desnem kotu. */
public final class MapControls implements Disposable {
    private final BitmapFont font = MapFonts.create(14);
    private final BitmapFont big = MapFonts.create(22);
    private final Stage stage;
    private final Table buttons = new Table();
    private final Table legend = new Table();
    private final ParcelLayer parcels;
    private String shownTypes = "";

    public MapControls(Stage stage, ParcelLayer parcels, Runnable zoomIn, Runnable zoomOut, Runnable home) {
        this.stage = stage;
        this.parcels = parcels;
        buttons.add(button("+", big, zoomIn)).size(42).padBottom(6).row();
        buttons.add(button("-", big, zoomOut)).size(42).padBottom(6).row();
        buttons.add(button("SLO", font, home)).size(42);
        buttons.pack();
        legend.setBackground(Theme.round(Theme.PANEL, 8));
        legend.pad(10, 12, 10, 14);
        legend.setTouchable(Touchable.disabled);
        legend.setVisible(false);
        stage.addActor(legend);
        stage.addActor(buttons);
    }

    private TextButton button(String text, BitmapFont f, Runnable action) {
        TextButton.TextButtonStyle style = new TextButton.TextButtonStyle(
            Theme.round(Theme.PANEL, 8), Theme.round(Theme.HOVER, 8), null, f);
        style.over = Theme.round(Theme.BUTTON, 8);
        TextButton b = new TextButton(text, style);
        b.addListener(new ClickListener() {
            public void clicked(InputEvent event, float x, float y) { action.run(); }
        });
        return b;
    }

    /** @param rightEdge do kod sega prosti del zaslona (levo od okna s podatki) */
    public void update(float rightEdge, boolean showLegend) {
        buttons.setPosition(rightEdge - buttons.getWidth() - 14, 78); // nad vrstico z bližnjicami

        Set<String> types = new LinkedHashSet<>();
        for (ParcelLayer.Parcel p : parcels.allParcels()) types.add(p.data.optString("typeOfUse", "Ostalo"));
        if (!shownTypes.equals(types.toString())) {
            shownTypes = types.toString();
            legend.clearChildren();
            for (String type : types) {
                Image dot = new Image(Theme.round(ParcelLayer.colorFor(type), 6));
                legend.add(dot).size(12).padRight(8);
                legend.add(new Label(type, new Label.LabelStyle(font, Theme.TEXT))).left().row();
            }
            legend.add(new Label("STANJE (rob in ikona)", new Label.LabelStyle(font, Theme.ACCENT)))
                .colspan(2).left().padTop(8).row();
            for (ParcelState state : ParcelState.values()) {
                if (state == ParcelState.UNKNOWN) continue;
                legend.add(new Image(Theme.round(state.color, 6))).size(12).padRight(8);
                legend.add(new Label(state.label, new Label.LabelStyle(font, Theme.TEXT))).left().row();
            }
            legend.pack();
        }
        boolean visible = showLegend && !types.isEmpty();
        legend.setPosition(rightEdge - legend.getWidth() - 14, buttons.getY() + buttons.getHeight() + 14);
        if (visible != legend.isVisible()) {
            legend.setVisible(visible);
            if (visible) {
                legend.getColor().a = 0;
                legend.addAction(Actions.fadeIn(0.3f));
            }
        }
    }

    @Override
    public void dispose() {
        buttons.remove();
        legend.remove();
        font.dispose();
        big.dispose();
    }
}
