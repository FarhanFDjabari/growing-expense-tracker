package dev.djabari.growingexpensetracker.ai

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** Token counts of one request. Never its content. */
data class TokenUse(val input: Int, val output: Int, val thinking: Int, val cached: Int)

internal class HttpAnswer(val status: Int, val body: String) {
    val isSuccess: Boolean get() = status in 200..299
    val json: JsonObject? by lazy {
        try {
            Json.parseToJsonElement(body) as? JsonObject
        } catch (_: SerializationException) {
            null
        }
    }
}

/** Sends [body] and hands the answer to [read]. Problems with the connection become a failure. */
internal suspend fun postJson(
    address: String, headers: Map<String, String>, body: JsonObject, read: suspend (HttpAnswer) -> AiResult,
): AiResult = try {
    read(post(address, headers, body.toString()))
} catch (_: SocketTimeoutException) {
    AiResult.Failure(AiFailure.UNAVAILABLE)
} catch (_: IOException) {
    AiResult.Failure(AiFailure.OFFLINE)
}

private suspend fun post(address: String, headers: Map<String, String>, body: String): HttpAnswer = withContext(Dispatchers.IO) {
    val connection = URL(address).openConnection() as HttpURLConnection
    // Reading blocks and doesn't notice a cancel, so closing the connection has to end it.
    val closeOnCancel = launch {
        try {
            awaitCancellation()
        } finally {
            connection.disconnect()
        }
    }
    try {
        connection.requestMethod = "POST"
        connection.connectTimeout = 15_000
        connection.readTimeout = 60_000
        connection.doOutput = true
        // A redirect could lead the key to another server.
        connection.instanceFollowRedirects = false
        connection.setRequestProperty("Content-Type", "application/json")
        headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
        connection.outputStream.use { it.write(body.toByteArray()) }
        val status = connection.responseCode
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        HttpAnswer(status, stream?.use { it.readUpTo(MOST_BYTES) }.orEmpty())
    } catch (e: IOException) {
        ensureActive() // Closed because of a cancel, not a problem.
        throw e
    } finally {
        closeOnCancel.cancel()
    }
}

/** Far more than any answer. A server that never stops would fill the phone's memory. */
private const val MOST_BYTES = 4 * 1024 * 1024

private fun InputStream.readUpTo(most: Int): String {
    val bytes = ByteArrayOutputStream()
    val part = ByteArray(16 * 1024)
    while (true) {
        val count = read(part)
        if (count < 0) return bytes.toByteArray().decodeToString()
        bytes.write(part, 0, count)
        if (bytes.size() > most) throw IOException("The answer is too long")
    }
}
