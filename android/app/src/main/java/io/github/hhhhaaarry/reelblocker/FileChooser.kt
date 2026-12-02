package io.github.hhhhaaarry.reelblocker

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.webkit.ValueCallback
import android.webkit.WebChromeClient.FileChooserParams
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import java.io.File

/**
 * Selector de archivos para los <input type="file"> de Instagram (R7): galería, foto o
 * vídeo con la cámara.
 *
 * La cámara se abre con la app de cámara del sistema (ACTION_IMAGE_CAPTURE /
 * ACTION_VIDEO_CAPTURE). Así la app no necesita el permiso CAMERA ni permisos de
 * almacenamiento: la galería usa el selector del sistema.
 *
 * Debe crearse al construir la Activity (antes de onStart) porque registra un
 * ActivityResultLauncher.
 */
class FileChooser(private val activity: ComponentActivity) {

    private enum class Source(val labelRes: Int) {
        GALLERY(R.string.file_chooser_gallery),
        PHOTO(R.string.file_chooser_photo),
        VIDEO(R.string.file_chooser_video),
    }

    // Instagram's callback for the input currently waiting for files. It must receive
    // exactly one value (files or null), otherwise the input stops responding.
    private var pendingCallback: ValueCallback<Array<Uri>>? = null
    private var cameraFile: File? = null

    private val cameraDir: File get() = File(activity.cacheDir, "camera")

    private val launcher = activity.registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result -> deliverResult(result.resultCode, result.data) }

    fun show(callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
        deliver(null) // Cancela una petición anterior que se hubiera quedado sin responder.
        pendingCallback = callback

        val sources = availableSources(params)
        AlertDialog.Builder(activity)
            .setTitle(R.string.file_chooser_title)
            .setItems(sources.map { activity.getString(it.labelRes) }.toTypedArray()) { _, which ->
                launch(sources[which], params)
            }
            .setOnCancelListener { deliver(null) }
            .show()
        return true
    }

    /**
     * Borra las fotos y vídeos temporales de la cámara (N2: no guardar contenido del
     * usuario). Se llama al arrancar la app en frío, nunca durante una subida: Instagram
     * puede leer el archivo justo al publicar.
     */
    fun clearCapturedFiles() {
        cameraDir.listFiles()?.forEach { it.delete() }
    }

    private fun availableSources(params: FileChooserParams): List<Source> {
        // Sin tipos aceptados (o "*/*") se ofrece todo; si no, solo lo que el input acepta.
        val types = params.acceptTypes.orEmpty().map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val acceptsAll = types.isEmpty() || types.any { it == "*/*" }
        val acceptsImages = acceptsAll || types.any { it.startsWith("image/") || it in IMAGE_EXTENSIONS }
        val acceptsVideos = acceptsAll || types.any { it.startsWith("video/") || it in VIDEO_EXTENSIONS }
        return buildList {
            add(Source.GALLERY)
            if (acceptsImages) add(Source.PHOTO)
            if (acceptsVideos) add(Source.VIDEO)
        }
    }

    private fun launch(source: Source, params: FileChooserParams) {
        val intent = when (source) {
            Source.GALLERY -> params.createIntent()
            Source.PHOTO -> cameraIntent(MediaStore.ACTION_IMAGE_CAPTURE, ".jpg")
            Source.VIDEO -> cameraIntent(MediaStore.ACTION_VIDEO_CAPTURE, ".mp4")
        }
        try {
            launcher.launch(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(activity, R.string.file_chooser_no_app, Toast.LENGTH_LONG).show()
            deliver(null)
        }
    }

    private fun cameraIntent(action: String, extension: String): Intent {
        cameraDir.mkdirs()
        val file = File.createTempFile("capture_", extension, cameraDir)
        cameraFile = file
        val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", file)
        // Launched directly (not through a chooser), Android passes EXTRA_OUTPUT to the
        // camera app together with these grants, so it can write into our cache file.
        return Intent(action)
            .putExtra(MediaStore.EXTRA_OUTPUT, uri)
            .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    private fun deliverResult(resultCode: Int, data: Intent?) {
        val captured = cameraFile
        cameraFile = null
        val uris: Array<Uri>? = when {
            resultCode != Activity.RESULT_OK -> null
            // La cámara escribe en nuestro archivo y no devuelve datos útiles: si el archivo
            // tiene contenido, esa es la foto o el vídeo.
            captured != null -> if (captured.length() > 0) {
                arrayOf(FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", captured))
            } else {
                null
            }
            else -> FileChooserParams.parseResult(resultCode, data)
        }
        // A cancelled or empty capture leaves an empty temp file behind: drop it now.
        if (captured != null && uris == null) captured.delete()
        deliver(uris)
    }

    private fun deliver(uris: Array<Uri>?) {
        val callback = pendingCallback ?: return
        pendingCallback = null
        callback.onReceiveValue(uris)
    }

    private companion object {
        val IMAGE_EXTENSIONS = setOf(".jpg", ".jpeg", ".png", ".heic", ".heif", ".webp", ".gif")
        val VIDEO_EXTENSIONS = setOf(".mp4", ".mov", ".m4v", ".webm", ".3gp")
    }
}
