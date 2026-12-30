package si.um.feri.kiberkmet.map;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;

/** Stanje parcele: najprej nevarno vreme, sicer primernost pridelka. */
public enum ParcelState {
    GOOD("Primerno", "2E9E5B"),
    MEDIUM("Srednje primerno", "D99500"),
    POOR("Manj primerno", "D64545"),
    RAIN("Dež", "2F80ED"),
    FROST("Zmrzal ali sneg", "3FB8D9"),
    HEAT("Vročina", "F2641C"),
    UNKNOWN("Ni podatkov", "8290A2");

    public final String label;
    public final Color color;

    ParcelState(String label, String color) {
        this.label = label;
        this.color = Color.valueOf(color);
    }

    /**
     * @param weather     RAIN, FROST, HEAT ali null, kadar vreme ni posebno
     * @param suitability ocena pridelka v odstotkih ali null brez analize tal
     */
    public static ParcelState of(ParcelState weather, Integer suitability) {
        if (weather != null) return weather;
        if (suitability == null) return UNKNOWN;
        return suitability >= 85 ? GOOD : suitability >= 70 ? MEDIUM : POOR;
    }

    /** Bela ikona v barvnem krogu; u je velikost enega piksla zaslona. */
    void draw(ShapeRenderer shapes, float x, float y, float u) {
        shapes.setColor(Color.WHITE);
        shapes.circle(x, y, 12f * u, 24);
        shapes.setColor(color);
        shapes.circle(x, y, 10f * u, 24);
        shapes.setColor(Color.WHITE);
        switch (this) {
            case GOOD: // kljukica
                shapes.rectLine(x - 5 * u, y, x - 1 * u, y - 4 * u, 2.5f * u);
                shapes.rectLine(x - 1 * u, y - 4 * u, x + 5 * u, y + 4 * u, 2.5f * u);
                break;
            case MEDIUM: // črtica
                shapes.rectLine(x - 5 * u, y, x + 5 * u, y, 3f * u);
                break;
            case POOR: // križec
                shapes.rectLine(x - 4 * u, y - 4 * u, x + 4 * u, y + 4 * u, 2.5f * u);
                shapes.rectLine(x - 4 * u, y + 4 * u, x + 4 * u, y - 4 * u, 2.5f * u);
                break;
            case RAIN: // kaplja
                shapes.circle(x, y - 2 * u, 4f * u, 16);
                shapes.triangle(x - 3.7f * u, y - 0.5f * u, x + 3.7f * u, y - 0.5f * u, x, y + 7 * u);
                break;
            case FROST: // snežinka
                for (int angle = 0; angle < 180; angle += 60) {
                    float dx = (float) Math.cos(Math.toRadians(angle)) * 7 * u;
                    float dy = (float) Math.sin(Math.toRadians(angle)) * 7 * u;
                    shapes.rectLine(x - dx, y - dy, x + dx, y + dy, 1.8f * u);
                }
                break;
            case HEAT: // sonce
                shapes.circle(x, y, 3.5f * u, 16);
                for (int angle = 0; angle < 360; angle += 45) {
                    float cos = (float) Math.cos(Math.toRadians(angle)), sin = (float) Math.sin(Math.toRadians(angle));
                    shapes.rectLine(x + cos * 5 * u, y + sin * 5 * u, x + cos * 8 * u, y + sin * 8 * u, 1.5f * u);
                }
                break;
            default: // pika
                shapes.circle(x, y, 2.5f * u, 12);
        }
    }
}
