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

    private final String apiUrl;
    private JSONObject user;
    private JSONArray parcels = new JSONArray();
    private Consumer<JSONArray> onParcelsChanged;
    private String accessToken;
    private String refreshToken;
    private String status = "Uporabnik ni prijavljen.";
    private Net.HttpRequest request;
    private int version;
    private boolean loading;
    private boolean disposed;

    public BackendData() {
        String configured = System.getenv("KIBERKMET_API_URL");
        apiUrl = (configured == null || configured.trim().isEmpty()
            ? "http://localhost:5001" : configured.trim()).replaceAll("/+$", "");
    }

    public void loadFromEnvironment() {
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
            status = "V kiberkmet/.env nastavi KIBERKMET_EMAIL in KIBERKMET_PASSWORD.";
            Gdx.app.log("Backend", status);
            return;
        }
        login(email, password);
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

    /** Uporabi isti racun kot spletna aplikacija. Ob menjavi racuna pocisti stare podatke. */
    public void login(String email, String password) {
        logout();
        if (email == null || email.trim().isEmpty() || password == null || password.isEmpty()) {
            fail("E-posta in geslo sta obvezna.", false);
            return;
        }
        loading = true;
        status = "Prijavljam uporabnika ...";
        JSONObject body = new JSONObject().put("email", email.trim()).put("password", password);
        send(Net.HttpMethods.POST, "/api/users/login", body, null, (code, json) -> {
            if (code != 200) {
                fail("Prijava ni uspela (HTTP " + code + "). Preveri e-posto in geslo.", true);
                return;
            }
            JSONObject data = new JSONObject(json);
            JSONObject account = data.getJSONObject("user");
            String access = data.getString("accessToken");
            String refresh = data.getString("refreshToken");
            user = account;
            accessToken = access;
            refreshToken = refresh;
            fetchParcels(true);
        });
    }

    public void reload() {
        if (loading) return;
        if (user == null) {
            loadFromEnvironment();
            return;
        }
        loading = true;
        fetchParcels(true);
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
        send(Net.HttpMethods.GET, "/api/parcele", null, accessToken, (code, json) -> {
            if (code == 401 && allowRefresh) {
                refreshSession();
            } else if (code != 200) {
                fail("Pridobivanje parcel ni uspelo (HTTP " + code + ").", code == 401);
            } else {
                // Ohranimo celoten odgovor: geometrijo, analize, cropPlans in vsa ostala polja.
                setParcels(new JSONArray(json));
                loading = false;
                status = "Osvezeno ob " + LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"))
                    + "   Pridobljenih parcel: " + parcels.length();
                Gdx.app.log("Backend", status);
            }
        });
    }

    private void refreshSession() {
        send(Net.HttpMethods.POST, "/api/users/refresh",
            new JSONObject().put("refreshToken", refreshToken), null, (code, json) -> {
                if (code != 200) {
                    fail("Seja je potekla. Potrebna je ponovna prijava.", true);
                    return;
                }
                JSONObject data = new JSONObject(json);
                String access = data.getString("accessToken");
                String refresh = data.getString("refreshToken");
                accessToken = access;
                refreshToken = refresh;
                fetchParcels(false); // Po osvezitvi ponovimo zahtevo samo enkrat.
            });
    }

    private void send(String method, String path, JSONObject body, String token,
                      BiConsumer<Integer, String> onResponse) {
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
                    fail("Backend ni dosegljiv. Preveri naslov in zagon streznika.", false);
                });
            }

            @Override
            public void cancelled() {
                // Prejsnja seja ob odjavi ali menjavi uporabnika ni vec veljavna.
            }
        });
    }

    private void fail(String message, boolean clearSession) {
        if (clearSession) logout();
        loading = false;
        status = message;
        Gdx.app.log("Backend", message);
    }

    public void logout() {
        version++;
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
