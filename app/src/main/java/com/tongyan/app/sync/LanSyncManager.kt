package com.tongyan.app.sync

import com.tongyan.app.data.DormRepository
import com.tongyan.app.model.ActionResponse
import com.tongyan.app.model.DormState
import com.tongyan.app.model.GameAction
import com.tongyan.app.model.GameGuest
import com.tongyan.app.model.GuestJoinRequest
import com.tongyan.app.model.GuestJoinResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.URL
import kotlin.concurrent.thread

enum class LanRole { OFFLINE, HOST, CLIENT }

data class DiscoveredRoom(
    val dormName: String,
    val hostName: String,
    val address: String,
    val lastSeenAt: Long = System.currentTimeMillis(),
)

/**
 * Pure-JVM Real-Time Wi-Fi LAN Multiplayer & Cross-Dorm QR Guest Hub:
 * - HOST: serves GET /state, GET /play (browser guest UI), POST /guest/join, POST /action, POST /sync on :8765
 *   and UDP discovery beacons on :8766.
 * - CLIENT (same-dorm OR cross-dorm guest): polls GET /state?rev= every 700ms and dispatches POST /action.
 *   Cross-dorm guests run in non-destructive Guest Session mode so their own dorm data is NEVER overwritten.
 */
class LanSyncManager(private val repo: DormRepository) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private var serverSocket: ServerSocket? = null
    private var beaconRunning = false
    private var clientPollRunning = false
    private var discoveryRunning = false
    private var discoverySocket: DatagramSocket? = null

    private val _role = MutableStateFlow(LanRole.OFFLINE)
    val role: StateFlow<LanRole> = _role.asStateFlow()

    private val _hosting = MutableStateFlow(false)
    val hosting: StateFlow<Boolean> = _hosting.asStateFlow()

    private val _hostAddress = MutableStateFlow("")
    val hostAddress: StateFlow<String> = _hostAddress.asStateFlow()

    private val _connectedPeer = MutableStateFlow("")
    val connectedPeer: StateFlow<String> = _connectedPeer.asStateFlow()

    private val _discoveredRooms = MutableStateFlow<List<DiscoveredRoom>>(emptyList())
    val discoveredRooms: StateFlow<List<DiscoveredRoom>> = _discoveredRooms.asStateFlow()

    fun localLanIp(): String {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces().toList()
            val ips = interfaces.flatMap { it.inetAddresses.toList() }
                .filterIsInstance<Inet4Address>()
                .filter { !it.isLoopbackAddress && !it.hostAddress.orEmpty().startsWith("169.254.") }
                .mapNotNull { it.hostAddress }
                .sortedBy { if (it.startsWith("192.168.")) 0 else 1 }
            ips.firstOrNull() ?: "127.0.0.1"
        }.getOrDefault("127.0.0.1")
    }

    fun startHost(port: Int = 8765, enableUdpBeacon: Boolean = true): Result<String> = runCatching {
        disconnectClient()
        stopHost()
        val ss = ServerSocket(port)
        serverSocket = ss
        val actualPort = ss.localPort
        val addr = "http://${localLanIp()}:$actualPort"
        _hostAddress.value = addr
        _hosting.value = true
        _role.value = LanRole.HOST

        thread(isDaemon = true, name = "tongyan-lan-host") {
            while (!ss.isClosed) {
                val client = runCatching { ss.accept() }.getOrNull() ?: break
                thread(isDaemon = true) {
                    runCatching {
                        client.use { sock ->
                            sock.soTimeout = 5000
                            val inp = sock.getInputStream()
                            val headerBytes = readUntilHeadersEnd(inp) ?: return@use
                            val headerText = headerBytes.toString(Charsets.UTF_8)
                            val lines = headerText.split("\r\n")
                            val reqLine = lines.firstOrNull() ?: return@use
                            var contentLength = 0
                            for (line in lines.drop(1)) {
                                if (line.lowercase().startsWith("content-length:")) {
                                    contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                                }
                            }
                            val parts = reqLine.split(" ")
                            val method = parts.getOrNull(0) ?: "GET"
                            val path = parts.getOrNull(1) ?: "/"
                            val out = sock.getOutputStream()

                            when {
                                method == "GET" && (path == "/play" || path.startsWith("/play?")) -> {
                                    writeResponse(out, "200 OK", "text/html; charset=utf-8", GuestWebPage.HTML)
                                }

                                method == "POST" && path.startsWith("/guest/join") && contentLength in 1..16384 -> {
                                    val bodyBytes = readExactBytes(inp, contentLength)
                                    val req = runCatching { json.decodeFromString<GuestJoinRequest>(bodyBytes.toString(Charsets.UTF_8)) }.getOrNull()
                                    val respObj = if (req == null) {
                                        GuestJoinResponse(ok = false, message = "访客信息格式有误")
                                    } else {
                                        repo.registerGameGuest(req.name, req.fromDorm).fold(
                                            onSuccess = { g -> GuestJoinResponse(ok = true, message = "${g.name} 已跨寝加入联机房！", guest = g, state = repo.state.value) },
                                            onFailure = { err -> GuestJoinResponse(ok = false, message = err.message ?: "无法加入", state = repo.state.value) },
                                        )
                                    }
                                    writeResponse(out, if (respObj.ok) "200 OK" else "409 Conflict", "application/json; charset=utf-8", json.encodeToString(respObj))
                                }

                                method == "POST" && path.startsWith("/action") && contentLength in 1..131072 -> {
                                    val bodyBytes = readExactBytes(inp, contentLength)
                                    val act = runCatching { json.decodeFromString<GameAction>(bodyBytes.toString(Charsets.UTF_8)) }.getOrNull()
                                    val respObj = if (act == null) {
                                        ActionResponse(ok = false, message = "指令格式错误")
                                    } else {
                                        repo.applyGameAction(act).fold(
                                            onSuccess = { (nextState, msg) -> ActionResponse(ok = true, message = msg, state = nextState) },
                                            onFailure = { err -> ActionResponse(ok = false, message = err.message ?: "操作被拒绝", state = repo.state.value) },
                                        )
                                    }
                                    writeResponse(out, if (respObj.ok) "200 OK" else "409 Conflict", "application/json; charset=utf-8", json.encodeToString(respObj))
                                }

                                method == "POST" && contentLength in 1..524288 -> {
                                    val bodyBytes = readExactBytes(inp, contentLength)
                                    val ok = repo.importJson(bodyBytes.toString(Charsets.UTF_8)).isSuccess
                                    writeResponse(out, if (ok) "200 OK" else "400 Bad Request", "application/json; charset=utf-8", if (ok) """{"ok":true}""" else """{"ok":false}""")
                                }

                                else -> {
                                    val rev = path.substringAfter("rev=", "").toLongOrNull()
                                    val cur = repo.state.value
                                    if (rev != null && rev == cur.updatedAt) {
                                        out.write("HTTP/1.1 304 Not Modified\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                                    } else {
                                        writeResponse(out, "200 OK", "application/json; charset=utf-8", repo.exportJson())
                                    }
                                }
                            }
                            out.flush()
                        }
                    }
                }
            }
        }

        if (enableUdpBeacon) {
            beaconRunning = true
            thread(isDaemon = true, name = "tongyan-udp-beacon") {
                runCatching {
                    DatagramSocket().use { ds ->
                        ds.broadcast = true
                        val bcast = InetAddress.getByName("255.255.255.255")
                        while (beaconRunning) {
                            val st = repo.state.value
                            val hostName = st.playerNameOf(st.activeMemberId)
                            val payload = "TONGYAN_ROOM|${st.dormName}|$hostName|$addr".toByteArray(Charsets.UTF_8)
                            runCatching { ds.send(DatagramPacket(payload, payload.size, bcast, 8766)) }
                            Thread.sleep(1500)
                        }
                    }
                }
            }
        }
        addr
    }

    fun stopHost() {
        beaconRunning = false
        runCatching { serverSocket?.close() }
        serverSocket = null
        _hosting.value = false
        _hostAddress.value = ""
        if (_role.value == LanRole.HOST) _role.value = LanRole.OFFLINE
    }

    /** Same-dorm join: syncs full dorm state from Host. */
    suspend fun joinHost(rawAddress: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            stopHost()
            disconnectClient()
            val url = normalizeUrl(rawAddress)
            pullFromInternal(url).getOrThrow()
            startClientPolling(url)
            Unit
        }
    }

    /**
     * Cross-dorm QR Guest Join: registers as a temporary GameGuest on Host and enters
     * non-destructive Guest Session mode (visitor's own dorm data is preserved untouched!).
     */
    suspend fun joinGameAsGuest(rawAddress: String, guestName: String, fromDorm: String): Result<GameGuest> = withContext(Dispatchers.IO) {
        runCatching {
            stopHost()
            disconnectClient()
            val url = normalizeUrl(rawAddress)
            val payload = json.encodeToString(GuestJoinRequest(guestName, fromDorm)).toByteArray(Charsets.UTF_8)
            val conn = (URL("$url/guest/join").openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            val parsed = try {
                conn.outputStream.use { it.write(payload) }
                val stream = if (conn.responseCode in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
                val text = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                json.decodeFromString<GuestJoinResponse>(text)
            } finally {
                conn.disconnect()
            }
            if (!parsed.ok || parsed.guest == null || parsed.state == null) {
                throw IllegalStateException(parsed.message.ifEmpty { "无法加入该联机房" })
            }
            repo.enterGuestSession(parsed.state, parsed.guest.id)
            startClientPolling(url)
            parsed.guest
        }
    }

    private fun startClientPolling(url: String) {
        _connectedPeer.value = url
        _role.value = LanRole.CLIENT
        clientPollRunning = true
        thread(isDaemon = true, name = "tongyan-lan-poll") {
            while (clientPollRunning) {
                runCatching {
                    val curRev = repo.state.value.updatedAt
                    val conn = (URL("$url/state?rev=$curRev").openConnection() as HttpURLConnection).apply {
                        connectTimeout = 2500
                        readTimeout = 2500
                        requestMethod = "GET"
                    }
                    try {
                        if (conn.responseCode == 200) {
                            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                            val incoming = json.decodeFromString<DormState>(body)
                            if (incoming.updatedAt != curRev) {
                                repo.applyRemoteState(incoming)
                            }
                        }
                    } finally {
                        conn.disconnect()
                    }
                }
                Thread.sleep(700)
            }
        }
    }

    fun disconnectClient() {
        clientPollRunning = false
        _connectedPeer.value = ""
        if (repo.inGuestMode.value) repo.exitGuestSession()
        if (_role.value == LanRole.CLIENT) _role.value = LanRole.OFFLINE
    }

    suspend fun dispatchAction(action: GameAction): Result<String> = withContext(Dispatchers.IO) {
        if (_role.value == LanRole.CLIENT && _connectedPeer.value.isNotEmpty()) {
            runCatching {
                val url = "${_connectedPeer.value}/action"
                val payload = json.encodeToString(action).toByteArray(Charsets.UTF_8)
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4000
                    readTimeout = 4000
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                try {
                    conn.outputStream.use { it.write(payload) }
                    val stream = if (conn.responseCode in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
                    val respText = stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val parsed = json.decodeFromString<ActionResponse>(respText)
                    parsed.state?.let { repo.applyRemoteState(it) }
                    if (!parsed.ok) throw IllegalStateException(parsed.message.ifEmpty { "操作未生效" })
                    parsed.message
                } finally {
                    conn.disconnect()
                }
            }
        } else {
            repo.applyGameAction(action).map { it.second }
        }
    }

    fun startDiscovery() {
        if (discoveryRunning) return
        discoveryRunning = true
        thread(isDaemon = true, name = "tongyan-udp-discover") {
            runCatching {
                val ds = DatagramSocket(8766)
                ds.soTimeout = 1500
                discoverySocket = ds
                val buf = ByteArray(512)
                while (discoveryRunning && !ds.isClosed) {
                    val pkt = DatagramPacket(buf, buf.size)
                    runCatching {
                        ds.receive(pkt)
                        val text = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                        val parts = text.split("|")
                        if (parts.size == 4 && parts[0] == "TONGYAN_ROOM") {
                            val room = DiscoveredRoom(parts[1], parts[2], parts[3])
                            if (room.address != _hostAddress.value) {
                                val now = System.currentTimeMillis()
                                _discoveredRooms.value = _discoveredRooms.value.filterNot { it.address == room.address || now - it.lastSeenAt > 8000L } + room
                            }
                        }
                    }
                }
            }
        }
    }

    fun stopDiscovery() {
        discoveryRunning = false
        runCatching { discoverySocket?.close() }
        discoverySocket = null
    }

    fun shutdown() {
        stopDiscovery()
        disconnectClient()
        stopHost()
    }

    suspend fun pullFrom(rawAddress: String): Result<Unit> = withContext(Dispatchers.IO) {
        pullFromInternal(normalizeUrl(rawAddress))
    }

    private fun pullFromInternal(url: String): Result<Unit> = runCatching {
        val conn = (URL("$url/state").openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 5000
            requestMethod = "GET"
        }
        try {
            check(conn.responseCode == 200) { "连接失败（HTTP ${conn.responseCode}）" }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            repo.importJson(body).getOrThrow()
        } finally {
            conn.disconnect()
        }
    }

    private fun writeResponse(out: java.io.OutputStream, status: String, contentType: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val hdr = "HTTP/1.1 $status\r\nContent-Type: $contentType\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        out.write(hdr.toByteArray(Charsets.UTF_8))
        out.write(bytes)
    }

    private fun normalizeUrl(raw: String): String {
        val t = raw.trim().trimEnd('/')
        require(t.isNotEmpty()) { "请输入房主手机地址或扫描二维码" }
        val withScheme = if (t.startsWith("http://") || t.startsWith("https://")) t else "http://$t"
        val clean = withScheme.substringBefore("/play").substringBefore("/state")
        return if (clean.substringAfter("://").contains(":")) clean else "$clean:8765"
    }

    private fun readUntilHeadersEnd(inp: InputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        var matched = 0
        while (out.size() < 8192) {
            val b = inp.read()
            if (b < 0) return if (out.size() == 0) null else out.toByteArray()
            out.write(b)
            matched = when {
                (matched == 0 || matched == 2) && b == '\r'.code -> matched + 1
                (matched == 1 || matched == 3) && b == '\n'.code -> matched + 1
                b == '\r'.code -> 1
                else -> 0
            }
            if (matched == 4) return out.toByteArray()
        }
        return out.toByteArray()
    }

    private fun readExactBytes(inp: InputStream, length: Int): ByteArray {
        val buf = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val n = inp.read(buf, offset, length - offset)
            if (n <= 0) break
            offset += n
        }
        return if (offset == length) buf else buf.copyOf(offset)
    }
}
