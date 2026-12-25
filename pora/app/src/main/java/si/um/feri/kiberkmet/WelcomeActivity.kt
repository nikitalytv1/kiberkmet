package si.um.feri.kiberkmet

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import si.um.feri.kiberkmet.databinding.ActivityWelcomeBinding

/** Začetni zaslon: rastlina enkrat zraste, gumb odpre glavni zaslon. */
class WelcomeActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showEdgeToEdge()
        val binding = ActivityWelcomeBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.startButton.setOnClickListener {
            startActivity(Intent(this, MainActivity::class.java))
            finish() // gumb nazaj z glavnega zaslona zapre aplikacijo
        }

        // Ob vrtenju zaslona LottieAnimationView sam obnovi napredek
        if (savedInstanceState == null) binding.plantAnimation.playAnimation()
    }
}
