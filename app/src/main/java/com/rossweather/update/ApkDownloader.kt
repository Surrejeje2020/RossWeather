package com.rossweather.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Scarica l'APK in [dir] con ripresa (Range) se il download si interrompe, poi verifica lo SHA-256.
 * Il file parziale resta su disco: un nuovo tentativo riparte da dove si era fermato.
 */
@Suppress("UsableSpace") // ripiego per i test; nell'app arriva il controllo con StorageManager
class ApkDownloader(
    client: OkHttpClient,
    private val retryDelayMs: Long = 2_000,
    /** Su Android: StorageManager, che conta anche la cache liberabile dal sistema. */
    private val space: (dir: File, bytes: Long) -> Boolean = { dir, bytes -> dir.usableSpace >= bytes },
) {
    private val client = client.newBuilder()
        .cache(null)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun download(info: UpdateInfo, dir: File, onProgress: (done: Long, total: Long?) -> Unit = { _, _ -> }): File =
        withContext(Dispatchers.IO) {
            dir.mkdirs()
            val target = File(dir, fileName(info))
            if (target.exists() && sha256(target) == info.sha256) return@withContext target
            target.delete()
            dir.listFiles()?.filter { it.name != target.name && it.name != partName(info) }?.forEach { it.delete() }

            val part = File(dir, partName(info))
            var attempt = 0
            while (true) {
                try {
                    fetch(info, part, onProgress)
                    break
                } catch (e: UpdateException) {
                    if (e.kind != UpdateError.NETWORK || ++attempt >= MAX_ATTEMPTS) throw e
                    delay(retryDelayMs * attempt)
                }
            }
            if (sha256(part) != info.sha256) {
                part.delete()
                throw UpdateException(UpdateError.HASH)
            }
            if (!part.renameTo(target)) throw UpdateException(UpdateError.NO_SPACE, "rinomina non riuscita")
            target
        }

    private suspend fun fetch(info: UpdateInfo, part: File, onProgress: (Long, Long?) -> Unit) {
        val have = if (part.exists()) part.length() else 0L
        if (info.size != null && have == info.size) return
        if (info.size != null && have > info.size) part.delete()
        val offset = if (part.exists()) part.length() else 0L

        val needed = (info.size ?: 0L) - offset
        if (!space(part.absoluteFile.parentFile!!, needed + SPACE_MARGIN)) throw UpdateException(UpdateError.NO_SPACE)

        val request = Request.Builder().url(info.apkUrl)
            .apply { if (offset > 0) header("Range", "bytes=$offset-") }
            .build()
        try {
            client.newCall(request).execute().use { response ->
                val append = when {
                    response.code == 206 -> true
                    response.code == 416 -> return // già tutto scaricato: decide l'hash
                    response.isSuccessful -> false // il server ignora Range: si riparte da zero
                    else -> throw UpdateException(UpdateError.NETWORK, "HTTP ${response.code}")
                }
                val start = if (append) offset else 0L
                val length = response.body.contentLength().takeIf { it >= 0 }
                val total = info.size ?: length?.let { it + start }
                FileOutputStream(part, append).use { out ->
                    response.body.byteStream().use { input ->
                        val buffer = ByteArray(64 * 1024)
                        var done = start
                        var lastReport = 0L
                        onProgress(done, total)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            out.write(buffer, 0, n)
                            done += n
                            if (done - lastReport >= 256 * 1024) {
                                lastReport = done
                                onProgress(done, total)
                            }
                        }
                        onProgress(done, total)
                    }
                }
            }
        } catch (e: IOException) {
            val noSpace = e.message.orEmpty().let { "ENOSPC" in it || "No space" in it }
            throw UpdateException(if (noSpace) UpdateError.NO_SPACE else UpdateError.NETWORK, e.message, e)
        }
    }

    companion object {
        const val MAX_ATTEMPTS = 3
        private const val SPACE_MARGIN = 20L * 1024 * 1024

        fun fileName(info: UpdateInfo) = "RossWeather-${info.versionCode}.apk"
        fun partName(info: UpdateInfo) = fileName(info) + ".part"

        fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    digest.update(buffer, 0, n)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
