package si.um.feri.kiberkmet

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import si.um.feri.kiberkmet.databinding.ActivityMainBinding

/** Pozdravni zaslon: rastlina enkrat zraste in nato miruje. */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Ob vrtenju zaslona LottieAnimationView sam obnovi napredek
        if (savedInstanceState == null) {
            binding.plantAnimation.playAnimation()
        }
    }
}
