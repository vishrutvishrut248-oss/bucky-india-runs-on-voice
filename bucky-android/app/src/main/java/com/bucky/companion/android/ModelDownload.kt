package com.bucky.companion.android

import android.content.Context
import com.bucky.companion.data.AppLog
import com.bucky.companion.wake.Sha256
import com.bucky.companion.wake.Unzip
import com.bucky.companion.wake.WakeModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Downloads the wake-word model once (44 MB), checks it is the file it should be, unpacks it into the app's private storage and removes the download. */
object ModelDownload {
    suspend fun run(context: Context, onProgress: (Float) -> Unit): Result<Unit> = withContext(Dispatchers.IO) {
        val files = context.filesDir
        val zip = File(context.cacheDir, "${WakeModel.NAME}.zip")
        try {
            if (WakeModel.installed(files)) return@withContext Result.success(Unit)
            val client = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
            client.newCall(Request.Builder().url(WakeModel.URL).build()).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("the model server said ${resp.code}")
                val body = resp.body ?: throw IOException("empty answer")
                val total = body.contentLength().takeIf { it > 0 } ?: WakeModel.BYTES
                zip.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    body.byteStream().use { input ->
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n); done += n
                            onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            }
            val sha = Sha256.of(zip)
            if (sha != WakeModel.SHA256) throw IOException("the download is not the model that was expected (checksum $sha)")
            val models = File(files, "models")
            val target = File(models, WakeModel.NAME)
            target.deleteRecursively()
            zip.inputStream().use { Unzip.into(it, models) }
            File(target, ".ok").writeText("ok")
            AppLog.add("model", "wake-word model installed")
            Result.success(Unit)
        } catch (e: Exception) {
            AppLog.add("model", "download failed: ${e.message}")
            Result.failure(e)
        } finally {
            zip.delete()
        }
    }
}
