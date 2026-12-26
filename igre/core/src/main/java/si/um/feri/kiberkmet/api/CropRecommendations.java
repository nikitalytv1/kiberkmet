package si.um.feri.kiberkmet.api;

import com.badlogic.gdx.Gdx;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.*;

import static si.um.feri.kiberkmet.api.ParcelConditions.mean;

/** Razponi iz frontend/src/data/crops.ts, ocenjevanje kot v ParcelaView brez napovedi. */
public final class CropRecommendations {
    private static final JSONArray crops = new JSONArray(Gdx.files.internal("crops.json").readString("UTF-8"));

    private static int score(double value, JSONArray range) {
        if (!Double.isFinite(value)) return 72;
        double min = range.getDouble(0), max = range.getDouble(1);
        if (value >= min && value <= max) return 100;
        double distance = Math.max(min - value, value - max);
        return (int) Math.max(45, Math.min(79, Math.round(100 - distance * 55 / ((max - min) * .75))));
    }

    public static List<String> forParcel(JSONObject data) {
        JSONObject analysis = data.optJSONObject("analysis");
        if (analysis == null) return Collections.emptyList();
        JSONObject chemical = analysis.optJSONObject("chemicalProperties");
        double ph = mean(chemical, "phh2o") / 10;
        double clay = mean(analysis.optJSONObject("physicalSoil"), "clay") / 10;
        double nitrogen = mean(chemical, "nitrogen") / 100;
        if (!Double.isFinite(ph) && !Double.isFinite(clay) && !Double.isFinite(nitrogen))
            return Collections.emptyList();

        Map<String, Integer> scores = new LinkedHashMap<>();
        for (int i = 0; i < crops.length(); i++) {
            JSONObject c = crops.getJSONObject(i);
            JSONArray uses = c.getJSONArray("uses");
            for (int j = 0; j < uses.length(); j++) {
                if (!uses.getString(j).equals(data.optString("typeOfUse"))) continue;
                int total = score(ph, c.getJSONArray("ph")) + score(clay, c.getJSONArray("clay"))
                    + score(nitrogen, c.getJSONArray("nitrogen")) + 72;
                scores.put(c.getString("name"), Math.round(total / 4f));
                break;
            }
        }
        List<String> names = new ArrayList<>(scores.keySet());
        names.sort((a, b) -> Integer.compare(scores.get(b), scores.get(a)));
        return names.subList(0, Math.min(5, names.size()));
    }
}
