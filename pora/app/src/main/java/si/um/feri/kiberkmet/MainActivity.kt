package si.um.feri.kiberkmet

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import si.um.feri.kiberkmet.databinding.ActivityMainBinding

/** Okvir aplikacije z zavihki; vsebina vsakega zavihka je svoj Fragment. */
class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showEdgeToEdge()
        val binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.tabs.setOnItemSelectedListener { item ->
            showTab(item.itemId)
            true
        }
        binding.tabs.setOnItemReselectedListener { } // že odprtega zavihka ne odpremo znova
        // Ob vrtenju zaslona Android sam obnovi odprti zavihek
        if (savedInstanceState == null) binding.tabs.selectedItemId = R.id.tab_home
    }

    override fun onStart() {
        super.onStart()
        if (hasLocation()) CaptureService.sync(this) // nadaljuje zajem, če je Android vmes ukinil aplikacijo
    }

    private fun showTab(itemId: Int) {
        val fragment: Fragment = when (itemId) {
            R.id.tab_photo -> PlaceholderFragment.create(PlannedTab.PHOTO)
            R.id.tab_events -> PlaceholderFragment.create(PlannedTab.EVENTS)
            R.id.tab_simulation -> PlaceholderFragment.create(PlannedTab.SIMULATION)
            R.id.tab_sensors -> CaptureFragment()
            else -> PlaceholderFragment.create(PlannedTab.HOME) // tukaj bo zemljevid
        }
        supportFragmentManager.beginTransaction().replace(R.id.content, fragment).commit()
    }
}
