package com.codeguyakash.openwrtvpn.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs

enum class SpeedTestPhase {
    IDLE,
    PING,
    DOWNLOAD,
    UPLOAD,
    DONE,
    ERROR
}

data class SpeedTestState(
    val phase: SpeedTestPhase = SpeedTestPhase.IDLE,
    val pingMs: Double = 0.0,
    val jitterMs: Double = 0.0,
    val downloadMbps: Double = 0.0,
    val uploadMbps: Double = 0.0,
    val progress: Float = 0f,
    val publicIp: String = "",
    val errorMessage: String? = null
)

data class SpeedTestRecord(
    val timestamp: String,
    val pingMs: Double,
    val jitterMs: Double,
    val downloadMbps: Double,
    val uploadMbps: Double,
    val publicIp: String,
    val vpnActive: Boolean
)

class SpeedTestRepository {
    fun runSpeedTest(): Flow<SpeedTestState> = flow {
        var state = SpeedTestState(phase = SpeedTestPhase.PING, progress = 0.05f)
        emit(state)

        try {
            val publicIp = fetchPublicIp()
            state = state.copy(publicIp = publicIp)
            emit(state)

            val pings = measurePingSamples(count = 5)
            val avgPing = if (pings.isNotEmpty()) pings.average() else 0.0
            val jitter = if (pings.size > 1) {
                pings.zipWithNext { a, b -> abs(a - b) }.average()
            } else {
                0.0
            }
            state = state.copy(
                phase = SpeedTestPhase.DOWNLOAD,
                pingMs = avgPing,
                jitterMs = jitter,
                progress = 0.20f
            )
            emit(state)

            val downloadMbps = measureDownload { frac, mbps ->
                state = state.copy(
                    downloadMbps = mbps,
                    progress = 0.20f + frac * 0.45f
                )
                emit(state)
            }
            state = state.copy(
                phase = SpeedTestPhase.UPLOAD,
                downloadMbps = downloadMbps,
                progress = 0.65f
            )
            emit(state)

            val uploadMbps = measureUpload { frac, mbps ->
                state = state.copy(
                    uploadMbps = mbps,
                    progress = 0.65f + frac * 0.35f
                )
                emit(state)
            }
            emit(
                state.copy(
                    phase = SpeedTestPhase.DONE,
                    uploadMbps = uploadMbps,
                    progress = 1f
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            emit(
                state.copy(
                    phase = SpeedTestPhase.ERROR,
                    errorMessage = "Speed test failed: ${e.message ?: "Network unreachable"}"
                )
            )
        }
    }.flowOn(Dispatchers.IO)

    private fun fetchPublicIp(): String {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL("https://api.ipify.org").openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader().use { it.readText().trim() }
            } else {
                ""
            }
        } catch (_: IOException) {
            ""
        } finally {
            conn?.disconnect()
        }
    }

    private suspend fun measurePingSamples(count: Int): List<Double> {
        val samples = mutableListOf<Double>()
        repeat(count) {
            if (!currentCoroutineContext().isActive) return samples
            var conn: HttpURLConnection? = null
            try {
                val startNs = System.nanoTime()
                conn = (URL("https://speed.cloudflare.com/__down?bytes=0").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4000
                    readTimeout = 4000
                }
                conn.inputStream.use { it.read() }
                val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
                samples.add(elapsedMs)
            } finally {
                conn?.disconnect()
            }
        }
        return samples
    }

    private suspend fun measureDownload(onProgress: suspend (Float, Double) -> Unit): Double {
        val targetBytes = 10_000_000L
        var conn: HttpURLConnection? = null
        try {
            conn = (URL("https://speed.cloudflare.com/__down?bytes=$targetBytes").openConnection() as HttpURLConnection).apply {
                connectTimeout = 6000
                readTimeout = 15000
            }
            val startNs = System.nanoTime()
            var totalRead = 0L
            var lastEmitMs = 0L
            val buffer = ByteArray(32 * 1024)
            conn.inputStream.use { input ->
                while (currentCoroutineContext().isActive) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    totalRead += read
                    val nowMs = (System.nanoTime() - startNs) / 1_000_000L
                    if (nowMs - lastEmitMs >= 150L && nowMs > 0L) {
                        lastEmitMs = nowMs
                        val mbps = (totalRead * 8.0) / (nowMs / 1000.0) / 1_000_000.0
                        val frac = (totalRead.toFloat() / targetBytes).coerceIn(0f, 1f)
                        onProgress(frac, mbps)
                    }
                }
            }
            val totalSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.01)
            return (totalRead * 8.0) / totalSec / 1_000_000.0
        } finally {
            conn?.disconnect()
        }
    }

    private suspend fun measureUpload(onProgress: suspend (Float, Double) -> Unit): Double {
        val totalBytes = 3_000_000
        val chunk = ByteArray(32 * 1024) { 0x55 }
        var conn: HttpURLConnection? = null
        try {
            conn = (URL("https://speed.cloudflare.com/__up").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 6000
                readTimeout = 15000
                doOutput = true
                setFixedLengthStreamingMode(totalBytes)
                setRequestProperty("Content-Type", "application/octet-stream")
            }
            val startNs = System.nanoTime()
            var sent = 0
            var lastEmitMs = 0L
            conn.outputStream.use { out ->
                while (sent < totalBytes && currentCoroutineContext().isActive) {
                    val toWrite = minOf(chunk.size, totalBytes - sent)
                    out.write(chunk, 0, toWrite)
                    sent += toWrite
                    val nowMs = (System.nanoTime() - startNs) / 1_000_000L
                    if (nowMs - lastEmitMs >= 150L && nowMs > 0L) {
                        lastEmitMs = nowMs
                        val mbps = (sent * 8.0) / (nowMs / 1000.0) / 1_000_000.0
                        val frac = (sent.toFloat() / totalBytes).coerceIn(0f, 1f)
                        onProgress(frac, mbps)
                    }
                }
                out.flush()
            }
            conn.inputStream.use { it.read() }
            val totalSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.01)
            return (sent * 8.0) / totalSec / 1_000_000.0
        } finally {
            conn?.disconnect()
        }
    }
}
