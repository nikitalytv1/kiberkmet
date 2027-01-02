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
import si.um.feri.kiberkmet.map.Land;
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
import si.um.feri.kiberkmet.ui.LoginScreen;
import si.um.feri.kiberkmet.ui.RegionInfoLabel;
import si.um.feri.kiberkmet.ui.ParcelInfo;
import si.um.feri.kiberkmet.ui.FilterPanel;
import si.um.feri.kiberkmet.ui.MapControls;
import si.um.feri.kiberkmet.ui.Theme;
import si.um.feri.kiberkmet.ui.AreaStatistics;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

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
    private LoginScreen login;
    private ParcelLayer parcelLayer;
    private int nextParcel;
    private ParcelInfo parcelInfo;
    private FilterPanel filters;
    private MapControls controls;
    private AreaStatistics areaStatistics;
    private WeatherLayer weather;
    private TractorTrail trail; // obstaja skupaj s traktorjem
    private float[] selection; // oglišča izbrane parcele ali njive
    private SpriteBatch batch;
    private Tractor tractor; // null, dokler igralec ne dvoklikne na regijo
    private FieldLayer fieldLayer; // narisane zemlje in risanje nove
    private String fieldsOwner; // ID uporabnika, čigar zemlje so v fieldLayer, ali null
    private boolean uploadWanted;  // po osvežitvi parcel ali risanju pošljemo čakajoče zemlje
    private Field uploading;       // zemlja, ki jo strežnik ravno shranjuje, ali null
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
        backendData = new BackendData();
        login = new LoginScreen(backendData);
        areaStatistics = new AreaStatistics(bt,camera);
        Gdx.input.setInputProcessor(new InputMultiplexer(login.stage, confirmPopup, nameInput, areaStatistics.stage, parcelInfo.stage, areaStatistics.input,
            cameraController.createInputProcessor()));

        attribution = new AttributionLabel();
        regionInfo = new RegionInfoLabel();
        batch = new SpriteBatch();
        beginTile = bt;
        fieldLayer = new FieldLayer();
        parcelLayer = new ParcelLayer(bt, sloveniaBounds);
        fieldLayer.setOnline(parcelLayer.allParcels());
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
        backendData.setOnParcelsChanged(data -> {
            parcelInfo.close();
            parcelLayer.setParcels(data);
            filters.reload();
            uploadWanted = true;
        });
        backendData.setOnSignInNeeded(this::openLogin);
        backendData.start();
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

    private void openLogin(String reason) {
        filters.close();
        parcelInfo.close();
        login.open(reason);
    }

    /** Tipka L: prijava ali, po potrditvi, odjava. */
    private void toggleAccount() {
        if (!backendData.isSignedIn()) {
            openLogin(null);
            return;
        }
        confirmPopup.open("Odjavim uporabnika " + backendData.userName() + "?", "Odjavi", () -> {
            backendData.signOut();
            openLogin(null);
        });
    }

    /** Ob prijavi, odjavi ali menjavi računa pokaže samo zemlje prijavljenega uporabnika. */
    private void syncFields() {
        String userId = backendData.userId();
        if (Objects.equals(userId, fieldsOwner)) return;
        areaStatistics.reset();
        if (fieldLayer.isDrawing()) cameraController.setZoomLocked(false);
        parcelInfo.close();
        fieldLayer.clear();
        fieldsOwner = userId;
        uploading = null; // odgovor za prejšnjega uporabnika ne pride več
        if (userId != null) FieldStore.load(fieldLayer, beginTile, userId);
        lastTeleport = -1;
        nextParcel = 0;
        filters.updateCount();
    }

    /** Zemlje, ki so samo na tem računalniku, shrani kot parcele uporabnika. */
    private void uploadFields() {
        if (!uploadWanted || fieldsOwner == null || uploading != null
            || nameInput.isActive() || backendData.isLoading()) return;
        uploadWanted = false;
        uploadNext(new ArrayList<>(fieldLayer.getFields()), false);
    }

    private void uploadNext(List<Field> waiting, boolean changed) {
        uploading = null;
        while (!waiting.isEmpty() && backendData.isSignedIn()) {
            Field field = waiting.remove(0);
            if (!fieldLayer.getFields().contains(field)) continue; // medtem odstranjena
            if (isOnline(field)) { // shranjena je bila že prej, le odgovora nismo dobili
                removeField(field);
                continue;
            }
            uploading = field;
            backendData.createParcel(field.name, "Njiva", "#" + ParcelLayer.colorFor("Njiva").toString().substring(0, 6),
                FieldStore.polygon(field, beginTile), error -> {
                    if (error == null) removeField(field); // odslej jo prikazuje ParcelLayer
                    if (BackendData.UNREACHABLE.equals(error)) waiting.clear(); // poskusimo ob naslednji osvežitvi
                    uploadNext(waiting, changed || error == null);
                });
            return;
        }
        if (changed && backendData.isSignedIn()) backendData.fetchAgain();
    }

    private boolean isOnline(Field field) {
        JSONArray ring = FieldStore.polygon(field, beginTile).getJSONArray("coordinates").getJSONArray(0);
        for (ParcelLayer.Parcel p : parcelLayer.allParcels()) {
            JSONArray other = p.data.getJSONObject("coordinates").getJSONArray("coordinates").getJSONArray(0);
            boolean same = other.length() == ring.length();
            for (int i = 0; same && i < ring.length(); i++) {
                same = Math.abs(ring.getJSONArray(i).getDouble(0) - other.getJSONArray(i).getDouble(0)) < 2e-6
                    && Math.abs(ring.getJSONArray(i).getDouble(1) - other.getJSONArray(i).getDouble(1)) < 2e-6;
            }
            if (same) return true;
        }
        return false;
    }

    private void removeField(Field field) {
        fieldLayer.removeField(field);
        filters.updateCount();
        saveFields();
    }

    /** Vidna zemljišča uporabnika: parcele s strežnika in zemlje, ki na strežnik še čakajo. */
    private List<Land> lands() {
        List<Land> lands = new ArrayList<>(parcelLayer.visibleParcels());
        lands.addAll(fieldLayer.visibleFields());
        return lands;
    }

    /** Zemljišča, ki dobijo napis; parcela šele, ko je na zaslonu dovolj velika. */
    private List<Land> labelledLands() {
        List<Land> lands = new ArrayList<>(fieldLayer.visibleFields());
        for (ParcelLayer.Parcel p : parcelLayer.visibleParcels()) {
            if (Math.max(p.area().width, p.area().height) > 40f * camera.zoom) lands.add(p);
        }
        return lands;
    }

    private void saveFields() {
        if (fieldsOwner != null) FieldStore.save(fieldLayer.getFields(), beginTile, fieldsOwner);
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
            selection = field != null ? field.ring() : parcel.ring();
            if (field != null) {
                parcelInfo.show(field.name, field.hectares(beginTile.x,beginTile.y), "Njiva", owner, point, location, null, Collections.emptyList());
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
        syncFields();
        uploadFields();

        // med vpisovanjem imena (in v okvirju, ko se vnos zapre) tipke ne krmilijo traktorja
        // tudi ko je odprto pojavno okno, traktor miruje in tipke ne gredo v igro
        boolean typing = nameInput.isActive() || confirmPopup.isActive() || login.isOpen();
        boolean justClosed = nameInput.consumeJustClosed() | confirmPopup.consumeJustClosed()
            | login.consumeJustClosed(); // ponastavi vse
        boolean keysFree = !typing && !justClosed;
        if(keysFree && !fieldLayer.isDrawing() && Gdx.input.isKeyJustPressed(Input.Keys.B)) {
            parcelInfo.close();filters.close();areaStatistics.toggle();
        }
        if(keysFree && areaStatistics.open() && Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            areaStatistics.toggle();keysFree=false;
        }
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
        if (keysFree && Gdx.input.isKeyJustPressed(Input.Keys.L)) toggleAccount();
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
        if (tractor != null && keysFree && !parcelInfo.visible() && !areaStatistics.open()) handleTractorKeys();
        if (tractor != null && cameraController.isFollowing() && !typing && !parcelInfo.visible() && !areaStatistics.open()) {
            tractor.update(Gdx.graphics.getDeltaTime(), camera.zoom); // pred kamero, da ji sledi brez zamika
        }
        if (!login.isOpen() && !areaStatistics.open()) cameraController.update();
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
        fieldLayer.renderLabels(camera, labelledLands());
        attribution.render();
        regionInfo.render(regionLayer.getSelected(), hintText(), backendData.getStatus() + parcelLayer.summary()
            + (fieldLayer.getFields().isEmpty() ? "" : "   Še niso na strežniku: " + fieldLayer.getFields().size()));
        controls.update(parcelInfo.rightEdge(), !parcelInfo.visible() && !filters.open());
        parcelInfo.render();
        areaStatistics.update(lands());
        areaStatistics.render(camera);
        nameInput.render();
        confirmPopup.render();
        login.render(Gdx.graphics.getDeltaTime());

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
    private Land landUnderTractor() {
        if (tractor == null) return null;
        Vector2 p = tractor.getPosition();
        Field field = fieldLayer.fieldAt(p.x, p.y);
        return field != null ? field : parcelLayer.parcelAt(p.x, p.y, 0);
    }

    /** Traktor se takoj prestavi na sredino shranjene zemlje, kamera skoči za njim. */
    private void teleportTo(int index) {
        List<Land> lands = lands();
        if (index < 0 || index >= lands.size()) return;
        Land land = lands.get(index);
        Vector2 c = land.center();
        tractor.teleport(c.x, c.y);
        trail.jump();
        cameraController.jumpToTarget();
        Region region = regionLayer.regionAt(c.x, c.y);
        if (region != null) regionLayer.setSelected(region);
        lastTeleport = index;
        Gdx.app.log("Teleport", land.name());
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
                    saveFields();
                    nameInput.open(field.name, name -> {
                        field.name = name;
                        saveFields();
                        uploadWanted = true;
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
        } else if (space && fieldsOwner == null) {
            openLogin("Za risanje zemlje se prijavi."); // zemlja mora imeti lastnika
        } else if (space) {
            // risanje: kamera se povsem približa in odmikanje ni mogoče
            fieldLayer.startDrawing();
            cameraController.setZoomLocked(true);
        } else if (Gdx.input.isKeyJustPressed(Input.Keys.E) && landUnderTractor() != null) {
            renameLand(landUnderTractor());
        } else if (Gdx.input.isKeyJustPressed(Input.Keys.R) && landUnderTractor() != null) {
            removeLand(landUnderTractor());
        } else if (Gdx.input.isKeyJustPressed(Input.Keys.TAB) && !lands().isEmpty()) {
            teleportTo((lastTeleport + 1) % lands().size()); // naslednja zemlja
        } else {
            int number = pressedNumber();
            if (number >= 0) teleportTo(number);
        }
    }

    /** Vpis novega imena; ESC ohrani staro. */
    private void renameLand(Land land) {
        if (land == uploading) return; // na strežnik ravno potuje s starim imenom
        nameInput.open(land.name(), land.name(), name -> {
            if (name.equals(land.name())) return;
            if (land instanceof ParcelLayer.Parcel) {
                backendData.renameParcel(((ParcelLayer.Parcel) land).id(), name);
            } else {
                ((Field) land).name = name;
                saveFields();
                uploadWanted = true;
            }
        });
    }

    /** Zemljišče se odstrani šele po potrditvi v pojavnem oknu. */
    private void removeLand(Land land) {
        if (land == uploading) return;
        String name = land.name().length() > 24 ? land.name().substring(0, 24) + "..." : land.name();
        if (land instanceof ParcelLayer.Parcel) {
            confirmPopup.open("Izbrišem »" + name + "« tudi s strežnika?", "Izbriši",
                () -> backendData.deleteParcel(((ParcelLayer.Parcel) land).id()));
        } else {
            confirmPopup.open("Res odstranim zemljo »" + name + "«?", "Odstrani", () -> {
                if (land != uploading) removeField((Field) land);
            });
        }
    }

    private String hintText() {
        if (areaStatistics.open()) {
            return "Klik: povleci za statistiko območja   B: prekliči   ESC: prekliči";
        }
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
                .append(")   B: označi območje za statistiko   ESC: odstrani traktor")
                .append('\n').append(trail.status());
            Land here = landUnderTractor();
            if (here != null) {
                hint.append("\nNa zemlji: ").append(here.name()).append("   E: preimenuj   R: odstrani");
            }
            List<Land> fields = lands();
            if (fieldsOwner == null) {
                hint.append("\n\nZa svoje zemlje se prijavi (tipka L)");
            } else if (fields.isEmpty()) {
                hint.append("\n\nTvoje zemlje: še nobene");
            } else {
                hint.append("\n\nTvoje zemlje (1-9 ali Tab: teleport):");
                for (int i = 0; i < Math.min(9, fields.size()); i++) {
                    hint.append('\n').append(i + 1).append("  ").append(fields.get(i).name());
                }
                if (fields.size() > 9) hint.append("\n... in še ").append(fields.size() - 9).append(" (Tab)");
            }
            return hint.toString();
        }
        return "Klik: parcela ali regija   B: označi območje za statistiko   F5: osveži   V: vreme (" + weather.mode().label + ")"
            + (backendData.isSignedIn() ? "   L: odjava" : "   L: prijava")
            + (parcelLayer.size() > 0 || !fieldLayer.visibleFields().isEmpty() ? "   P: naslednja parcela ali njiva" : "");
    }

    @Override
    public void resize(int width, int height) {
        // pri minimiziranju na Windows je velikost 0x0
        if (cameraController == null || width <= 0 || height <= 0) return;
        cameraController.resize(width, height);
        parcelInfo.resize(width, height);
        areaStatistics.resize(width,height);
        login.resize(width, height);
    }

    @Override
    public void dispose() {
        if (settings != null) saveSettings();
        if (tileManager != null) tileManager.dispose();
        removeTractor();
        if (fieldLayer != null) fieldLayer.dispose();
        if (nameInput != null) nameInput.dispose();
        if (confirmPopup != null) confirmPopup.dispose();
        if (login != null) login.dispose();
        if (batch != null) batch.dispose();
        if (regionLayer != null) regionLayer.dispose();
        if (regionInfo != null) regionInfo.dispose();
        if (backendData != null) backendData.dispose();
        if (parcelLayer != null) parcelLayer.dispose();
        if (filters != null) filters.dispose();
        if (weather != null) weather.dispose();
        if (controls != null) controls.dispose();
        if (areaStatistics != null) areaStatistics.dispose();
        if (parcelInfo != null) parcelInfo.dispose();
        if (attribution != null) attribution.dispose();
        Theme.dispose();
    }
}
