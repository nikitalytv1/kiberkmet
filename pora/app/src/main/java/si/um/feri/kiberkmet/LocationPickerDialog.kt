package si.um.feri.kiberkmet

import android.annotation.SuppressLint
import android.app.Dialog
import android.os.Bundle
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import si.um.feri.kiberkmet.databinding.DialogLocationPickerBinding
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import org.json.JSONArray

class LocationPickerDialog : DialogFragment() {
    private var map: WebView? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = Dialog(requireContext())
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val ui = DialogLocationPickerBinding.inflate(dialog.layoutInflater)
        dialog.setContentView(ui.root)
        val web = ui.mapView
        map = web
        web.settings.javaScriptEnabled = true
        web.settings.userAgentString += " Kiberkmet-PORA/1.0"
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
        }
        val point = arguments
        val query = if (point == null) "" else "?lat=${point.getDouble("lat")}&lon=${point.getDouble("lon")}"
        web.loadUrl("file:///android_asset/location/map.html$query")
        ui.cancel.setOnClickListener { dismiss() }
        ui.confirm.setOnClickListener {
                web.evaluateJavascript("typeof selected === 'undefined' ? null : selected") { result ->
                    if (!isAdded || !dialog.isShowing) return@evaluateJavascript
                    if (result == null || result == "null") {
                        Toast.makeText(requireContext(), R.string.sim_tap_map, Toast.LENGTH_SHORT).show()
                    } else {
                        val coordinates = JSONArray(result)
                        parentFragmentManager.setFragmentResult(RESULT, bundleOf(
                            "lat" to coordinates.getDouble(0), "lon" to coordinates.getDouble(1)
                        ))
                        dismiss()
                    }
                }
        }
        return dialog
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.MATCH_PARENT)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        map?.destroy()
        map = null
    }

    companion object {
        const val RESULT = "simulation_location"
    }
}
