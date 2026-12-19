package com.rossweather.update

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Contenuto di latest.json, pubblicato con ogni release su GitHub. */
@Serializable
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val size: Long? = null,
    val notes: String = "",
    val minSdk: Int = 26,
    val publishedAt: String? = null,
)

object UpdateRules {
    private val hex64 = Regex("^[0-9a-f]{64}$")

    /** Legge e controlla latest.json; un file malformato non deve mai arrivare all'installazione. */
    fun parse(json: Json, text: String): UpdateInfo {
        val info = json.decodeFromString(UpdateInfo.serializer(), text)
        val sha = info.sha256.trim().lowercase()
        require(info.versionCode > 0) { "invalid versionCode" }
        require(info.apkUrl.startsWith("https://")) { "insecure APK URL" }
        require(hex64.matches(sha)) { "invalid SHA-256 hash" }
        require(info.size == null || info.size > 0) { "invalid size" }
        return info.copy(sha256 = sha)
    }

    fun isNewer(info: UpdateInfo, installedCode: Int): Boolean = info.versionCode > installedCode

    fun fitsDevice(info: UpdateInfo, sdk: Int): Boolean = sdk >= info.minSdk
}

enum class UpdateError { NETWORK, NO_SPACE, HASH, SIGNATURE, INVALID, INSTALL, CANCELLED, UNSUPPORTED }

class UpdateException(val kind: UpdateError, message: String? = null, cause: Throwable? = null) : Exception(message, cause)
