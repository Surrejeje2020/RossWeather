package com.rossweather

import com.rossweather.update.ApkDownloader
import com.rossweather.update.UpdateError
import com.rossweather.update.UpdateException
import com.rossweather.update.UpdateInfo
import com.rossweather.update.UpdateRules
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.random.Random

class UpdateTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val apk = Random(7).nextBytes(300_000)
    private val sha = MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) }
    private lateinit var server: MockWebServer
    private lateinit var dir: File

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
        dir = Files.createTempDirectory("upd").toFile()
    }

    @After fun tearDown() {
        server.close()
        dir.deleteRecursively()
    }

    private fun info(sha256: String = sha, size: Long? = apk.size.toLong()) =
        UpdateInfo(5, "0.5.0", server.url("/RossWeather-0.5.0.apk").toString(), sha256, size)

    private fun body(bytes: ByteArray) = Buffer().write(bytes)

    private val downloader = ApkDownloader(OkHttpClient(), retryDelayMs = 1)

    @Test fun parsesAndValidatesLatestJson() {
        val text = """{"versionCode":5,"versionName":"0.5.0","apkUrl":"https://github.com/x/y/releases/download/v0.5.0/a.apk",
            |"sha256":"${sha.uppercase()}","size":123,"notes":"- novità","minSdk":26,"extra":"ignorato"}""".trimMargin()
        val info = UpdateRules.parse(json, text)
        assertEquals(sha, info.sha256)
        assertTrue(UpdateRules.isNewer(info, 4))
        assertFalse(UpdateRules.isNewer(info, 5))
        assertFalse(UpdateRules.fitsDevice(info.copy(minSdk = 40), 37))

        for (bad in listOf(
            text.replace("https://", "http://"),
            text.replace(sha.uppercase(), "abc"),
            text.replace("\"versionCode\":5", "\"versionCode\":0"),
        )) {
            try {
                UpdateRules.parse(json, bad)
                fail("accettato: $bad")
            } catch (_: IllegalArgumentException) {
            }
        }
    }

    @Test fun downloadsAndVerifies() = runBlocking {
        server.enqueue(MockResponse.Builder().body(body(apk)).build())
        var last = 0L
        val file = downloader.download(info(), dir) { done, _ -> last = done }
        assertArrayEquals(apk, file.readBytes())
        assertEquals(apk.size.toLong(), last)
        assertEquals("RossWeather-5.apk", file.name)
        assertNull(server.takeRequest().headers["Range"])
    }

    @Test fun wrongHashDeletesFile() = runBlocking {
        server.enqueue(MockResponse.Builder().body(body(apk)).build())
        try {
            downloader.download(info(sha256 = "0".repeat(64)), dir)
            fail()
        } catch (e: UpdateException) {
            assertEquals(UpdateError.HASH, e.kind)
        }
        assertTrue(dir.listFiles()!!.isEmpty())
    }

    @Test fun resumesInterruptedDownload() = runBlocking {
        File(dir, "RossWeather-5.apk.part").writeBytes(apk.copyOfRange(0, 100_000))
        server.enqueue(
            MockResponse.Builder().code(206)
                .addHeader("Content-Range", "bytes 100000-${apk.size - 1}/${apk.size}")
                .body(body(apk.copyOfRange(100_000, apk.size))).build(),
        )
        val file = downloader.download(info(), dir)
        assertArrayEquals(apk, file.readBytes())
        assertEquals("bytes=100000-", server.takeRequest().headers["Range"])
    }

    @Test fun restartsWhenServerIgnoresRange() = runBlocking {
        File(dir, "RossWeather-5.apk.part").writeBytes(apk.copyOfRange(0, 50_000))
        server.enqueue(MockResponse.Builder().body(body(apk)).build())
        assertArrayEquals(apk, downloader.download(info(), dir).readBytes())
    }

    @Test fun retriesAfterServerError() = runBlocking {
        server.enqueue(MockResponse.Builder().code(503).build())
        server.enqueue(MockResponse.Builder().body(body(apk)).build())
        assertArrayEquals(apk, downloader.download(info(), dir).readBytes())
        assertEquals(2, server.requestCount)
    }

    @Test fun givesUpAfterRepeatedErrors() = runBlocking {
        repeat(ApkDownloader.MAX_ATTEMPTS) { server.enqueue(MockResponse.Builder().code(500).build()) }
        try {
            downloader.download(info(), dir)
            fail()
        } catch (e: UpdateException) {
            assertEquals(UpdateError.NETWORK, e.kind)
        }
    }

    @Test fun reusesAlreadyDownloadedApk() = runBlocking {
        File(dir, "RossWeather-5.apk").writeBytes(apk)
        assertArrayEquals(apk, downloader.download(info(), dir).readBytes())
        assertEquals(0, server.requestCount)
    }
}
