package si.um.feri.kiberkmet.api;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Net;
import com.badlogic.gdx.utils.Disposable;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Properties;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Prijava v spletni API in celotni podatki uporabnikovih parcel, brez izrisa. */
public class BackendData implements Disposable {

    public static final String UNREACHABLE = "Backend ni dosegljiv. Preveri naslov in zagon strežnika.";

    private final String apiUrl;
    private JSONObject user;
    private JSONArray parcels = new JSONArray();
    private Consumer<JSONArray> onParcelsChanged;
    private String accessToken;
    private String refreshToken;
    private String status = "Uporabnik ni prijavljen.";
    private Net.HttpRequest request;
    private int version;
    private int fetches; // odgovor starejše zahteve ne sme povoziti novejšega
    private boolean loading;
    private boolean disposed;
    private boolean remember;      // žeton zapišemo na disk samo na uporabnikovo željo
    private boolean signedOut;     // po odjavi se ne prijavimo sami iz .env
    private Consumer<String> signInResult; // čaka na izid prijave: napaka ali null ob uspehu
    private Consumer<String> onSignInNeeded = reason -> { };

    public BackendData() {
        String configured = System.getenv("KIBERKMET_API_URL");
        apiUrl = (configured == null || configured.trim().isEmpty()
            ? "http://localhost:5001" : configured.trim()).replaceAll("/+$", "");
    }

    /** Klic, ko je potrebna prijava; dobi razlog ali null. */
    public void setOnSignInNeeded(Consumer<String> listener) {
        onSignInNeeded = listener;
    }

    /** Ob zagonu: shranjena prijava, nato prijavni par iz okolja ali .env, sicer zaslon za prijavo. */
    public void start() {
        String saved = SavedSession.load(apiUrl);
        if (saved == null) {
            loadFromEnvironment();
            return;
        }
        logout();
        loading = true;
        remember = true;
        status = "Obnavljam prijavo ...";
        refreshToken = saved;
        refreshSession(() -> send(Net.HttpMethods.GET, "/api/users/me", null, accessToken, (code, json) -> {
            if (code != 200) {
                fail("Prijave ni bilo mogoče obnoviti (HTTP " + code + ").", true);
                return;
            }
            user = new JSONObject(json);
            fetchParcels(false);
        }));
    }

    private void loadFromEnvironment() {
        String email = System.getenv("KIBERKMET_EMAIL");
        String password = System.getenv("KIBERKMET_PASSWORD");
        if (email == null && password == null) {
            try {
                Properties login = projectLogin();
                email = login.getProperty("KIBERKMET_EMAIL");
                password = login.getProperty("KIBERKMET_PASSWORD");
            } catch (IOException e) {
                fail("Datoteke kiberkmet/.env ni mogoče prebrati.", false);
                return;
            }
        }
        if (email == null || email.trim().isEmpty() || password == null || password.isEmpty()) {
            onSignInNeeded.accept(null);
            return;
        }
        signIn(email, password, false, error -> { });
    }

    /** Gradle zažene igro iz igre/assets. Preberemo samo prijavni par iz korena projekta. */
    private static Properties projectLogin() throws IOException {
        Properties login = new Properties();
        Path dir = Paths.get("").toAbsolutePath();
        for (int i = 0; i <= 2 && dir != null; i++, dir = dir.getParent()) {
            Path file = dir.resolve(".env");
            if (!Files.isRegularFile(dir.resolve("igre/settings.gradle")) || !Files.isRegularFile(file)) continue;
            for (String line : Files.readAllLines(file)) {
                String[] pair = line.split("=", 2);
                String key = pair[0].trim();
                if (pair.length != 2 || !(key.equals("KIBERKMET_EMAIL") || key.equals("KIBERKMET_PASSWORD"))) continue;
                String value = pair[1].trim();
                if (value.length() >= 2 && (value.startsWith("\"") && value.endsWith("\"")
                    || value.startsWith("'") && value.endsWith("'"))) {
                    value = value.substring(1, value.length() - 1);
                }
                login.setProperty(key, value);
            }
            break;
        }
        return login;
    }

    /** Ustvari račun in ga takoj prijavi. */
    public void register(String name, String email, String password, boolean remember, Consumer<String> result) {
        logout();
        signInResult = result;
        loading = true;
        status = "Ustvarjam račun ...";
        JSONObject body = new JSONObject().put("name", name).put("email", email).put("password", password);
        send(Net.HttpMethods.POST, "/api/users/register", body, null, (code, json) -> {
            if (code != 201) fail(serverError(code, json, "Računa ni bilo mogoče ustvariti"), true);
            else signIn(email, password, remember, result);
        });
    }

    /**
     * Uporabi isti račun kot spletna aplikacija. Ob menjavi računa počisti stare podatke.
     *
     * @param remember ali naj prijava ostane tudi po ponovnem zagonu
     * @param result   dobi besedilo napake ali null, če je prijava uspela
     */
    public void signIn(String email, String password, boolean remember, Consumer<String> result) {
        logout();
        signInResult = result;
        this.remember = remember;
        loading = true;
        status = "Prijavljam uporabnika ...";
        JSONObject body = new JSONObject().put("email", email.trim()).put("password", password);
        send(Net.HttpMethods.POST, "/api/users/login", body, null, (code, json) -> {
            if (code != 200) {
                fail(serverError(code, json, "Prijava ni uspela"), true);
                return;
            }
            JSONObject data = new JSONObject(json);
            JSONObject account = data.getJSONObject("user");
            String access = data.getString("accessToken");
            String refresh = data.getString("refreshToken");
            user = account;
            signedOut = false;
            saveTokens(access, refresh);
            if (!remember) SavedSession.delete(); // morebitna prijava prejšnjega računa
            Consumer<String> listener = signInResult;
            signInResult = null;
            if (listener != null) listener.accept(null);
            fetchParcels(true);
        });
    }

    /** Odjava na uporabnikovo željo; pozabi tudi shranjeno prijavo. */
    public void signOut() {
        logout();
        signedOut = true;
        SavedSession.delete();
    }

    private void saveTokens(String access, String refresh) {
        accessToken = access;
        refreshToken = refresh;
        if (remember) SavedSession.save(apiUrl, refresh);
    }

    /** Pri napaki v podatkih strežnik pove razlog; pri svojih napakah ga ne pokažemo. */
    private static String serverError(int code, String json, String fallback) {
        if (code >= 400 && code < 500) {
            try {
                return new JSONObject(json).getString("error");
            } catch (RuntimeException e) {
                Gdx.app.log("Backend", "Odgovor brez opisa napake.");
            }
        }
        return fallback + " (HTTP " + code + ").";
    }

    public void reload() {
        if (loading) return;
        if (user == null) {
            if (signedOut) onSignInNeeded.accept(null);
            else start();
            return;
        }
        fetchAgain();
    }

    /** Ponovno prebere parcele, tudi če osveževanje že teče (njegov odgovor bi bil zastarel). */
    public void fetchAgain() {
        loading = true;
        fetchParcels(true);
    }

    /**
     * Shrani zemljo kot parcelo uporabnika. Seznama ne osveži, da jih lahko shranimo več zapored.
     *
     * @param polygon GeoJSON Polygon
     * @param result  besedilo napake ali null, če je parcela shranjena
     */
    public void createParcel(String name, String typeOfUse, String color, JSONObject polygon, Consumer<String> result) {
        status = "Shranjujem »" + name + "« ...";
        JSONObject body = new JSONObject().put("name", name).put("typeOfUse", typeOfUse)
            .put("color", color).put("coordinates", polygon);
        write(Net.HttpMethods.POST, "/api/parcele", body, true, "»" + name + "« ni shranjena na strežnik", result);
    }

    public void renameParcel(String id, String name) {
        status = "Preimenujem parcelo ...";
        write(Net.HttpMethods.PUT, "/api/parcele/" + id, new JSONObject().put("name", name), true,
            "Parcela ni preimenovana", error -> { if (error == null) fetchAgain(); });
    }

    public void deleteParcel(String id) {
        status = "Brišem parcelo ...";
        write(Net.HttpMethods.DELETE, "/api/parcele/" + id, null, true,
            "Parcela ni izbrisana", error -> { if (error == null) fetchAgain(); });
    }

    /** Sprememba na strežniku; ob poteklem žetonu ga osveži in poskusi še enkrat. */
    private void write(String method, String path, JSONObject body, boolean allowRefresh, String failure,
                       Consumer<String> result) {
        Runnable unreachable = () -> {
            fail(failure + ": " + UNREACHABLE, false);
            result.accept(UNREACHABLE);
        };
        send(method, path, body, accessToken, (code, json) -> {
            if (code == 401 && allowRefresh) {
                refreshSession(() -> write(method, path, body, false, failure, result), unreachable);
            } else if (code >= 200 && code < 300) {
                result.accept(null);
            } else {
                String error = serverError(code, json, "napaka strežnika");
                fail(failure + ": " + error, code == 401);
                result.accept(error);
            }
        }, unreachable);
    }

    public void setOnParcelsChanged(Consumer<JSONArray> listener) {
        onParcelsChanged = listener;
    }

    private void setParcels(JSONArray data) {
        parcels = data;
        if (onParcelsChanged != null) onParcelsChanged.accept(data);
    }

    private void fetchParcels(boolean allowRefresh) {
        status = "Pridobivam parcele ...";
        // Backend iz JWT doloci userId in vrne samo parcele tega uporabnika.
        int fetch = ++fetches;
        send(Net.HttpMethods.GET, "/api/parcele", null, accessToken, (code, json) -> {
            if (fetch != fetches) return;
            if (code == 401 && allowRefresh) {
                refreshSession(() -> fetchParcels(false)); // po osvežitvi ponovimo zahtevo samo enkrat
            } else if (code != 200) {
                fail("Pridobivanje parcel ni uspelo (HTTP " + code + ").", code == 401);
            } else {
                // Ohranimo celoten odgovor: geometrijo, analize, cropPlans in vsa ostala polja.
                setParcels(new JSONArray(json));
                loading = false;
                status = "Osveženo ob " + LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"))
                    + "   Pridobljenih parcel: " + parcels.length() + "   Prijavljen: " + userName();
                Gdx.app.log("Backend", status);
            }
        });
    }

    private void refreshSession(Runnable next) {
        refreshSession(next, () -> fail(UNREACHABLE, false));
    }

    private void refreshSession(Runnable next, Runnable unreachable) {
        send(Net.HttpMethods.POST, "/api/users/refresh",
            new JSONObject().put("refreshToken", refreshToken), null, (code, json) -> {
                if (code == 401) {
                    SavedSession.delete();
                    fail("Seja je potekla. Prijavi se znova.", true);
                    onSignInNeeded.accept(status);
                    return;
                }
                if (code != 200) {
                    fail("Prijave ni bilo mogoče obnoviti (HTTP " + code + ").", true);
                    return;
                }
                JSONObject data = new JSONObject(json);
                String access = data.getString("accessToken");
                String refresh = data.getString("refreshToken");
                saveTokens(access, refresh);
                next.run();
            }, unreachable);
    }

    private void send(String method, String path, JSONObject body, String token,
                      BiConsumer<Integer, String> onResponse) {
        send(method, path, body, token, onResponse, () -> fail(UNREACHABLE, false));
    }

    private void send(String method, String path, JSONObject body, String token,
                      BiConsumer<Integer, String> onResponse, Runnable unreachable) {
        final int expectedVersion = version;
        request = new Net.HttpRequest(method);
        request.setUrl(apiUrl + path);
        request.setTimeOut(15000);
        request.setHeader("Accept", "application/json");
        if (token != null) request.setHeader("Authorization", "Bearer " + token);
        if (body != null) {
            request.setHeader("Content-Type", "application/json; charset=UTF-8");
            request.setContent(body.toString());
        }
        Gdx.net.sendHttpRequest(request, new Net.HttpResponseListener() {
            @Override
            public void handleHttpResponse(Net.HttpResponse response) {
                int code = response.getStatus().getStatusCode();
                String json = response.getResultAsString();
                // HTTP tece v ozadju; skupne podatke spreminjamo samo na glavni niti igre.
                Gdx.app.postRunnable(() -> {
                    if (disposed || version != expectedVersion) return;
                    request = null;
                    if (code <= 0) { // libGDX nedosegljiv strežnik včasih javi kot odgovor s kodo -1
                        unreachable.run();
                        return;
                    }
                    try {
                        onResponse.accept(code, json);
                    } catch (RuntimeException e) {
                        fail("Backend je vrnil neveljaven JSON ali nepricakovane podatke.", false);
                    }
                });
            }

            @Override
            public void failed(Throwable error) {
                Gdx.app.postRunnable(() -> {
                    if (disposed || version != expectedVersion) return;
                    request = null;
                    unreachable.run();
                });
            }

            @Override
            public void cancelled() {
                // Prejsnja seja ob odjavi ali menjavi uporabnika ni vec veljavna.
            }
        });
    }

    private void fail(String message, boolean clearSession) {
        Consumer<String> listener = signInResult;
        if (clearSession) logout();
        signInResult = null;
        loading = false;
        status = message;
        Gdx.app.log("Backend", message);
        if (listener != null) listener.accept(message);
    }

    /** Počisti sejo v pomnilniku; shranjena prijava na disku ostane. */
    private void logout() {
        version++;
        signInResult = null;
        if (request != null) Gdx.net.cancelHttpRequest(request);
        request = null;
        user = null;
        setParcels(new JSONArray());
        accessToken = null;
        refreshToken = null;
        loading = false;
        status = "Uporabnik ni prijavljen.";
    }

    /** Celotni podatki ostanejo v pomnilniku; getterja vrneta kopijo za nadaljnjo obdelavo. */
    public JSONObject getUser() {
        return user == null ? null : new JSONObject(user.toString());
    }

    public JSONArray getParcels() {
        return new JSONArray(parcels.toString());
    }

    public boolean isSignedIn() {
        return user != null;
    }

    /** ID prijavljenega uporabnika ali null. */
    public String userId() {
        return user == null ? null : user.optString("id", null);
    }

    /** Ime prijavljenega uporabnika ali prazno besedilo. */
    public String userName() {
        return user == null ? "" : user.optString("name", user.optString("email"));
    }

    public boolean isLoading() {
        return loading;
    }

    public String getStatus() {
        return status;
    }

    @Override
    public void dispose() {
        disposed = true;
        logout();
    }
}
