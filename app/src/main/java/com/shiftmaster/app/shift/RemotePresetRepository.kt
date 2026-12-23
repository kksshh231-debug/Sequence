package com.shiftmaster.app.shift

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import javax.net.ssl.HttpsURLConnection

/** 프리셋을 받거나 가져오다 실패한 이유. 화면 문구는 UI가 정한다. */
class PresetException(val reason: Reason, val httpCode: Int = 0, cause: Throwable? = null) :
    IOException(reason.name, cause) {
    enum class Reason { NETWORK, TIMEOUT, HTTP, TOO_LARGE, INVALID, STORAGE, READ }
}

/**
 * 원격 캐시(presets_remote.json)와 가져온 프리셋(presets_imported.json) 관리.
 * [dir]은 앱의 filesDir. 모든 함수는 파일·네트워크 작업이므로 백그라운드에서 호출한다.
 */
class RemotePresetRepository(
    private val dir: File,
    private val builtin: () -> String,
    private val url: String = DEFAULT_URL,
) {
    private val remoteFile get() = File(dir, "presets_remote.json")
    private val importedFile get() = File(dir, "presets_imported.json")

    fun presets(): List<ShiftPreset> = PresetCatalog.load(builtin(), read(remoteFile), read(importedFile))

    /** 한 번만 내려받아 캐시를 바꾼다. 받은 프리셋 수를 돌려주며, 실패하면 기존 캐시는 그대로다. */
    fun sync(): Int = saveRemote(fetchRemote())

    fun saveRemote(bytes: ByteArray): Int {
        val text = decode(bytes)
        val count = entries(text).size
        write(remoteFile, text)
        return count
    }

    /** 가져온 프리셋을 기존 가져오기 목록에 id 기준으로 합친다. 이번에 가져온 수를 돌려준다. */
    fun import(input: InputStream): Int {
        val incoming = entries(decode(readLimited(input)))
        val merged = LinkedHashMap<String, JSONObject>()
        read(importedFile)
            ?.let { runCatching { ShiftPreset.parseEntries(it) }.getOrNull() }
            ?.forEach { (preset, json) -> merged[preset.id] = json }
        incoming.forEach { (preset, json) -> merged[preset.id] = json }
        write(importedFile, JSONObject().put("presets", JSONArray(merged.values.toList())).toString())
        return incoming.map { it.first.id }.distinct().size
    }

    fun resetRemote() {
        if (remoteFile.exists() && !remoteFile.delete()) throw PresetException(PresetException.Reason.STORAGE)
    }

    private fun entries(text: String) = try {
        ShiftPreset.parseEntries(text)
    } catch (e: Exception) {
        throw PresetException(PresetException.Reason.INVALID, cause = e)
    }

    private fun fetchRemote(): ByteArray {
        var connection: HttpURLConnection? = null
        try {
            // HTTPS가 아니면 캐스팅에서 실패한다.
            connection = (URL(cacheBusted(url, System.currentTimeMillis())).openConnection() as HttpsURLConnection).apply {
                connectTimeout = TIMEOUT_MILLIS
                readTimeout = TIMEOUT_MILLIS
                useCaches = false
            }
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw PresetException(PresetException.Reason.HTTP, code)
            return connection.inputStream.use { readLimited(it) }
        } catch (e: PresetException) {
            throw e
        } catch (e: java.net.SocketTimeoutException) {
            throw PresetException(PresetException.Reason.TIMEOUT, cause = e)
        } catch (e: IOException) {
            throw PresetException(PresetException.Reason.NETWORK, cause = e)
        } finally {
            connection?.disconnect()
        }
    }

    private fun read(file: File): String? = runCatching { if (file.isFile) file.readText() else null }.getOrNull()

    /** 임시 파일에 쓴 뒤 이름을 바꿔, 중간에 끊겨도 기존 파일이 깨지지 않게 한다. */
    private fun write(file: File, text: String) {
        val temp = File(dir, "${file.name}.tmp")
        try {
            temp.writeText(text)
            if (!temp.renameTo(file)) throw IOException("rename failed")
        } catch (e: IOException) {
            temp.delete()
            throw PresetException(PresetException.Reason.STORAGE, cause = e)
        }
    }

    companion object {
        const val DEFAULT_URL =
            "https://raw.githubusercontent.com/kksshh231-debug/Sequence/main/app/src/main/assets/presets/korean_shift_presets.json"
        const val MAX_BYTES = 512 * 1024
        private const val TIMEOUT_MILLIS = 8_000

        /** GitHub raw CDN에 남은 이전 응답(약 5분)을 피하려고 매번 다른 주소로 요청한다. */
        fun cacheBusted(url: String, epochMillis: Long): String =
            url + (if ('?' in url) "&" else "?") + "t=$epochMillis"

        fun readLimited(input: InputStream): ByteArray {
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) return out.toByteArray()
                if (out.size() + count > MAX_BYTES) throw PresetException(PresetException.Reason.TOO_LARGE)
                out.write(buffer, 0, count)
            }
        }

        /** UTF-8(BOM 허용)만 받는다. 다른 인코딩은 한글이 깨지므로 거부한다. */
        private fun decode(bytes: ByteArray): String = try {
            Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
        } catch (e: CharacterCodingException) {
            throw PresetException(PresetException.Reason.INVALID, cause = e)
        }
    }
}
