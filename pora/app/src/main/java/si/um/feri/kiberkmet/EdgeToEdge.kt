package si.um.feri.kiberkmet

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge

/** Aplikacija je vedno svetla, zato so ikone v vrsticah sistema temne tudi v temnem načinu telefona. */
fun ComponentActivity.showEdgeToEdge() {
    val light = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
    enableEdgeToEdge(statusBarStyle = light, navigationBarStyle = light)
}
