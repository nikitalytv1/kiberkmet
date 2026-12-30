package si.um.feri.kiberkmet.ui;

import com.badlogic.gdx.graphics.*;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.*;
import com.badlogic.gdx.scenes.scene2d.ui.*;
import com.badlogic.gdx.scenes.scene2d.utils.*;
import com.badlogic.gdx.utils.Disposable;
import si.um.feri.kiberkmet.map.ParcelLayer;
import si.um.feri.kiberkmet.regions.Region;
import si.um.feri.kiberkmet.regions.RegionLayer;
import si.um.feri.kiberkmet.tractor.field.FieldLayer;
import java.util.Collections;
import java.util.TreeSet;

public final class FilterPanel implements Disposable {
    private static final String NONE = "Brez priporočila";
    private final BitmapFont font = MapFonts.create(16);
    private final Texture arrow;
    private final Table root = new Table(), panel = new Table();
    private final SelectBox<String> use, region, crop;
    private final TextButton toggle;
    private final ParcelLayer parcels;
    private final FieldLayer fields;
    private final RegionLayer regions;
    private final Runnable changed;
    private boolean updating;
    private String waitingCrop; // shranjen pridelek, ki ga izberemo, ko se parcele naložijo

    public FilterPanel(Stage stage, ParcelLayer parcels, FieldLayer fields, RegionLayer regions, Runnable changed) {
        this.parcels = parcels;
        this.fields = fields;
        this.regions = regions;
        this.changed = changed;
        Pixmap icon = new Pixmap(12, 8, Pixmap.Format.RGBA8888);
        icon.setColor(Color.valueOf("95E3BD"));
        icon.fillTriangle(0, 1, 11, 1, 6, 7);
        arrow = new Texture(icon);
        icon.dispose();
        Drawable dark = Theme.round(Theme.PANEL, 12);
        Drawable green = Theme.round(Theme.BUTTON, 8);
        Drawable light = Theme.round(Theme.HOVER, 8);
        green.setLeftWidth(12);
        green.setRightWidth(28);
        List.ListStyle list = new List.ListStyle(font, Color.WHITE, Color.WHITE, light);
        list.background = Theme.round(Theme.TILE, 8);
        light.setLeftWidth(12);
        light.setTopHeight(6);
        light.setBottomHeight(6);
        Drawable thumb = Theme.round(Theme.ACCENT, 6);
        thumb.setMinWidth(5);
        thumb.setMinHeight(18);
        ScrollPane.ScrollPaneStyle scroll = new ScrollPane.ScrollPaneStyle();
        scroll.vScrollKnob = thumb;
        SelectBox.SelectBoxStyle style = new SelectBox.SelectBoxStyle(font, Color.WHITE, green, scroll, list);
        TextButton.TextButtonStyle buttons = new TextButton.TextButtonStyle(Theme.round(Theme.BUTTON, 8), light, null, font);
        buttons.over = Theme.round(Theme.HOVER, 8);
        toggle = new TextButton("Filtri  [F]", buttons);
        toggle.addListener(click(this::toggle));
        root.setFillParent(true);
        root.top().right().pad(12);
        root.add(toggle).right().height(36).minWidth(146).row();
        panel.setBackground(dark);
        panel.setTouchable(Touchable.enabled);
        panel.addListener(new InputListener() {
            public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                return true;
            }
        });
        panel.pad(18);
        panel.defaults().width(302).left();
        use = selector("Vrsta rabe", style);
        use.setItems("Vse vrste", "Njiva", "Travnik", "Vinograd", "Sadovnjak", "Gozd", "Vrt", "Ostalo");
        region = selector("Regija", style);
        TreeSet<String> names = new TreeSet<>();
        for (Region r : regions.getRegions()) names.add(r.name);
        com.badlogic.gdx.utils.Array<String> options = com.badlogic.gdx.utils.Array.with("Vse regije");
        for (String name : names) options.add(name);
        region.setItems(options);
        crop = selector("Priporočeni pridelek po tleh", style);
        crop.setItems("Vsi pridelki", NONE);
        TextButton reset = new TextButton("Ponastavi filtre", buttons);
        reset.addListener(click(() -> {
            updating = true;
            use.setSelectedIndex(0);
            region.setSelectedIndex(0);
            crop.setSelectedIndex(0);
            waitingCrop = null;
            updating = false;
            apply();
        }));
        panel.add(reset).height(36);
        root.add(panel).padTop(16);
        panel.setVisible(false);
        stage.addActor(root);
        panel.addListener(new ChangeListener() {
            public void changed(ChangeEvent event, Actor actor) {
                if (updating || !(actor instanceof SelectBox)) return;
                if (actor == crop) waitingCrop = null; // uporabnik je izbral drugače
                apply();
            }
        });
        reload();
    }

    private ClickListener click(Runnable action) {
        return new ClickListener() {
            public void clicked(InputEvent event, float x, float y) { action.run(); }
        };
    }

    private SelectBox<String> selector(String title, SelectBox.SelectBoxStyle style) {
        panel.add(new Label(title, new Label.LabelStyle(font, Color.valueOf("95E3BD")))).padBottom(5).row();
        SelectBox<String> box = new SelectBox<>(style);
        box.setMaxListCount(6);
        Table indicator = new Table();
        indicator.setTouchable(Touchable.disabled);
        indicator.right().add(new Image(arrow)).padRight(10);
        panel.add(new Stack(box, indicator)).height(36).padBottom(14).row();
        return box;
    }

    public void reload() {
        updating = true;
        String selected = waitingCrop != null ? waitingCrop : crop.getSelected();
        TreeSet<String> names = new TreeSet<>();
        for (ParcelLayer.Parcel p : parcels.allParcels()) names.addAll(p.crops);
        com.badlogic.gdx.utils.Array<String> options = com.badlogic.gdx.utils.Array.with("Vsi pridelki", NONE);
        for (String name : names) options.add(name);
        crop.setItems(options);
        if (options.contains(selected, false)) {
            crop.setSelected(selected);
            waitingCrop = null;
        } else {
            crop.setSelectedIndex(0);
            waitingCrop = selected; // npr. po neuspeli osvežitvi; velja spet, ko se parcele vrnejo
        }
        updating = false;
        apply();
    }

    /** Nastavi shranjene filtre; null ali neznana vrednost pomeni brez filtra. */
    public void restore(String useName, String regionName, String cropName) {
        updating = true;
        use.setSelected(useName);
        region.setSelected(regionName);
        crop.setSelectedIndex(0);
        updating = false;
        waitingCrop = cropName;
        reload();
    }

    private static String selected(SelectBox<String> box) {
        return box.getSelectedIndex() > 0 ? box.getSelected() : null;
    }

    /** Izbrana vrednost filtra ali null, če filter ni vklopljen. */
    public String selectedUse() { return selected(use); }

    public String selectedRegion() { return selected(region); }

    public String selectedCrop() { return waitingCrop != null ? waitingCrop : selected(crop); }

    private boolean matches(String type, Vector2 point, java.util.List<String> crops) {
        if (use.getSelectedIndex() != 0 && !type.equals(use.getSelected())) return false;
        if (region.getSelectedIndex() != 0) {
            Region r = regions.regionAt(point.x, point.y);
            if (r == null || !r.name.equals(region.getSelected())) return false;
        }
        if (crop.getSelectedIndex() == 0) return true;
        return NONE.equals(crop.getSelected()) ? crops.isEmpty() : crops.contains(crop.getSelected());
    }

    private void apply() {
        parcels.filter(p -> matches(p.data.optString("typeOfUse", "Ostalo"), p.point, p.crops));
        fields.filter(f -> matches("Njiva", f.center(), Collections.emptyList()));
        changed.run();
        updateCount();
    }

    public void updateCount() {
        int count = parcels.size() + fields.visibleFields().size();
        int total = parcels.allParcels().size() + fields.getFields().size();
        boolean active = use.getSelectedIndex() + region.getSelectedIndex() + crop.getSelectedIndex() > 0;
        toggle.setText((active ? "Filtri *  " : "Filtri  ") + count + " / " + total + "  [F]");
    }

    public boolean open() { return panel.isVisible(); }

    public void toggle() {
        if (open()) close();
        else {
            root.toFront();
            panel.clearActions();
            panel.setVisible(true);
            panel.getColor().a = 0;
            panel.addAction(com.badlogic.gdx.scenes.scene2d.actions.Actions.fadeIn(0.2f));
        }
    }

    public void close() {
        use.hideScrollPane();
        region.hideScrollPane();
        crop.hideScrollPane();
        panel.setVisible(false);
    }

    public void dispose() {
        close();
        root.remove();
        font.dispose();
        arrow.dispose();
    }
}
