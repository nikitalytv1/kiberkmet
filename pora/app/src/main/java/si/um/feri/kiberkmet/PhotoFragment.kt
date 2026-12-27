package si.um.feri.kiberkmet

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.content.ActivityNotFoundException
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import si.um.feri.kiberkmet.databinding.FragmentPhotoBinding
import java.text.DateFormat
import java.util.Date

/** Zavihek Foto: fotografija s sistemsko kamero, zraven čas in lokacija. */
class PhotoFragment : Fragment() {

    private lateinit var store: PhotoStore
    private var binding: FragmentPhotoBinding? = null

    // Sistemska aplikacija za kamero ne potrebuje našega dovoljenja za kamero
    private val takePicture = registerForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken && store.keepDraft()) locate()
    }

    private val requestLocation = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { openCamera() } // fotografiramo tudi, če lokacije ni dovolil

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = PhotoStore(requireContext())
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val views = FragmentPhotoBinding.inflate(inflater, container, false)
        binding = views
        views.takePhoto.setOnClickListener {
            if (requireContext().hasLocation()) openCamera()
            else requestLocation.launch(arrayOf(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION))
        }
        return views.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        showPhoto()
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }

    private fun openCamera() {
        val context = requireContext()
        store.draft.delete()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", store.draft)
        try {
            takePicture.launch(uri)
        } catch (e: ActivityNotFoundException) {
            binding?.info?.setText(R.string.photo_no_camera)
        }
    }

    /** Novi fotografiji določi čas in lokacijo. */
    private fun locate() {
        val context = requireContext().applicationContext
        showPhoto(R.string.photo_locating)
        lifecycleScope.launch {
            store.data = context.captureData(store.latest)
            showPhoto()
        }
    }

    private fun showPhoto(message: Int? = null) {
        val views = binding ?: return
        if (!store.latest.exists()) {
            views.info.setText(R.string.photo_none)
            return
        }
        val data = store.data
        views.info.text = when {
            message != null -> getString(message)
            data == null -> getString(R.string.photo_no_location)
            else -> getString(
                R.string.photo_info,
                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(data.timestampMillis)),
                data.latitude, data.longitude
            )
        }
        viewLifecycleOwner.lifecycleScope.launch {
            val bitmap = withContext(Dispatchers.IO) { loadPhoto(store.latest) }
            binding?.photo?.setImageBitmap(bitmap)
        }
    }
}
