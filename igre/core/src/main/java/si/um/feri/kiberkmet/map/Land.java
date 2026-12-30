package si.um.feri.kiberkmet.map;

import com.badlogic.gdx.math.Vector2;

/** Zemljišče uporabnika: parcela s strežnika ali zemlja, ki na prenos na strežnik še čaka. */
public interface Land {
    String name();

    /** Točka znotraj zemljišča (za napis in teleport traktorja). */
    Vector2 center();

    /** Oglišča roba v pikslih zemljevida (x, y, x, y ...). */
    float[] ring();
}
