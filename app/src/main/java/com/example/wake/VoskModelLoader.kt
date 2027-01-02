package com.example.wake

import android.content.Context
import android.content.res.AssetManager
import com.example.data.JarvisConstants
import okhttp3.OkHttpClient
import okhttp3.Request
import org.vosk.Model
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * Loads the Vosk offline wake-word model from bundled assets OR from a one-tap downloaded
 * copy in filesDir (with zip-slip protection), so the app works smoothly even without the
 * 67 MB assets folder bundled inside the APK.
 */
object VoskModelLoader {

    private const val ASSET_MODEL_DIR = "model-en-us"
    private const val DEST_MODEL_DIR = "vosk-model-en-us"
    private const val MARKER_FILE = ".unpacked_v1"

    @Volatile
    private var cachedModel: Model? = null

    fun isModelAvailable(context: Context): Boolean {
        val appContext = context.applicationContext
        val destDir = File(appContext.filesDir, DEST_MODEL_DIR)
        if (File(destDir, MARKER_FILE).exists() && File(destDir, "conf").exists()) {
            return true
        }
        return hasBundledAssetModel(appContext.assets)
    }

    fun hasBundledAssetModel(assets: AssetManager): Boolean {
        return runCatching {
            val entries = assets.list(ASSET_MODEL_DIR)
            !entries.isNullOrEmpty()
        }.getOrDefault(false)
    }

    fun loadOrGet(context: Context): Model {
        cachedModel?.let { return it }
        synchronized(this) {
            cachedModel?.let { return it }
            val appContext = context.applicationContext
            val destDir = File(appContext.filesDir, DEST_MODEL_DIR)
            val marker = File(destDir, MARKER_FILE)

            if (!marker.exists()) {
                if (!hasBundledAssetModel(appContext.assets)) {
                    throw IOException("Wake word model not downloaded yet")
                }
                if (destDir.exists()) {
                    destDir.deleteRecursively()
                }
                copyAssetDir(appContext.assets, ASSET_MODEL_DIR, destDir)
                marker.createNewFile()
            }

            val model = Model(destDir.absolutePath)
            cachedModel = model
            return model
        }
    }

    /**
     * Downloads and extracts the official Vosk small-en-us model (~40 MB) into filesDir.
     */
    @Throws(IOException::class)
    fun downloadModel(context: Context, onProgress: (Float) -> Unit) {
        val appContext = context.applicationContext
        val tmpZip = File(appContext.cacheDir, "vosk_model_dl.zip")
        val tmpExtractDir = File(appContext.filesDir, "${DEST_MODEL_DIR}_tmp")
        val destDir = File(appContext.filesDir, DEST_MODEL_DIR)

        try {
            if (tmpZip.exists()) tmpZip.delete()
            if (tmpExtractDir.exists()) tmpExtractDir.deleteRecursively()
            tmpExtractDir.mkdirs()

            val client = OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(120, TimeUnit.SECONDS)
                .build()

            val request = Request.Builder()
                .url(JarvisConstants.VOSK_MODEL_ZIP_URL)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Download failed (HTTP ${response.code})")
                }
                val body = response.body ?: throw IOException("Empty download response")
                val totalBytes = body.contentLength()
                var downloaded = 0L

                body.byteStream().use { input ->
                    tmpZip.outputStream().use { output ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                onProgress((downloaded.toFloat() / totalBytes).coerceIn(0f, 0.9f))
                            }
                        }
                    }
                }
            }

            onProgress(0.92f)
            val canonicalExtract = tmpExtractDir.canonicalFile
            ZipInputStream(tmpZip.inputStream().buffered()).use { zis ->
                val buf = ByteArray(16 * 1024)
                var entry = zis.nextEntry
                while (entry != null) {
                    val outFile = File(tmpExtractDir, entry.name)
                    // Zip-slip protection
                    val canonicalOut = outFile.canonicalFile
                    if (!canonicalOut.path.startsWith(canonicalExtract.path + File.separator)) {
                        throw IOException("Blocked unsafe zip entry")
                    }
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        outFile.outputStream().use { fos ->
                            while (true) {
                                val read = zis.read(buf)
                                if (read <= 0) break
                                fos.write(buf, 0, read)
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            // Locate unpacked root folder (zip wraps files in vosk-model-small-en-us-0.15/)
            val nestedRoot = tmpExtractDir.listFiles()?.firstOrNull {
                it.isDirectory && File(it, "conf").exists()
            } ?: tmpExtractDir

            synchronized(this) {
                cachedModel?.close()
                cachedModel = null
                if (destDir.exists()) destDir.deleteRecursively()
                if (!nestedRoot.renameTo(destDir)) {
                    nestedRoot.copyRecursively(destDir, overwrite = true)
                }
                File(destDir, MARKER_FILE).createNewFile()
            }
            onProgress(1f)
        } finally {
            tmpZip.delete()
            if (tmpExtractDir.exists()) tmpExtractDir.deleteRecursively()
        }
    }

    fun deleteModel(context: Context) {
        synchronized(this) {
            cachedModel?.close()
            cachedModel = null
            val destDir = File(context.applicationContext.filesDir, DEST_MODEL_DIR)
            if (destDir.exists()) destDir.deleteRecursively()
        }
    }

    @Throws(IOException::class)
    private fun copyAssetDir(assets: AssetManager, assetPath: String, destDir: File) {
        val entries = assets.list(assetPath) ?: return
        if (entries.isEmpty()) {
            destDir.parentFile?.mkdirs()
            assets.open(assetPath).use { input ->
                destDir.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            return
        }

        if (!destDir.exists()) {
            destDir.mkdirs()
        }
        for (name in entries) {
            val childAsset = "$assetPath/$name"
            val childDest = File(destDir, name)
            copyAssetDir(assets, childAsset, childDest)
        }
    }
}
