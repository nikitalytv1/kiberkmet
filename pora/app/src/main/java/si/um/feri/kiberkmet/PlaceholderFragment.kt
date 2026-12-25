package si.um.feri.kiberkmet

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.fragment.app.Fragment
import si.um.feri.kiberkmet.databinding.FragmentPlaceholderBinding

/** Zavihki, ki še niso narejeni. */
enum class PlannedTab(
    @param:StringRes val title: Int, @param:StringRes val text: Int, @param:DrawableRes val icon: Int
) {
    HOME(R.string.map_title, R.string.planned_map, R.drawable.ic_map),
    PHOTO(R.string.photo_title, R.string.planned_photo, R.drawable.ic_photo),
    EVENTS(R.string.tab_events, R.string.planned_events, R.drawable.ic_events),
    SIMULATION(R.string.tab_simulation, R.string.planned_simulation, R.drawable.ic_simulation)
}

/** Samo napove, kaj bo na zavihku. Ko bo narejen, ga v MainActivity.showTab zamenja pravi Fragment. */
class PlaceholderFragment : Fragment() {

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val binding = FragmentPlaceholderBinding.inflate(inflater, container, false)
        val tab = PlannedTab.valueOf(requireArguments().getString(TAB)!!)
        binding.icon.setImageResource(tab.icon)
        binding.title.setText(tab.title)
        binding.text.setText(tab.text)
        return binding.root
    }

    companion object {
        private const val TAB = "tab"

        fun create(tab: PlannedTab) = PlaceholderFragment().apply {
            arguments = Bundle().apply { putString(TAB, tab.name) }
        }
    }
}
