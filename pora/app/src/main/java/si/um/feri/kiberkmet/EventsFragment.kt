package si.um.feri.kiberkmet

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.text.format.DateFormat.is24HourFormat
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.json.JSONException
import si.um.feri.kiberkmet.databinding.FragmentEventsBinding
import java.io.IOException
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

/** Zavihek Dogodki: obrazec za objavo in seznam objavljenih dogodkov s filtrom po temi. */
class EventsFragment : Fragment() {

    private var binding: FragmentEventsBinding? = null
    private var events = emptyList<Event>()

    /** Čas, ki ga je izbral uporabnik; null pomeni »zdaj«. */
    private var chosenTime: Long? = null

    private val requestLocation = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (requireContext().hasLocation()) publish() else binding?.status?.setText(R.string.event_permission)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        chosenTime = savedInstanceState?.getLong(TIME)?.takeIf { it > 0 }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        chosenTime?.let { outState.putLong(TIME, it) }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val views = FragmentEventsBinding.inflate(inflater, container, false)
        binding = views
        val topics = EventTopic.entries.map { getString(it.title) }
        views.topic.adapter = spinnerAdapter(topics)
        views.filter.adapter = spinnerAdapter(listOf(getString(R.string.filter_all)) + topics)
        views.filter.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) = showEvents()
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
        views.time.setOnClickListener { chooseTime() }
        val auto = AutoPublish(requireContext())
        views.autoPublish.isChecked = auto.enabled
        views.autoPublish.setOnCheckedChangeListener { _, checked -> auto.enabled = checked }
        views.publish.setOnClickListener {
            if (requireContext().hasLocation()) publish()
            else requestLocation.launch(arrayOf(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION))
        }
        return views.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        showTime()
        load()
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }

    private fun spinnerAdapter(items: List<String>) =
        ArrayAdapter(requireContext(), android.R.layout.simple_spinner_item, items)
            .apply { setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }

    private fun formatTime(millis: Long) =
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(millis))

    private fun showTime() {
        binding?.time?.text = getString(R.string.event_time, chosenTime?.let(::formatTime) ?: getString(R.string.event_now))
    }

    private fun chooseTime() {
        val context = requireContext()
        val calendar = Calendar.getInstance().apply { chosenTime?.let { timeInMillis = it } }
        DatePickerDialog(context, { _, year, month, day ->
            calendar.set(year, month, day)
            TimePickerDialog(context, { _, hour, minute ->
                calendar.set(Calendar.HOUR_OF_DAY, hour)
                calendar.set(Calendar.MINUTE, minute)
                // dogodek se je že zgodil, zato ne sme biti v prihodnosti
                chosenTime = calendar.timeInMillis.coerceAtMost(System.currentTimeMillis())
                showTime()
            }, calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), is24HourFormat(context)).show()
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH))
            .apply { datePicker.maxDate = System.currentTimeMillis() }
            .show()
    }

    private fun publish() {
        val views = binding ?: return
        val context = requireContext()
        val topic = EventTopic.entries[views.topic.selectedItemPosition]
        val description = views.description.text.toString().trim()
        views.publish.isEnabled = false
        views.status.setText(R.string.event_locating)
        viewLifecycleOwner.lifecycleScope.launch {
            val location = context.captureData(Unit)
            val message = if (location == null) {
                R.string.capture_failed
            } else {
                val event = Event(
                    topic, description, chosenTime ?: location.timestampMillis,
                    location.latitude, location.longitude
                )
                request {
                    ServerSession(context).send(eventMessage(event))
                    // Prek MQTT ga zaledje shrani malo kasneje, zato ga dodamo sami
                    events = (events + event).sortedByDescending { it.timestampMillis }
                    showEvents()
                    views.description.text.clear()
                    chosenTime = null
                    showTime()
                } ?: R.string.event_published
            }
            views.publish.isEnabled = true
            views.status.setText(message)
        }
    }

    private fun load() {
        val context = requireContext()
        viewLifecycleOwner.lifecycleScope.launch {
            val error = request { events = ServerSession(context).authorized { api, token -> api.events(token) } }
            if (error != null) binding?.status?.setText(error)
            showEvents()
        }
    }

    /** Izvede klic na strežnik in vrne besedilo napake ali null, če je uspel. */
    private suspend fun request(block: suspend () -> Unit): Int? = try {
        block()
        null
    } catch (e: ApiException) {
        if (e.code == 401) R.string.event_logged_out else R.string.event_failed
    } catch (e: IOException) {
        R.string.event_failed
    } catch (e: JSONException) {
        R.string.event_failed
    }

    private fun showEvents() {
        val views = binding ?: return
        val topic = EventTopic.entries.getOrNull(views.filter.selectedItemPosition - 1) // 0 so vse teme
        val shown = events.filter { topic == null || it.topic == topic }
        views.list.removeAllViews()
        for (event in shown) {
            val item = layoutInflater.inflate(R.layout.item_event, views.list, false) as TextView
            item.text = listOf(
                "${getString(event.topic.title)} · ${formatTime(event.timestampMillis)}",
                event.description,
                getString(R.string.event_location, event.latitude, event.longitude)
            ).filter { it.isNotEmpty() }.joinToString("\n")
            views.list.addView(item)
        }
        views.empty.visibility = if (shown.isEmpty()) View.VISIBLE else View.GONE
    }

    private companion object {
        const val TIME = "time"
    }
}
