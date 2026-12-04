package com.tongyan.app.sync

import android.content.SharedPreferences
import com.tongyan.app.data.DormRepository
import com.tongyan.app.model.ActionResponse
import com.tongyan.app.model.DormState
import com.tongyan.app.model.GameAction
import com.tongyan.app.model.GameGuest
import com.tongyan.app.model.GuestJoinRequest
import com.tongyan.app.model.GuestJoinResponse
import com.tongyan.app.model.MemberJoinRequest
import com.tongyan.app.model.MemberJoinResponse
import com.tongyan.app.model.Roommate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.URL
import kotlin.concurrent.thread

enum class LanRole { OFFLINE, HOST, CLIENT }

data class DiscoveredRoom(
    val dormName: String,
    val hostName: String,
    val address: String,
    val memberCount: Int = 1,
    val inviting: Boolean = false,
    val lastSeenAt: Long = System.currentTimeMillis(),
)

/**
 * Pure-JVM Real-Time Wi-Fi LAN Multiplayer & Cross-Dorm QR Guest Hub:
 * - HOST: serves GET /state, GET /play (browser guest UI), POST /guest/join, POST /action, POST /sync on :8765
 *   and UDP discovery beacons on :8766.
 * - CLIENT (same-dorm OR cross-dorm guest): polls GET /state?rev= every 700ms and dispatches POST /action.
 *   Cross-dorm guests run in non-destructive Guest Session mode so their own dorm data is NEVER overwritten.
 */
class LanSyncManager(private val repo: DormRepository, private val guestPrefs: SharedPreferences? = null) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private var serverSocket: ServerSocket? = null
    private class ClientSession(val url: String, var previousHost: DormState? = null)
    @Volatile private var clientSession: ClientSession? = null
    private val pollScope = CoroutineScope(Dispatchers.IO)
    private var pollJob: Job? = null
    private var clientVisible = true
    private var lastGuestKey = guestPrefs?.getString("roomAndName", null)
    private var lastGuestId = guestPrefs?.getString("guestId", null)
    private var discoveryThread: Thread? = null
    private var discoverySocket: DatagramSocket? = null

    private val _role = MutableStateFlow(LanRole.OFFLINE)
    val role: StateFlow<LanRole> = _role.asStateFlow()

    private val _hosting = MutableStateFlow(false)
    val hosting: StateFlow<Boolean> = _hosting.asStateFlow()

    private val _invitingRoommates = MutableStateFlow(false)
    val invitingRoommates: StateFlow<Boolean> = _invitingRoommates.asStateFlow()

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

    private fun broadcastTargets(): List<InetAddress> {
        val targets = linkedSetOf<InetAddress>()
        runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces()
            while (ifaces.hasMoreElements()) {
                val iface = ifaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                for (ia in iface.interfaceAddresses) {
                    val b = ia.broadcast
                    if (b is Inet4Address) targets += b
                }
            }
        }
        runCatching { targets += InetAddress.getByName("255.255.255.255") }
        return targets.toList()
    }

    @Synchronized
    fun startInviteBroadcast(port: Int = 8765, enableUdpBeacon: Boolean = true): Result<String> {
        if (_role.value == LanRole.HOST && _hostAddress.value.isNotEmpty() && serverSocket?.isClosed == false) {
            _invitingRoommates.value = true
            return Result.success(_hostAddress.value)
        }
        return startHost(port, enableUdpBeacon).onSuccess {
            _invitingRoommates.value = true
        }
    }

    @Synchronized
    fun stopInviteBroadcast() {
        _invitingRoommates.value = false
    }

    @Synchronized
    fun startHost(port: Int = 8765, enableUdpBeacon: Boolean = true): Result<String> = runCatching {
        require(repo.state.value.onboarded && repo.state.value.members.isNotEmpty()) { "请先由室长创建寝室，再开启联机房间" }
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
                            val route = path.substringBefore('?')
                            val out = sock.getOutputStream()

                            when {
                                method == "GET" && (path == "/play" || path.startsWith("/play?")) -> {
                                    writeResponse(out, "200 OK", "text/html; charset=utf-8", GuestWebPage.HTML)
                                }

                                method == "POST" && route == "/member/join" && contentLength in 1..16384 -> {
                                    val bodyBytes = readExactBytes(inp, contentLength)
                                    val req = runCatching { json.decodeFromString<MemberJoinRequest>(bodyBytes.toString(Charsets.UTF_8)) }.getOrNull()
                                    val respObj = if (req == null) {
                                        MemberJoinResponse(ok = false, message = "加入请求格式有误")
                                    } else {
                                        whileHosting(ss) { repo.joinDormMember(req.name) }.fold(
                                            onSuccess = { (member, nextState) ->
                                                MemberJoinResponse(
                                                    ok = true,
                                                    message = "欢迎 ${member.name} 加入「${nextState.dormName}」！",
                                                    member = member,
                                                    state = nextState,
                                                )
                                            },
                                            onFailure = { err ->
                                                MemberJoinResponse(ok = false, message = err.message ?: "无法加入该寝室", state = repo.state.value)
                                            },
                                        )
                                    }
                                    writeResponse(out, if (respObj.ok) "200 OK" else "409 Conflict", "application/json; charset=utf-8", json.encodeToString(respObj))
                                }

                                method == "POST" && route == "/guest/join" && contentLength in 1..16384 -> {
                                    val bodyBytes = readExactBytes(inp, contentLength)
                                    val req = runCatching { json.decodeFromString<GuestJoinRequest>(bodyBytes.toString(Charsets.UTF_8)) }.getOrNull()
                                    val respObj = if (req == null) {
                                        GuestJoinResponse(ok = false, message = "访客信息格式有误")
                                    } else {
                                        whileHosting(ss) { repo.registerGameGuest(req.name, req.fromDorm, req.reconnectId) }.fold(
                                            onSuccess = { g -> GuestJoinResponse(ok = true, message = "${g.name} 已跨寝加入联机房！", guest = g, state = repo.state.value) },
                                            onFailure = { err -> GuestJoinResponse(ok = false, message = err.message ?: "无法加入", state = repo.state.value) },
                                        )
                                    }
                                    writeResponse(out, if (respObj.ok) "200 OK" else "409 Conflict", "application/json; charset=utf-8", json.encodeToString(respObj))
                                }

                                method == "POST" && route == "/action" && contentLength in 1..131072 -> {
                                    val bodyBytes = readExactBytes(inp, contentLength)
                                    val act = runCatching { json.decodeFromString<GameAction>(bodyBytes.toString(Charsets.UTF_8)) }.getOrNull()
                                    val respObj = if (act == null) {
                                        ActionResponse(ok = false, message = "指令格式错误")
                                    } else {
                                        whileHosting(ss) { repo.applyGameAction(act) }.fold(
                                            onSuccess = { (nextState, msg) -> ActionResponse(ok = true, message = msg, state = nextState) },
                                            onFailure = { err -> ActionResponse(ok = false, message = err.message ?: "操作被拒绝", state = repo.state.value) },
                                        )
                                    }
                                    writeResponse(out, if (respObj.ok) "200 OK" else "409 Conflict", "application/json; charset=utf-8", json.encodeToString(respObj))
                                }

                                method == "POST" && route == "/sync" && contentLength in 1..524288 -> {
                                    val bodyBytes = readExactBytes(inp, contentLength)
                                    val ok = whileHosting(ss) { repo.importJson(bodyBytes.toString(Charsets.UTF_8)) }.isSuccess
                                    writeResponse(out, if (ok) "200 OK" else "400 Bad Request", "application/json; charset=utf-8", if (ok) """{"ok":true}""" else """{"ok":false}""")
                                }

                                method == "GET" && (route == "/state" || route == "/") -> {
                                    val rev = path.substringAfter("rev=", "").toLongOrNull()
                                    val cur = repo.state.value
                                    if (rev != null && rev == cur.updatedAt) {
                                        out.write("HTTP/1.1 304 Not Modified\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                                    } else {
                                        writeResponse(out, "200 OK", "application/json; charset=utf-8", json.encodeToString(cur))
                                    }
                                }
                                else -> writeResponse(out, "400 Bad Request", "text/plain", "Invalid request")
                            }
                            out.flush()
                        }
                    }
                }
            }
        }

        if (enableUdpBeacon) {
            thread(isDaemon = true, name = "tongyan-udp-beacon") {
                runCatching {
                    DatagramSocket().use { ds ->
                        ds.broadcast = true
                        while (!ss.isClosed) {
                            val st = repo.state.value
                            val dormSafe = st.dormName.replace('|', ' ')
                            val hostName = st.playerNameOf(st.activeMemberId).replace('|', ' ')
                            val invFlag = if (_invitingRoommates.value) "1" else "0"
                            val payload = "TONGYAN_ROOM|$dormSafe|$hostName|$addr|${st.members.size}|$invFlag".toByteArray(Charsets.UTF_8)
                            for (bcast in broadcastTargets()) {
                                runCatching { ds.send(DatagramPacket(payload, payload.size, bcast, 8766)) }
                            }
                            Thread.sleep(if (_invitingRoommates.value) 1000L else 1500L)
                        }
                    }
                }
            }
        }
        addr
    }

    @Synchronized
    private fun <T> whileHosting(socket: ServerSocket, operation: () -> T): T {
        check(serverSocket === socket) { "房间已关闭" }
        return operation()
    }

    @Synchronized
    fun stopHost() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        _hosting.value = false
        _invitingRoommates.value = false
        _hostAddress.value = ""
        if (_role.value == LanRole.HOST) _role.value = LanRole.OFFLINE
    }

    /** Same-dorm join: syncs full dorm state from Host. */
    suspend fun joinHost(rawAddress: String): Result<Unit> = joinRoom(rawAddress) { session ->
        val incoming = fetchState(session.url)
        currentCoroutineContext().ensureActive()
        synchronized(this@LanSyncManager) {
            requireCurrent(session)
            repo.applyRemoteState(incoming)
            startClientPolling(session, incoming)
        }
    }

    /**
     * One-tap roommate join: registers the roommate directly into Host's permanent dorm members
     * (or claims their existing name if leader already added them), syncs full dorm state,
     * and sets their active identity automatically.
     */
    suspend fun joinDormAsMember(rawAddress: String, memberName: String = ""): Result<Roommate> = joinRoom(rawAddress) { session ->
        val payload = json.encodeToString(MemberJoinRequest(memberName)).toByteArray(Charsets.UTF_8)
        val conn = (URL("${session.url}/member/join").openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 5000
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        val (statusCode, text) = try {
            conn.outputStream.use { it.write(payload) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            code to stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }

        // Fallback for older host versions that do not expose POST /member/join.
        if (statusCode == 400 || statusCode == 404) {
            val incoming = fetchState(session.url)
            val fallbackMember = incoming.members.find { it.name == memberName.trim() } ?: incoming.members.first()
            val caller = currentCoroutineContext()
            synchronized(this@LanSyncManager) {
                requireCurrent(session)
                caller.ensureActive()
                repo.applyRemoteState(incoming, preferredActiveMemberId = fallbackMember.id)
                startClientPolling(session, incoming)
            }
            return@joinRoom fallbackMember
        }

        val parsed = json.decodeFromString<MemberJoinResponse>(text)
        if (!parsed.ok || parsed.member == null || parsed.state == null) {
            throw IllegalStateException(parsed.message.ifEmpty { "无法加入该寝室" })
        }
        val caller = currentCoroutineContext()
        synchronized(this@LanSyncManager) {
            requireCurrent(session)
            caller.ensureActive()
            repo.applyRemoteState(parsed.state, preferredActiveMemberId = parsed.member.id)
            startClientPolling(session, parsed.state)
        }
        parsed.member
    }

    /**
     * Cross-dorm QR Guest Join: registers as a temporary GameGuest on Host and enters
     * non-destructive Guest Session mode (visitor's own dorm data is preserved untouched!).
     */
    suspend fun joinGameAsGuest(rawAddress: String, guestName: String, fromDorm: String): Result<GameGuest> = joinRoom(rawAddress) { session ->
        val guestKey = "${session.url}\n${guestName.trim().take(12)}"
        val reconnectId = synchronized(this@LanSyncManager) { lastGuestId.takeIf { lastGuestKey == guestKey } }
        val payload = json.encodeToString(GuestJoinRequest(guestName, fromDorm, reconnectId)).toByteArray(Charsets.UTF_8)
        val conn = (URL("${session.url}/guest/join").openConnection() as HttpURLConnection).apply {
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
        val caller = currentCoroutineContext()
        synchronized(this@LanSyncManager) {
            requireCurrent(session)
            lastGuestKey = guestKey
            lastGuestId = parsed.guest.id
            guestPrefs?.edit()?.putString("roomAndName", guestKey)?.putString("guestId", parsed.guest.id)?.apply()
            caller.ensureActive()
            repo.enterGuestSession(parsed.state, parsed.guest.id)
            startClientPolling(session, parsed.state)
        }
        parsed.guest
    }

    private suspend fun <T> joinRoom(address: String, connect: suspend (ClientSession) -> T): Result<T> =
        withContext(Dispatchers.IO) {
            runCatching {
                val session = beginJoin(address)
                try {
                    connect(session)
                } finally {
                    synchronized(this@LanSyncManager) {
                        if (clientSession === session && session.previousHost == null) disconnectClient()
                    }
                }
            }
        }

    @Synchronized
    private fun beginJoin(rawAddress: String): ClientSession {
        val url = normalizeUrl(rawAddress)
        stopHost()
        disconnectClient()
        return ClientSession(url).also { clientSession = it }
    }

    private fun requireCurrent(session: ClientSession) {
        check(clientSession === session) { "已退出或切换联机房间" }
    }

    @Synchronized
    private fun applyResponse(session: ClientSession, state: DormState) {
        requireCurrent(session)
        val previous = session.previousHost
        if (previous == null || state.updatedAt > previous.updatedAt) {
            if (repo.inGuestMode.value && state.allGamePlayers().none { it.id == repo.state.value.activeMemberId }) {
                disconnectClient()
                error("房主已清理本次访客座位")
            }
            repo.applyRemoteState(state, previous)
            session.previousHost = state
        }
    }

    private fun startClientPolling(session: ClientSession, initial: DormState) {
        session.previousHost = initial
        _connectedPeer.value = session.url
        _role.value = LanRole.CLIENT
        updatePolling()
    }

    @Synchronized
    fun setClientVisible(visible: Boolean) {
        if (clientVisible == visible) return
        clientVisible = visible
        updatePolling()
    }

    private fun updatePolling() {
        pollJob?.cancel()
        val session = clientSession ?: return
        if (!clientVisible || _role.value != LanRole.CLIENT) return
        pollJob = pollScope.launch {
            while (isActive && clientSession === session) {
                runCatching {
                    val curRev = synchronized(this@LanSyncManager) { session.previousHost?.updatedAt }
                    val conn = (URL("${session.url}/state?rev=$curRev").openConnection() as HttpURLConnection).apply {
                        connectTimeout = 2500
                        readTimeout = 2500
                        requestMethod = "GET"
                    }
                    try {
                        if (conn.responseCode == 200) {
                            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                            val incoming = json.decodeFromString<DormState>(body)
                            applyResponse(session, incoming)
                        }
                    } finally {
                        conn.disconnect()
                    }
                }
                delay(700)
            }
        }
    }

    @Synchronized
    fun disconnectClient() {
        clientSession = null
        pollJob?.cancel()
        pollJob = null
        _connectedPeer.value = ""
        if (repo.inGuestMode.value) repo.exitGuestSession()
        if (_role.value == LanRole.CLIENT) _role.value = LanRole.OFFLINE
    }

    suspend fun dispatchAction(action: GameAction): Result<String> {
        val (roleAtStart, session) = synchronized(this) { _role.value to clientSession }
        return withContext(Dispatchers.IO) {
            if (roleAtStart == LanRole.CLIENT && session != null) {
                runCatching {
                    requireCurrent(session)
                    val url = "${session.url}/action"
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
                        parsed.state?.let { applyResponse(session, it) }
                        if (!parsed.ok) throw IllegalStateException(parsed.message.ifEmpty { "操作未生效" })
                        parsed.message
                    } finally {
                        conn.disconnect()
                    }
                }
            } else {
                synchronized(this@LanSyncManager) {
                    if (session != null || clientSession != null || roleAtStart != _role.value) {
                        Result.failure(IllegalStateException("联机房间正在切换"))
                    } else repo.applyGameAction(action).map { it.second }
                }
            }
        }
    }

    @Synchronized
    fun startDiscovery() {
        if (discoveryThread != null) return
        val worker = thread(start = false, isDaemon = true, name = "tongyan-udp-discover") {
            try {
                val ds = synchronized(this) {
                    if (discoveryThread !== Thread.currentThread()) return@thread
                    DatagramSocket(null).apply {
                        reuseAddress = true
                        bind(InetSocketAddress(8766))
                    }.also { discoverySocket = it }
                }
                ds.use {
                    ds.soTimeout = 1500
                    val buf = ByteArray(512)
                    while (!ds.isClosed) {
                        val pkt = DatagramPacket(buf, buf.size)
                        val room = try {
                            ds.receive(pkt)
                            val text = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                            val parts = text.split("|")
                            if (parts.size >= 4 && parts[0] == "TONGYAN_ROOM") {
                                DiscoveredRoom(
                                    dormName = parts[1],
                                    hostName = parts[2],
                                    address = parts[3],
                                    memberCount = parts.getOrNull(4)?.toIntOrNull() ?: 1,
                                    inviting = parts.getOrNull(5) == "1",
                                )
                            } else null
                        } catch (_: java.net.SocketTimeoutException) {
                            null
                        }
                        synchronized(this) {
                            if (discoveryThread !== Thread.currentThread()) return@thread
                            val now = System.currentTimeMillis()
                            val visible = _discoveredRooms.value.filter { it.address != room?.address && now - it.lastSeenAt <= 8000L }
                            val updated = if (room != null && room.address != _hostAddress.value) visible + room else visible
                            _discoveredRooms.value = updated.sortedByDescending { it.inviting }
                        }
                    }
                }
            } catch (_: java.net.SocketException) {
                // Leaving discovery closes the receive socket.
            } finally {
                synchronized(this) {
                    if (discoveryThread === Thread.currentThread()) {
                        discoverySocket = null
                        discoveryThread = null
                    }
                }
            }
        }
        discoveryThread = worker
        worker.start()
    }

    @Synchronized
    fun stopDiscovery() {
        discoveryThread = null
        runCatching { discoverySocket?.close() }
        discoverySocket = null
        _discoveredRooms.value = emptyList()
    }

    fun shutdown() {
        stopDiscovery()
        disconnectClient()
        stopHost()
    }

    suspend fun pullFrom(rawAddress: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val url = normalizeUrl(rawAddress)
            val session = clientSession
            val incoming = fetchState(url)
            synchronized(this@LanSyncManager) {
                check(session === clientSession && (session == null || session.url == url)) { "联机房间已变化" }
                if (session == null) repo.applyRemoteState(incoming) else applyResponse(session, incoming)
            }
        }
    }

    private fun fetchState(url: String): DormState {
        val conn = (URL("$url/state").openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 5000
            requestMethod = "GET"
        }
        return try {
            check(conn.responseCode == 200) { "连接失败（HTTP ${conn.responseCode}）" }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            json.decodeFromString<DormState>(body).also { require(it.members.isNotEmpty()) { "对方寝室数据为空" } }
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
