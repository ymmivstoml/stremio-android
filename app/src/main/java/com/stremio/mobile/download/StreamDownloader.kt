package com.stremio.mobile.download

import android.content.Context
import android.content.Intent
import android.os.Environment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/** Devam eden bir indirme. */
class ActiveDownload(val name: String, val file: File) {
    var downloaded by mutableStateOf(0L)
    var total by mutableStateOf(0L)
    var status by mutableStateOf("Bağlanıyor")
    var finished by mutableStateOf(false)

    @Volatile
    var cancelled = false
}

/**
 * Videoyu uygulamanın kendi içinden indirir.
 *
 * Android'in DownloadManager'ı telefonun içindeki (127.0.0.1) torrent
 * sunucusuna bağlanamadığı için indirmeyi kendimiz yapıyoruz.
 *
 * Dosyalar: Android/data/com.stremio.mobile/files/Movies/Indirilenler/
 */
object StreamDownloader {

    private const val FOLDER = "Indirilenler"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Şu an inen dosyalar. Ekran bunu canlı gösterir. */
    val active = mutableStateListOf<ActiveDownload>()

    fun folder(context: Context): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
        val dir = File(base, FOLDER)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun safeName(title: String?): String {
        val cleaned = (title ?: "")
            .replace(Regex("[\\\\/:*?\"<>|\\r\\n\\t]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(80)
        return if (cleaned.isBlank()) "video" else cleaned
    }

    private fun uniqueFile(context: Context, baseName: String): File {
        val dir = folder(context)
        var candidate = File(dir, "$baseName.mp4")
        var i = 1
        while (candidate.exists()) {
            candidate = File(dir, "$baseName ($i).mp4")
            i++
        }
        return candidate
    }

    /** İndirmeyi başlatır, kullanıcıya gösterilecek mesajı döndürür. */
    fun enqueue(context: Context, url: String?, title: String?): String {
        if (url.isNullOrBlank()) {
            return "Video adresi bulunamadı."
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return "Bu kaynak indirilemiyor (adres http değil)."
        }
        return try {
            val file = uniqueFile(context, safeName(title))
            val item = ActiveDownload(file.name, file)
            active.add(0, item)
            start(item, url)
            "İndirme başladı: ${file.name}"
        } catch (e: Exception) {
            "İndirme başlatılamadı: ${e.message}"
        }
    }

    private fun start(item: ActiveDownload, url: String) {
        scope.launch {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 20000
                    readTimeout = 120000
                    instanceFollowRedirects = true
                    setRequestProperty("Accept-Encoding", "identity")
                }
                connection.connect()

                val code = connection.responseCode
                if (code !in 200..299) {
                    item.status = "Hata: sunucu $code"
                    return@launch
                }

                val length = connection.contentLengthLong
                item.total = if (length > 0) length else 0L
                item.status = "İniyor"

                connection.inputStream.use { input ->
                    FileOutputStream(item.file).use { output ->
                        val buffer = ByteArray(256 * 1024)
                        while (true) {
                            if (item.cancelled) break
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            item.downloaded += read
                        }
                        output.flush()
                    }
                }

                if (item.cancelled) {
                    item.file.delete()
                    item.status = "İptal edildi"
                } else {
                    item.status = "Bitti"
                }
            } catch (e: Exception) {
                item.status = "Hata: " + (e.message ?: "bilinmeyen")
            } finally {
                try {
                    connection?.disconnect()
                } catch (_: Exception) {
                }
                item.finished = true
            }
        }
    }

    fun cancel(item: ActiveDownload) {
        item.cancelled = true
        item.status = "İptal ediliyor"
    }

    fun forget(item: ActiveDownload) {
        active.remove(item)
    }

    /** İndirilmiş dosyalar, en yeni en üstte. */
    fun list(context: Context): List<File> {
        val files = folder(context).listFiles() ?: return emptyList()
        return files.filter { it.isFile }.sortedByDescending { it.lastModified() }
    }

    fun open(context: Context, file: File) {
        try {
            val uri = FileProvider.getUriForFile(
                context,
                context.packageName + ".fileprovider",
                file
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "video/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    fun delete(file: File): Boolean = try {
        file.delete()
    } catch (_: Exception) {
        false
    }

    fun readableSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val units = listOf("KB", "MB", "GB", "TB")
        var value = bytes.toDouble() / 1024.0
        var index = 0
        while (value >= 1024.0 && index < units.size - 1) {
            value /= 1024.0
            index++
        }
        return String.format(Locale.US, "%.1f %s", value, units[index])
    }

    /** "142.0 MB / 1.4 GB (%10)" gibi bir satır. */
    fun progressText(item: ActiveDownload): String {
        val done = readableSize(item.downloaded)
        return if (item.total > 0) {
            val percent = (item.downloaded * 100 / item.total).toInt()
            done + " / " + readableSize(item.total) + "  (%" + percent + ")"
        } else {
            done
        }
    }
}
