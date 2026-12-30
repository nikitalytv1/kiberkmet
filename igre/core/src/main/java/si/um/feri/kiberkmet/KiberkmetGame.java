package si.um.feri.kiberkmet;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputMultiplexer;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.ScreenUtils;

import si.um.feri.kiberkmet.api.BackendData;
import si.um.feri.kiberkmet.tractor.field.Field;
import si.um.feri.kiberkmet.tractor.field.FieldLayer;
import si.um.feri.kiberkmet.tractor.field.FieldStore;
import si.um.feri.kiberkmet.tractor.Tractor;
import si.um.feri.kiberkmet.tractor.TractorTrail;
import si.um.feri.kiberkmet.map.MapCameraController;
import si.um.feri.kiberkmet.map.MapSettings;
import si.um.feri.kiberkmet.map.ParcelLayer;
import si.um.feri.kiberkmet.map.TileManager;
import si.um.feri.kiberkmet.map.WeatherLayer;
import si.um.feri.kiberkmet.map.utils.Constants;
import si.um.feri.kiberkmet.map.utils.Geolocation;
import si.um.feri.kiberkmet.map.utils.MapRasterTiles;
import si.um.feri.kiberkmet.map.utils.ZoomXY;
import si.um.feri.kiberkmet.regions.Region;
import si.um.feri.kiberkmet.regions.RegionLayer;
import si.um.feri.kiberkmet.regions.RegionLoader;
import si.um.feri.kiberkmet.ui.AttributionLabel;
import si.um.feri.kiberkmet.ui.ConfirmPopup;
import si.um.feri.kiberkmet.ui.FieldNameInput;
import si.um.feri.kiberkmet.ui.RegionInfoLabel;
import si.um.feri.kiberkmet.ui.ParcelInfo;
import si.um.feri.kiberkmet.ui.FilterPanel;
import si.um.feri.kiberkmet.ui.MapControls;
import si.um.feri.kiberkmet.ui.Theme;

import java.util.Collections;
import java.util.List;

public class KiberkmetGame extends ApplicationAdapter {

    private static final Geolocation SLOVENIA_CENTER = new Geolocation(46.12, 14.82);
    // okvir Slovenije (severozahod, jugovzhod)
    private static final Geolocation SLO_NW = new Geolocation(46.88, 13.37);
    private static final Geolocation SLO_SE = new Geolocation(45.42, 16.61);

    private static final float SAVE_SETTINGS_S = 2f;

    private OrthographicCamera camera;
    private TileManager tileManager;
    private MapCameraController cameraController;
    private AttributionLabel attribution;
    private RegionLayer regionLayer;
    private RegionInfoLabel regionInfo;
    private BackendData backendData;
    private ParcelLayer parcelLayer;
    private int nextParcel;
    private ParcelInfo parcelInfo;
    private FilterPanel filters;
    private MapControls controls;
    private WeatherLayer weather;
    private TractorTrail trail; // obstaja skupaj s traktorjem
    private float[] selection; // oglišča izbrane parcele ali njive
    private SpriteBatch batch;
    private Tractor tractor; // null, dokler igralec ne dvoklikne na regijo
    private FieldLayer fieldLayer; // narisane zemlje in risanje nove
    private FieldNameInput nameInput;
    private ZoomXY beginTile;      // izhodišče koordinat (za pretvorbo v širino/dolžino ob shranjevanju)
    private int lastTeleport = -1; // za Tab: naslednja zemlja
    private ConfirmPopup confirmPopup; // potrditev odstranitve zemlje
    private MapSettings settings;
    private float sinceSettingsSave;

    @Override
    public void create() {
        camera = new OrthographicCamera();
        camera.setToOrtho(false, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        camera.update();

        // izhodišče koordinat: zgornja leva ploščica mreže NUM_TILES x NUM_TILES okoli središča Slovenije
        ZoomXY centerTile = MapRasterTiles.getTileNumber(SLOVENIA_CENTER.lat, SLOVENIA_CENTER.lng, Constants.ZOOM);
        int offset = (Constants.NUM_TILES - 1) / 2;
        ZoomXY bt = new ZoomXY(Constants.ZOOM, centerTile.x - offset, centerTile.y - offset);

        // ploščice se nalagajo sproti v ozadju glede na pogled kamere
        tileManager = new TileManager(bt);


        Vector2 nw = MapRasterTiles.getPixelPosition(SLO_NW.lat, SLO_NW.lng, bt.x, bt.y);
        Vector2 se = MapRasterTiles.getPixelPosition(SLO_SE.lat, SLO_SE.lng, bt.x, bt.y);
        Rectangle sloveniaBounds = new Rectangle(nw.x, se.y, se.x - nw.x, nw.y - se.y);

        // statistične regije (enake kot v spletni aplikaciji), klik izbere regijo
        regionLayer = new RegionLayer(RegionLoader.load(Gdx.files.internal(RegionLoader.DEFAULT_FILE), bt));

        cameraController = new MapCameraController(camera, sloveniaBounds);
        cameraController.showAll();
        cameraController.setTapListener(this::onMapTap);
        // vnos imena je prvi, da med tipkanjem prestreže tipke
        nameInput = new FieldNameInput();
        confirmPopup = new ConfirmPopup();
        parcelInfo = new ParcelInfo();
        Gdx.input.setInputProcessor(new InputMultiplexer(confirmPopup, nameInput, parcelInfo.stage,
            cameraController.createInputProcessor()));

        attribution = new AttributionLabel();
        regionInfo = new RegionInfoLabel();
        batch = new SpriteBatch();
        beginTile = bt;
        fieldLayer = new FieldLayer();
        FieldStore.load(fieldLayer, bt); // zemlje iz prejšnjih iger
        parcelLayer = new ParcelLayer(bt, sloveniaBounds);
        filters = new FilterPanel(parcelInfo.stage, parcelLayer, fieldLayer, regionLayer, () -> {
            parcelInfo.close();
            nextParcel = 0;
            lastTeleport = -1;
        });
        controls = new MapControls(parcelInfo.stage, parcelLayer,
            () -> cameraController.zoomCentered(1f / 1.6f),
            () -> cameraController.zoomCentered(1.6f),
            () -> {
                parcelInfo.close();
                if (tractor != null) {
                    removeTractor();
                    fieldLayer.cancelDrawing();
                }
                cameraController.animateShowAll();
            });
        weather = new WeatherLayer(bt);
        restoreSettings();
        backendData = new BackendData();
        backendData.setOnParcelsChanged(data -> {
            parcelInfo.close();
            parcelLayer.setParcels(data);
            filters.reload();
        });
        backendData.loadFromEnvironment();
    }

    /** Pogled, filtri, vreme in traktor iz prejšnjega zagona. */
    private void restoreSettings() {
        settings = MapSettings.load();
        if (settings.hasView()) {
            Vector2 p = MapRasterTiles.getPixelPosition(settings.lat, settings.lng, beginTile.x, beginTile.y);
            cameraController.setView(p.x, p.y, (float) settings.zoom);
        }
        filters.restore(settings.use, settings.region, settings.crop);
        weather.setMode(settings.weather);
        if (settings.hasTractor()) {
            Vector2 p = MapRasterTiles.getPixelPosition(settings.tractorLat, settings.tractorLng, beginTile.x, beginTile.y);
            Region region = regionLayer.regionAt(p.x, p.y);
            if (region != null) { // zunaj Slovenije traktor ne bi mogel voziti
                spawnTractor(region, p);
                tractor.setHeading((float) settings.tractorHeading);
                cameraController.jumpToTarget(); // takoj na traktor, brez poleta čez Slovenijo
            }
        }
    }

    private void saveSettings() {
        settings.tractorLat = settings.tractorLng = Double.NaN;
        if (tractor != null) {
            Vector2 p = tractor.getPosition();
            Geolocation place = MapRasterTiles.getGeolocation(p.x, p.y, beginTile.x, beginTile.y);
            settings.tractorLat = place.lat;
            settings.tractorLng = place.lng;
            settings.tractorHeading = tractor.getHeading() % 360;
        }
        // med vožnjo pogled določa traktor, zato ohranimo zadnjega pred njo
        if (!cameraController.isFollowing()) {
            Geolocation center = MapRasterTiles.getGeolocation(camera.position.x, camera.position.y, beginTile.x, beginTile.y);
            settings.lat = center.lat;
            settings.lng = center.lng;
            settings.zoom = camera.zoom;
        }
        settings.use = filters.selectedUse();
        settings.region = filters.selectedRegion();
        settings.crop = filters.selectedCrop();
        settings.weather = weather.mode();
        settings.save();
    }

    /** Klik izbere regijo, dvoklik v regiji postavi traktor in nanj zaklene kamero. */
    private void onMapTap(float x, float y, int count) {
        filters.close();
        if (fieldLayer.isDrawing()) return;
        parcelInfo.close();
        Region region = regionLayer.regionAt(x, y);
        if (count >= 2) {
            if (region != null) spawnTractor(region, Tractor.randomPointIn(region));
            return;
        }
        Field field = fieldLayer.fieldOrLabelAt(x, y, camera.zoom);
        ParcelLayer.Parcel parcel = parcelLayer.parcelAt(x, y, camera.zoom);
        if (field != null || parcel != null) {
            Vector2 point = field != null ? field.center() : parcel.point;
            Geolocation location = MapRasterTiles.getGeolocation(point.x, point.y, beginTile.x, beginTile.y);
            Region owner = regionLayer.regionAt(point.x, point.y);
            if (tractor == null) {
                regionLayer.setSelected(owner);
                cameraController.focus(field != null ? field.bounds() : parcel.area(), ParcelInfo.WIDTH + 28f);
            }
            selection = field != null ? field.outline() : parcel.ring();
            if (field != null) {
                parcelInfo.show(field.name, field.hectares(location.lat), "Njiva", owner, point, location, null, Collections.emptyList());
            } else {
                parcelInfo.show(parcel.data.optString("name", "Parcela"), parcel.data.optDouble("areaHectares"),
                    parcel.data.optString("typeOfUse", "Ostalo"), owner, point, location, parcel.data.optJSONObject("analysis"), parcel.rated);
            }
            return;
        }
        if (cameraController.isFollowing()) return;
        regionLayer.setSelected(region); // klik izven regij počisti izbiro
        Gdx.app.log("Regija", region == null ? "brez" : region.toString());
    }

    private void removeTractor() {
        if (tractor != null) tractor.dispose();
        if (trail != null) trail.dispose();
        tractor = null;
        trail = null;
    }

    private void spawnTractor(Region region, Vector2 spawn) {
        removeTractor(); // naenkrat je na zemljevidu en traktor
        fieldLayer.cancelDrawing(); // nedokončana zemlja prejšnjega traktorja se zavrže
        // Slovenija = unija vseh 12 regij, zato traktor ne more zapeljati čez državno mejo
        tractor = new Tractor(region, (x, y) -> regionLayer.regionAt(x, y) != null, spawn.x, spawn.y);
        trail = new TractorTrail();
        regionLayer.setSelected(region);
        cameraController.follow(tractor.getPosition(), MapCameraController.closestZoom(), region.getBounds());
        Gdx.app.log("Traktor", "postavljen v regijo " + region);
    }

    @Override
    public void render() {
        ScreenUtils.clear(0, 0, 0, 1);

        // med vpisovanjem imena (in v okvirju, ko se vnos zapre) tipke ne krmilijo traktorja
        // tudi ko je odprto pojavno okno, traktor miruje in tipke ne gredo v igro
        boolean typing = nameInput.isActive() || confirmPopup.isActive();
        boolean justClosed = nameInput.consumeJustClosed() | confirmPopup.consumeJustClosed(); // oba ponastavi
        boolean keysFree = !typing && !justClosed;
        if (keysFree && Gdx.input.isKeyJustPressed(Input.Keys.F)) {
            parcelInfo.close();
            filters.toggle();
        }
        if (keysFree && filters.open() && Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            filters.close();
            keysFree = false;
        }
        if (keysFree && parcelInfo.visible() && Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            parcelInfo.close();
            keysFree = false;
        }
        if (keysFree && Gdx.input.isKeyJustPressed(Input.Keys.F5)) backendData.reload();
        if (keysFree && Gdx.input.isKeyJustPressed(Input.Keys.V)) weather.nextMode();
        if (keysFree && (Gdx.input.isKeyJustPressed(Input.Keys.EQUALS) || Gdx.input.isKeyJustPressed(Input.Keys.PLUS)
            || Gdx.input.isKeyJustPressed(Input.Keys.NUMPAD_ADD))) cameraController.zoomCentered(1f / 1.6f);
        if (keysFree && (Gdx.input.isKeyJustPressed(Input.Keys.MINUS)
            || Gdx.input.isKeyJustPressed(Input.Keys.NUMPAD_SUBTRACT))) cameraController.zoomCentered(1.6f);
        if (keysFree && tractor == null && Gdx.input.isKeyJustPressed(Input.Keys.P)) {
            filters.close();
            parcelInfo.close();
            List<Field> fields = fieldLayer.visibleFields();
            int online = parcelLayer.size();
            int total = online + fields.size();
            if (total > 0) {
                if (nextParcel >= total) nextParcel = 0;
                Rectangle parcel = nextParcel < online
                    ? parcelLayer.boundsAt(nextParcel)
                    : fields.get(nextParcel - online).bounds();
                nextParcel = (nextParcel + 1) % total;
                regionLayer.setSelected(null);
                cameraController.showArea(parcel);
            }
        }
        if (tractor != null && keysFree && !parcelInfo.visible()) handleTractorKeys();
        if (tractor != null && cameraController.isFollowing() && !typing && !parcelInfo.visible()) {
            tractor.update(Gdx.graphics.getDeltaTime(), camera.zoom); // pred kamero, da ji sledi brez zamika
        }
        cameraController.update();
        if (tractor != null) {
            Vector2 p = tractor.getPosition();
            trail.update(tractor, MapRasterTiles.getGeolocation(p.x, p.y, beginTile.x, beginTile.y), camera.zoom);
        }

        tileManager.render(camera);
        if (tractor == null) regionLayer.render(camera); // v traktor načinu se regije ne rišejo
        parcelLayer.render(camera);
        fieldLayer.render(camera, tractor != null ? tractor.getPosition() : null);
        if (tractor != null) {
            trail.render(camera);
            tractor.render(batch, camera);
        }
        if (parcelInfo.visible()) parcelLayer.renderSelection(camera, selection);
        weather.begin();
        for (ParcelLayer.Parcel p : parcelLayer.visibleParcels()) {
            weather.add(p.key, p.point, p.area(), camera);
        }
        for (Field f : fieldLayer.visibleFields()) {
            weather.add(f.center().toString(), f.center(), f.bounds(), camera);
        }
        weather.render();
        parcelLayer.renderStates(camera, weather::warning);
        parcelInfo.renderMarker(camera);
        fieldLayer.renderLabels(camera);
        attribution.render();
        regionInfo.render(regionLayer.getSelected(), hintText(), backendData.getStatus() + parcelLayer.summary());
        controls.update(parcelInfo.rightEdge(), !parcelInfo.visible() && !filters.open());
        parcelInfo.render();
        nameInput.render();
        confirmPopup.render();

        // sproti in ne le ob izhodu, da nastavitve preživijo tudi nasilno zaprtje
        sinceSettingsSave += Gdx.graphics.getDeltaTime();
        if (sinceSettingsSave >= SAVE_SETTINGS_S) {
            sinceSettingsSave = 0;
            saveSettings();
        }
    }

    /** Številka 1-9 na tipkovnici (zgornja vrsta ali številčnica) -> indeks 0-8, sicer -1. */
    private static int pressedNumber() {
        for (int i = 0; i < 9; i++) {
            if (Gdx.input.isKeyJustPressed(Input.Keys.NUM_1 + i)
                || Gdx.input.isKeyJustPressed(Input.Keys.NUMPAD_1 + i)) return i;
        }
        return -1;
    }

    /** Zemlja, na kateri trenutno stoji traktor, ali null. */
    private Field fieldUnderTractor() {
        if (tractor == null) return null;
        Vector2 p = tractor.getPosition();
        return fieldLayer.fieldAt(p.x, p.y);
    }

    /** Traktor se takoj prestavi na sredino shranjene zemlje, kamera skoči za njim. */
    private void teleportTo(int index) {
        List<Field> fields = fieldLayer.visibleFields();
        if (index < 0 || index >= fields.size()) return;
        Field field = fields.get(index);
        Vector2 c = field.center();
        tractor.teleport(c.x, c.y);
        trail.jump();
        cameraController.jumpToTarget();
        Region region = regionLayer.regionAt(c.x, c.y);
        if (region != null) regionLayer.setSelected(region);
        lastTeleport = index;
        Gdx.app.log("Teleport", field.name);
    }

    /**
     * Traktor način: Space = začni risanje, ESC = odstrani traktor.
     * Način risanja: Space = postavi točko, Enter = zaključi zemljo (vsaj 3 točke), ESC = prekliči risanje.
     */
    private void handleTractorKeys() {
        if (Gdx.input.isKeyJustPressed(Input.Keys.M)) trail.nextMode();
        boolean esc = Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE);
        boolean space = Gdx.input.isKeyJustPressed(Input.Keys.SPACE);
        boolean enter = Gdx.input.isKeyJustPressed(Input.Keys.ENTER)
            || Gdx.input.isKeyJustPressed(Input.Keys.NUMPAD_ENTER);

        if (fieldLayer.isDrawing()) {
            if (esc) {
                fieldLayer.cancelDrawing(); // točke se zavržejo, nazaj v traktor način
                cameraController.setZoomLocked(false);
            } else if (enter) {
                // finishDrawing zavrne premalo točk ali križajočo zaključno črto; risanje se nadaljuje
                Field field = fieldLayer.finishDrawing();
                if (field != null) {
                    filters.updateCount();
                    cameraController.setZoomLocked(false);
                    // takoj shrani s privzetim imenom (da se ne izgubi, če igro zapreš med vpisom),
                    // nato še enkrat z imenom, ki ga vpiše igralec
                    FieldStore.save(fieldLayer.getFields(), beginTile);
                    nameInput.open(field.name, name -> {
                        field.name = name;
                        FieldStore.save(fieldLayer.getFields(), beginTile);
                    });
                }
            } else if (space) {
                Vector2 p = tractor.getPosition();
                fieldLayer.addPoint(p.x, p.y, camera.zoom);
            }
            return;
        }

        if (esc) {
            // traktor izgine, kamera se odmakne na celo Slovenijo in spet deluje normalno
            cameraController.animateShowAll();
            removeTractor();
        } else if (space) {
            // risanje: kamera se povsem približa in odmikanje ni mogoče
            fieldLayer.startDrawing();
            cameraController.setZoomLocked(true);
        } else if (Gdx.input.isKeyJustPressed(Input.Keys.E) && fieldUnderTractor() != null) {
            // preimenovanje zemlje, na kateri stoji traktor; ESC ohrani staro ime
            Field field = fieldUnderTractor();
            nameInput.open(field.name, field.name, name -> {
                field.name = name;
                FieldStore.save(fieldLayer.getFields(), beginTile);
            });
        } else if (Gdx.input.isKeyJustPressed(Input.Keys.R) && fieldUnderTractor() != null) {
            // pojavno okno za potrditev; zemlja se odstrani šele ob "Odstrani"
            Field field = fieldUnderTractor();
            confirmPopup.open("Res odstranim zemljo \"" + field.name + "\"?", "Odstrani", () -> {
                fieldLayer.removeField(field);
                filters.updateCount();
                FieldStore.save(fieldLayer.getFields(), beginTile);
                if (lastTeleport >= fieldLayer.visibleFields().size()) lastTeleport = -1;
                Gdx.app.log("Zemlja", "odstranjena: " + field.name);
            });
        } else if (Gdx.input.isKeyJustPressed(Input.Keys.TAB) && !fieldLayer.visibleFields().isEmpty()) {
            teleportTo((lastTeleport + 1) % fieldLayer.visibleFields().size()); // naslednja zemlja
        } else {
            int number = pressedNumber();
            if (number >= 0) teleportTo(number);
        }
    }

    private String hintText() {
        if (tractor != null && fieldLayer.isDrawing()) {
            int n = fieldLayer.draftPointCount();
            String enter = n >= FieldLayer.MIN_POINTS
                ? "Enter: končaj zemljo"
                : "Enter: končaj zemljo (še " + (FieldLayer.MIN_POINTS - n) + " točk)";
            String hint = "RISANJE  Space: postavi točko (" + n + ")   " + enter + "   ESC: prekliči risanje";
            String message = fieldLayer.getMessage(); // npr. zakaj točka ni bila dodana
            return message != null ? hint + "\n" + message : hint;
        }
        if (cameraController.isFollowing() && tractor != null) {
            StringBuilder hint = new StringBuilder()
                .append("WASD / puščice: vožnja   Shift: hitrost (").append(tractor.getSpeedMode().label).append(")")
                .append("   Space: risanje zemlje   M: vlaga tal   V: vreme (").append(weather.mode().label)
                .append(")   ESC: odstrani traktor")
                .append('\n').append(trail.status());
            Field here = fieldUnderTractor();
            if (here != null) {
                hint.append("\nNa zemlji: ").append(here.name).append("   E: preimenuj   R: odstrani");
            }
            List<Field> fields = fieldLayer.visibleFields();
            if (fields.isEmpty()) {
                hint.append("\n\nTvoje zemlje: še nobene");
            } else {
                hint.append("\n\nTvoje zemlje (1-9 ali Tab: teleport):");
                for (int i = 0; i < Math.min(9, fields.size()); i++) {
                    hint.append('\n').append(i + 1).append("  ").append(fields.get(i).name);
                }
                if (fields.size() > 9) hint.append("\n... in še ").append(fields.size() - 9).append(" (Tab)");
            }
            return hint.toString();
        }
        return "Klik: parcela, njiva ali regija   Dvoklik: postavi traktor   F5: osveži podatke   V: vreme (" + weather.mode().label + ")"
            + (parcelLayer.size() > 0 || !fieldLayer.visibleFields().isEmpty() ? "   P: naslednja parcela ali njiva" : "");
    }

    @Override
    public void resize(int width, int height) {
        // pri minimiziranju na Windows je velikost 0x0
        if (cameraController == null || width <= 0 || height <= 0) return;
        cameraController.resize(width, height);
        parcelInfo.resize(width, height);
    }

    @Override
    public void dispose() {
        if (settings != null) saveSettings();
        if (tileManager != null) tileManager.dispose();
        removeTractor();
        if (fieldLayer != null) fieldLayer.dispose();
        if (nameInput != null) nameInput.dispose();
        if (confirmPopup != null) confirmPopup.dispose();
        if (batch != null) batch.dispose();
        if (regionLayer != null) regionLayer.dispose();
        if (regionInfo != null) regionInfo.dispose();
        if (backendData != null) backendData.dispose();
        if (parcelLayer != null) parcelLayer.dispose();
        if (filters != null) filters.dispose();
        if (weather != null) weather.dispose();
        if (controls != null) controls.dispose();
        if (parcelInfo != null) parcelInfo.dispose();
        if (attribution != null) attribution.dispose();
        Theme.dispose();
    }
}
