package si.um.feri.kiberkmet.api;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;

import org.json.JSONObject;

/**
 * Žeton za obnovo prijave v ~/.kiberkmet/session.json, da se ob vsakem zagonu ni treba prijaviti.
 * Gesla ne shranjujemo. Žeton velja 7 dni in se ob vsaki uporabi zamenja.
 */
final class SavedSession {

    private static final String FILE = ".kiberkmet/session.json";

    private SavedSession() {
    }

    /** Žeton za ta strežnik ali null. Žetona drugega strežnika ne vrnemo, da ga ne pošljemo napačnemu. */
    static String load(String apiUrl) {
        FileHandle file = Gdx.files.external(FILE);
        if (!file.exists()) return null;
        try {
            JSONObject json = new JSONObject(file.readString("UTF-8"));
            return apiUrl.equals(json.optString("api")) ? json.optString("refreshToken", null) : null;
        } catch (RuntimeException e) {
            Gdx.app.error("Prijava", "Shranjene prijave ni bilo mogoče prebrati");
            return null;
        }
    }

    static void save(String apiUrl, String refreshToken) {
        try {
            JSONObject json = new JSONObject().put("api", apiUrl).put("refreshToken", refreshToken);
            Gdx.files.external(FILE).writeString(json.toString(), false, "UTF-8");
        } catch (RuntimeException e) {
            Gdx.app.error("Prijava", "Prijave ni bilo mogoče shraniti");
        }
    }

    static void delete() {
        Gdx.files.external(FILE).delete();
    }
}
