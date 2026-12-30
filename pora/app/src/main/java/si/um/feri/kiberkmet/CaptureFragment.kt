package si.um.feri.kiberkmet

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.POST_NOTIFICATIONS
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONException
import si.um.feri.kiberkmet.databinding.DialogLoginBinding
import si.um.feri.kiberkmet.databinding.FragmentCaptureBinding
import si.um.feri.kiberkmet.databinding.ItemSensorBinding
import java.io.IOException
import java.text.DateFormat
import java.util.Date

/** Zavihek Senzorji: za vsak vir podatkov stikalo, interval in zadnji rezultat. */
class CaptureFragment : Fragment() {

    private lateinit var settings: CaptureSettings
    private lateinit var uploadStatus: TextView
    private lateinit var rows: Map<DataSource, ItemSensorBinding>
    private var captureJob: Job? = null

    // Kaj je uporabnik želel, ko smo ga vprašali za lokacijo: vir in ali naj se zajem ponavlja
    private var pendingSource: DataSource? = null
    private var pendingRepeat = false

    private val requestPermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val source = pendingSource
        pendingSource = null
        when {
            source == null -> Unit
            !requireContext().hasLocation() -> rows.getValue(source).result.setText(R.string.capture_permission)
            pendingRepeat -> rows.getValue(source).enabled.isChecked = true
            else -> captureNow(source)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = CaptureSettings(requireContext())
        pendingSource = savedInstanceState?.getString(PENDING_SOURCE)?.let(DataSource::valueOf)
        pendingRepeat = savedInstanceState?.getBoolean(PENDING_REPEAT) ?: false
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val binding = FragmentCaptureBinding.inflate(inflater, container, false)
        rows = mapOf(
            DataSource.BATTERY to binding.battery,
            DataSource.LIGHT to binding.light,
            DataSource.VIBRATION to binding.vibration
        )
        rows.forEach { (source, row) -> setUpRow(source, row) }
        binding.loginButton.setOnClickListener { showLogin() }
        uploadStatus = binding.uploadStatus
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                UploadStatus.latest.collect { showUploadStatus(it) }
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                CaptureStore.latest.collect { results ->
                    results.forEach { (source, result) -> showResult(source, result) }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Če je bilo dovoljenje odvzeto, zajem ne more teči
        if (!requireContext().hasLocation()) rows.values.forEach { it.enabled.isChecked = false }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(PENDING_SOURCE, pendingSource?.name)
        outState.putBoolean(PENDING_REPEAT, pendingRepeat)
    }

    private fun showUploadStatus(status: Int?) {
        val loggedIn = ServerSession(requireContext()).loggedIn
        uploadStatus.setText(status ?: if (loggedIn) R.string.upload_ready else R.string.upload_logged_out)
    }

    private fun showLogin() {
        val session = ServerSession(requireContext())
        val form = DialogLoginBinding.inflate(layoutInflater)
        form.server.setText(session.server)
        form.broker.setText(session.broker)
        form.brokerPassword.setText(session.brokerPassword)
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.login)
            .setView(form.root)
            .setNegativeButton(R.string.login_cancel, null)
            .setPositiveButton(R.string.login) { _, _ ->
                val server = form.server.text.toString().trim()
                val email = form.email.text.toString().trim()
                val password = form.password.text.toString()
                val broker = form.broker.text.toString().trim()
                val brokerPassword = form.brokerPassword.text.toString()
                viewLifecycleOwner.lifecycleScope.launch {
                    val status = try {
                        session.login(server, email, password, broker, brokerPassword)
                        R.string.upload_ready
                    } catch (e: BrokerException) {
                        R.string.login_broker_failed
                    } catch (e: IOException) {
                        R.string.login_failed
                    } catch (e: JSONException) {
                        R.string.login_failed
                    } catch (e: IllegalArgumentException) {
                        R.string.login_failed // naslov strežnika ni veljaven URL
                    }
                    UploadStatus.latest.value = status
                    showUploadStatus(status)
                }
            }
            .show()
    }

    private fun setUpRow(source: DataSource, row: ItemSensorBinding) {
        val setting = settings[source]
        row.title.setText(source.title)
        row.enabled.contentDescription = getString(source.title) // za bralnik zaslona
        row.amount.setText(setting.amount)
        row.unit.setSelection(setting.unit.ordinal)
        row.enabled.isChecked = setting.enabled
        setIntervalEditable(row, !setting.enabled)

        row.enabled.setOnCheckedChangeListener { _, checked -> onToggle(source, row, checked) }
        row.captureNow.setOnClickListener {
            if (requireContext().hasLocation()) captureNow(source) else askForLocation(source, repeat = false)
        }
    }

    private fun onToggle(source: DataSource, row: ItemSensorBinding, checked: Boolean) {
        if (checked == settings[source].enabled) return // stikalo smo le vrnili na shranjeno stanje
        val setting = readRow(row, enabled = checked)
        if (checked && setting.intervalMillis == null) {
            row.amount.error = getString(R.string.interval_invalid)
            row.enabled.isChecked = false
            return
        }
        if (checked && !requireContext().hasLocation()) {
            row.enabled.isChecked = false
            askForLocation(source, repeat = true)
            return
        }
        row.amount.error = null
        settings[source] = setting
        setIntervalEditable(row, !checked)
        CaptureService.sync(requireContext())
    }

    private fun readRow(row: ItemSensorBinding, enabled: Boolean) = CaptureSetting(
        enabled, row.amount.text.toString().trim(), IntervalUnit.entries[row.unit.selectedItemPosition]
    )

    private fun setIntervalEditable(row: ItemSensorBinding, editable: Boolean) {
        row.amount.isEnabled = editable
        row.unit.isEnabled = editable
    }

    private fun askForLocation(source: DataSource, repeat: Boolean) {
        pendingSource = source
        pendingRepeat = repeat
        var permissions = arrayOf(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION)
        // Zajem deluje tudi brez tega dovoljenja, le obvestilo o njem ni vidno
        if (repeat && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) permissions += POST_NOTIFICATIONS
        requestPermissions.launch(permissions)
    }

    private fun captureNow(source: DataSource) {
        val context = requireContext()
        captureJob = viewLifecycleOwner.lifecycleScope.launch {
            rows.values.forEach { it.captureNow.isEnabled = false }
            rows.getValue(source).result.setText(R.string.capture_measure)
            try {
                context.publishAndSend(source, context.capture(source))
            } finally {
                if (view != null) { // ob preklicu zaradi menjave zavihka pogleda ni več
                    rows.values.forEach { it.captureNow.isEnabled = true }
                    showResult(source, CaptureStore.latest.value[source])
                }
            }
        }
    }

    private fun showResult(source: DataSource, result: CaptureResult?) {
        rows.getValue(source).result.text = when (result) {
            null -> getString(R.string.capture_none)
            is CaptureResult.Failure -> getString(result.reason)
            is CaptureResult.Success -> {
                val data = result.data
                val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM)
                getString(
                    R.string.capture_result, getString(source.format, data.value),
                    time.format(Date(data.timestampMillis)), data.latitude, data.longitude
                )
            }
        }
    }

    override fun onStop() {
        captureJob?.cancel() // samo ročni zajem; ponavljajoči teče naprej v CaptureService
        // Vpisan, a še ne vklopljen interval naj preživi vrtenje zaslona in izhod
        rows.forEach { (source, row) ->
            val setting = readRow(row, enabled = false)
            if (!settings[source].enabled && setting.intervalMillis != null) settings[source] = setting
        }
        super.onStop()
    }

    private companion object {
        const val PENDING_SOURCE = "pendingSource"
        const val PENDING_REPEAT = "pendingRepeat"
    }
}
