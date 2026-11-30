package com.bucky.companion.wake

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/** The wake-word model: where it comes from, how big it is, and how to be sure what arrived is what was meant (the SHA-256 was taken from the file when this was written). */
object WakeModel {
    const val NAME = "vosk-model-small-hi-0.22"
    const val URL = "https://alphacephei.com/vosk/models/vosk-model-small-hi-0.22.zip"
    const val SHA256 = "7c50a10866889f0ac21d912c20537a055a597ed09fc1d3e5bcd798f9f0017e48"
    const val BYTES = 44_458_845L

    fun dir(filesDir: File) = File(filesDir, "models/$NAME")
    fun installed(filesDir: File) = File(dir(filesDir), ".ok").exists()
}

object Unzip {
    /** Unpacks a zip into [target]. A name that would land outside it (../) is refused: the file came from the internet. Returns the number of files written. */
    fun into(input: InputStream, target: File): Int {
        val root = target.canonicalFile
        root.mkdirs()
        var files = 0
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val out = File(root, entry.name).canonicalFile
                if (out != root && !out.path.startsWith(root.path + File.separator)) throw IOException("the archive has a file outside its folder: ${entry.name}")
                if (entry.isDirectory) { out.mkdirs(); continue }
                out.parentFile?.mkdirs()
                out.outputStream().use { zip.copyTo(it) }
                files++
            }
        }
        return files
    }
}

object Sha256 {
    fun of(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { s -> val buf = ByteArray(64 * 1024); while (true) { val n = s.read(buf); if (n < 0) break; md.update(buf, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
