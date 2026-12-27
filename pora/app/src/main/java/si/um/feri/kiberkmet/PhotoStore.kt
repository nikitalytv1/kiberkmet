package si.um.feri.kiberkmet

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import androidx.core.content.edit
import java.io.File

/** Zadnja fotografija: datoteka ter čas in lokacija posnetka. */
class PhotoStore(context: Context) {
    private val folder = File(context.filesDir, "photos").apply { mkdirs() }
    private val preferences = context.getSharedPreferences("photo", Context.MODE_PRIVATE)

    /** Sem piše kamera. Šele uspešen posnetek zamenja prejšnjo fotografijo. */
    val draft = File(folder, "nova.jpg")
    val latest = File(folder, "zadnja.jpg")

    fun keepDraft(): Boolean {
        if (draft.length() == 0L || !draft.renameTo(latest)) return false
        preferences.edit { clear() }
        return true
    }

    /** Čas in lokacija zadnje fotografije ali null, če lokacije ni bilo mogoče določiti. */
    var data: CapturedData<File>?
        get() {
            val time = preferences.getLong("time", 0)
            if (time == 0L) return null
            val latitude = Double.fromBits(preferences.getLong("latitude", 0))
            val longitude = Double.fromBits(preferences.getLong("longitude", 0))
            return CapturedData(latest, time, latitude, longitude)
        }
        set(value) = preferences.edit {
            if (value == null) {
                clear()
            } else {
                putLong("time", value.timestampMillis)
                putLong("latitude", value.latitude.toRawBits())
                putLong("longitude", value.longitude.toRawBits())
            }
        }
}

/** Pomanjšana slika (daljša stranica približno [size] slikovnih pik), obrnjena tako, kot je bila posneta. */
fun loadPhoto(file: File, size: Int = 1280): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    val options = BitmapFactory.Options().apply {
        inSampleSize = maxOf(1, maxOf(bounds.outWidth, bounds.outHeight) / size)
    }
    val bitmap = BitmapFactory.decodeFile(file.path, options) ?: return null
    val degrees = when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> return bitmap
    }
    val matrix = Matrix().apply { postRotate(degrees) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}
