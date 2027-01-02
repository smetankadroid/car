package com.rk3326.carlauncher.core.remote

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URLDecoder

/**
 * Lightweight local Wi-Fi HTTP/1.1 server started ONLY while the QR setup dialog is visible.
 * Uses plain [ServerSocket] so the app requires zero `<service>` elements and zero new permissions.
 */
class PhoneSetupServer(
    private val scope: CoroutineScope,
    private val getState: suspend () -> PhoneSetupStateDto,
    private val applyPatch: suspend (PhoneSetupPatch) -> String,
    private val searchPlaces: suspend (String) -> List<PlaceResultDto>,
    private val uploadSpeedcam: suspend (ByteArray, String) -> Result<String>,
    private val onClientActivity: (String) -> Unit,
) {
    sealed interface StartResult {
        data class Started(val url: String, val ipLabel: String, val port: Int, val token: String) : StartResult
        data class Failed(val message: String) : StartResult
    }

    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private var sessionToken: String = ""

    fun start(preferredPort: Int = 8765, bindHost: String? = null): StartResult {
        stop()

        val displayIp = if (bindHost == "127.0.0.1") {
            "127.0.0.1"
        } else {
            PhoneSetupLogic.findLocalIpv4Address()
                ?: return StartResult.Failed(
                    "Подключите магнитолу и телефон к одному Wi-Fi или раздайте интернет с телефона",
                )
        }

        val bindAddr: InetAddress? = if (bindHost != null) InetAddress.getByName(bindHost) else null
        val socket = openSocket(preferredPort, bindAddr)
            ?: return StartResult.Failed("Не удалось открыть локальный порт для QR-настройки")

        val token = PhoneSetupLogic.generateSessionToken()
        sessionToken = token
        serverSocket = socket

        val port = socket.localPort
        val url = "http://$displayIp:$port/?t=$token"

        acceptJob = scope.launch(Dispatchers.IO) {
            while (isActive && !socket.isClosed) {
                val client = try {
                    socket.accept()
                } catch (_: SocketException) {
                    break
                } catch (_: Exception) {
                    continue
                }
                launch(Dispatchers.IO) {
                    handleClient(client)
                }
            }
        }

        return StartResult.Started(url = url, ipLabel = "$displayIp:$port", port = port, token = token)
    }

    fun stop() {
        val job = acceptJob
        acceptJob = null
        job?.cancel()
        val socket = serverSocket
        serverSocket = null
        runCatching { socket?.close() }
    }

    private fun openSocket(preferredPort: Int, bindAddr: InetAddress?): ServerSocket? {
        if (preferredPort == 0) {
            return runCatching { ServerSocket(0, 16, bindAddr) }.getOrNull()
        }
        for (port in preferredPort..(preferredPort + 10)) {
            val s = runCatching { ServerSocket(port, 16, bindAddr) }.getOrNull()
            if (s != null) return s
        }
        return runCatching { ServerSocket(0, 16, bindAddr) }.getOrNull()
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { sock ->
            runCatching { sock.soTimeout = 10_000 }
            val input = BufferedInputStream(sock.getInputStream())
            val output = sock.getOutputStream()

            val requestLine = readAsciiLine(input) ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2) {
                writeResponse(output, 400, "Bad Request", "text/plain; charset=utf-8", "Bad Request")
                return
            }
            val method = parts[0].uppercase()
            val rawTarget = parts[1]

            val headers = HashMap<String, String>()
            while (true) {
                val line = readAsciiLine(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    headers[line.substring(0, colon).trim().lowercase()] = line.substring(colon + 1).trim()
                }
            }

            val qIdx = rawTarget.indexOf('?')
            val path = if (qIdx >= 0) rawTarget.substring(0, qIdx) else rawTarget
            val query = if (qIdx >= 0) parseQuery(rawTarget.substring(qIdx + 1)) else emptyMap()

            if (path == "/favicon.ico") {
                writeRawResponse(output, 204, "No Content", "image/x-icon", ByteArray(0))
                return
            }

            val providedToken = query["t"].orEmpty()
            if (sessionToken.isEmpty() || providedToken != sessionToken) {
                writeResponse(output, 403, "Forbidden", "text/plain; charset=utf-8", "Неверный код сессии")
                return
            }

            val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
            if (contentLength < 0) {
                writeResponse(output, 400, "Bad Request", "text/plain; charset=utf-8", "Invalid Content-Length")
                return
            }

            when {
                method == "GET" && path == "/" -> {
                    onClientActivity("Телефон открыл страницу настройки")
                    writeResponse(output, 200, "OK", "text/html; charset=utf-8", PhoneSetupHtml.PAGE)
                }

                method == "GET" && path == "/api/state" -> {
                    val stateJson = json.encodeToString(PhoneSetupStateDto.serializer(), getState())
                    writeResponse(output, 200, "OK", "application/json; charset=utf-8", stateJson)
                }

                method == "GET" && path == "/api/search" -> {
                    val q = query["q"].orEmpty().trim()
                    val results = if (q.length >= 2) searchPlaces(q) else emptyList()
                    val body = json.encodeToString(ListSerializer(PlaceResultDto.serializer()), results)
                    writeResponse(output, 200, "OK", "application/json; charset=utf-8", body)
                }

                method == "POST" && path == "/api/settings" -> {
                    if (contentLength > MAX_SETTINGS_BYTES) {
                        writeResponse(
                            output,
                            413,
                            "Payload Too Large",
                            "text/plain; charset=utf-8",
                            "Слишком большой запрос",
                        )
                        return
                    }
                    val bodyBytes = readExactBytes(input, contentLength)
                        ?: run {
                            writeResponse(output, 400, "Bad Request", "text/plain; charset=utf-8", "Неполные данные")
                            return
                        }
                    val patch = runCatching {
                        json.decodeFromString(PhoneSetupPatch.serializer(), bodyBytes.toString(Charsets.UTF_8))
                    }.getOrElse {
                        writeResponse(output, 400, "Bad Request", "text/plain; charset=utf-8", "Неверный JSON")
                        return
                    }
                    val msg = applyPatch(patch)
                    onClientActivity(msg)
                    writeResponse(output, 200, "OK", "text/plain; charset=utf-8", msg)
                }

                method == "POST" && path == "/api/speedcam" -> {
                    if (contentLength > MAX_SPEEDCAM_BYTES) {
                        writeResponse(
                            output,
                            413,
                            "Payload Too Large",
                            "text/plain; charset=utf-8",
                            "Файл больше 10 МБ",
                        )
                        return
                    }
                    val fileBytes = readExactBytes(input, contentLength)
                        ?: run {
                            writeResponse(output, 400, "Bad Request", "text/plain; charset=utf-8", "Неполный файл")
                            return
                        }
                    val name = query["name"].orEmpty().ifBlank { "speedcam.txt" }
                    val res = uploadSpeedcam(fileBytes, name)
                    res.fold(
                        onSuccess = { msg ->
                            onClientActivity(msg)
                            writeResponse(output, 200, "OK", "text/plain; charset=utf-8", msg)
                        },
                        onFailure = { err ->
                            writeResponse(
                                output,
                                400,
                                "Bad Request",
                                "text/plain; charset=utf-8",
                                err.message ?: "Ошибка импорта",
                            )
                        },
                    )
                }

                else -> {
                    writeResponse(output, 404, "Not Found", "text/plain; charset=utf-8", "Not Found")
                }
            }
        }
    }

    private fun readAsciiLine(input: BufferedInputStream): String? {
        val buf = ByteArrayOutputStream(128)
        var sawAny = false
        while (true) {
            val b = input.read()
            if (b == -1) return if (sawAny) buf.toString("ISO-8859-1") else null
            sawAny = true
            if (b == '\n'.code) break
            if (b != '\r'.code) {
                if (buf.size() >= MAX_HEADER_LINE_BYTES) break
                buf.write(b)
            }
        }
        return buf.toString("ISO-8859-1")
    }

    private fun readExactBytes(input: BufferedInputStream, length: Int): ByteArray? {
        if (length == 0) return ByteArray(0)
        val out = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(out, offset, length - offset)
            if (read == -1) return null
            offset += read
        }
        return out
    }

    private fun parseQuery(raw: String): Map<String, String> {
        if (raw.isEmpty()) return emptyMap()
        val result = HashMap<String, String>()
        for (pair in raw.split('&')) {
            if (pair.isEmpty()) continue
            val eq = pair.indexOf('=')
            val key = if (eq >= 0) pair.substring(0, eq) else pair
            val valRaw = if (eq >= 0) pair.substring(eq + 1) else ""
            val dk = runCatching { URLDecoder.decode(key, "UTF-8") }.getOrDefault(key)
            val dv = runCatching { URLDecoder.decode(valRaw, "UTF-8") }.getOrDefault(valRaw)
            result[dk] = dv
        }
        return result
    }

    private fun writeResponse(output: OutputStream, code: Int, reason: String, contentType: String, body: String) {
        writeRawResponse(output, code, reason, contentType, body.toByteArray(Charsets.UTF_8))
    }

    private fun writeRawResponse(
        output: OutputStream,
        code: Int,
        reason: String,
        contentType: String,
        bodyBytes: ByteArray,
    ) {
        val header = buildString {
            append("HTTP/1.1 ").append(code).append(' ').append(reason).append("\r\n")
            append("Content-Type: ").append(contentType).append("\r\n")
            append("Content-Length: ").append(bodyBytes.size).append("\r\n")
            append("Cache-Control: no-store\r\n")
            append("Connection: close\r\n\r\n")
        }
        runCatching {
            output.write(header.toByteArray(Charsets.ISO_8859_1))
            if (bodyBytes.isNotEmpty()) output.write(bodyBytes)
            output.flush()
        }
    }

    companion object {
        private const val MAX_HEADER_LINE_BYTES = 8 * 1024
        private const val MAX_SETTINGS_BYTES = 128 * 1024
        private const val MAX_SPEEDCAM_BYTES = 10 * 1024 * 1024
        private val json = Json { ignoreUnknownKeys = true }
    }
}
