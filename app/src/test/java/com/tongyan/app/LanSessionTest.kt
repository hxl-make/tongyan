package com.tongyan.app

import com.tongyan.app.data.DormRepository
import com.tongyan.app.model.ActionResponse
import com.tongyan.app.model.GameAction
import com.tongyan.app.model.GameGuest
import com.tongyan.app.model.GuestJoinResponse
import com.tongyan.app.sync.LanSyncManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class LanSessionTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun actionResponseAfterGuestExitCannotOverwriteOwnDorm() = delayedGuestAction(exitBeforeReply = true)
    @Test fun earlierActionResponseCannotRollBackNewerHostState() = delayedGuestAction(exitBeforeReply = false)

    private fun delayedGuestAction(exitBeforeReply: Boolean) = runBlocking {
        val file = File(folder.root, "home.json")
        val repo = seededRepo(file)
        repo.renameDorm("我自己的寝室")
        val home = repo.state.value
        val guest = GameGuest(name = "来访者")
        val host = home.copy(dormName = "房主", gameGuests = listOf(guest), updatedAt = 1)
        val sync = LanSyncManager(repo)
        val server = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        val workers = Executors.newCachedThreadPool()
        val arrived = CountDownLatch(1)
        val reply = CountDownLatch(1)
        workers.execute {
            while (!server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                workers.execute {
                    socket.use {
                        val input = it.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                        val path = input.readLine().substringAfter(' ').substringBefore(' ')
                        val headers = generateSequence(input::readLine).takeWhile(String::isNotEmpty).toList()
                        val length = headers.firstOrNull { h -> h.startsWith("Content-Length:", true) }
                            ?.substringAfter(':')?.trim()?.toInt() ?: 0
                        repeat(length) { input.read() }
                        val body = when (path) {
                            "/guest/join" -> Json.encodeToString(GuestJoinResponse(true, guest = guest, state = host))
                            "/action" -> {
                                arrived.countDown()
                                if (!reply.await(5, TimeUnit.SECONDS)) return@use
                                Json.encodeToString(ActionResponse(true, state = host.copy(updatedAt = 2)))
                            }
                            "/state" -> Json.encodeToString(host.copy(dormName = "较新的房间状态", updatedAt = 3))
                            else -> null // Conditional polls, no new version
                        }
                        val output = it.getOutputStream()
                        val bytes = body.orEmpty().toByteArray(Charsets.UTF_8)
                        val status = if (body == null) "304 Not Modified" else "200 OK"
                        output.write("HTTP/1.1 $status\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                        output.write(bytes)
                    }
                }
            }
        }
        try {
            val url = "http://127.0.0.1:${server.localPort}"
            sync.joinGameAsGuest(url, guest.name, "外寝").getOrThrow()
            val pending = async(Dispatchers.IO) { sync.dispatchAction(GameAction("lady_join", guest.id)) }
            assertTrue(arrived.await(4, TimeUnit.SECONDS))
            if (exitBeforeReply) sync.disconnectClient() else sync.pullFrom(url).getOrThrow()
            reply.countDown()
            val result = pending.await()
            if (exitBeforeReply) {
                assertTrue(result.isFailure)
                assertEquals(home, repo.state.value)
            } else {
                result.getOrThrow()
                assertEquals("较新的房间状态", repo.state.value.dormName)
                assertEquals(3L, repo.state.value.updatedAt)
            }
            assertEquals(home, DormRepository(file).state.value)
        } finally {
            reply.countDown()
            sync.shutdown()
            server.close()
            workers.shutdownNow()
        }
    }

    @Test fun returningGuestRejoinsTheirExistingSeat() = runBlocking {
        val hostRepo = seededRepo(File(folder.root, "host"))
        val host = LanSyncManager(hostRepo)
        val client = LanSyncManager(DormRepository(File(folder.root, "client")))
        try {
            val port = host.startHost(0, false).getOrThrow().substringAfterLast(':')
            val url = "http://127.0.0.1:$port"
            val guest = client.joinGameAsGuest(url, "朋友", "外寝").getOrThrow()
            client.dispatchAction(GameAction("lady_ready", guest.id)).getOrThrow()
            client.disconnectClient()
            assertEquals(guest, client.joinGameAsGuest(url, guest.name, "外寝").getOrThrow())
            assertEquals(listOf(guest.id), hostRepo.state.value.mp.lady.readyIds)
        } finally {
            client.shutdown()
            host.shutdown()
        }
    }

    @Test fun backgroundClientResumesPollingTheSameRoom() = runBlocking {
        val hostRepo = seededRepo(File(folder.root, "host"))
        val clientRepo = seededRepo(File(folder.root, "client"))
        val host = LanSyncManager(hostRepo)
        val client = LanSyncManager(clientRepo)
        try {
            val port = host.startHost(0, false).getOrThrow().substringAfterLast(':')
            client.setClientVisible(false)
            client.joinHost("http://127.0.0.1:$port").getOrThrow()
            val previousName = clientRepo.state.value.dormName
            hostRepo.renameDorm("房主的新名字")
            delay(1500)
            assertEquals(previousName, clientRepo.state.value.dormName)
            client.setClientVisible(true)
            withTimeout(5000) { clientRepo.state.first { it.dormName == "房主的新名字" } }
            assertEquals("房主的新名字", clientRepo.state.value.dormName)
        } finally {
            client.shutdown()
            host.shutdown()
        }
    }

    @Test fun freshPhoneCannotHostBeforeSetupCanPlayAsGuestAndCanOnboardByJoiningHost() = runBlocking {
        val hostRepo = DormRepository(File(folder.root, "leader.json"))
        val host = LanSyncManager(hostRepo)
        assertTrue(host.startHost(0, false).isFailure)
        assertNull(hostRepo.setupDorm("8栋203", "室长", listOf("室友B")))

        val freshFile = File(folder.root, "fresh.json")
        val freshRepo = DormRepository(freshFile)
        val freshSync = LanSyncManager(freshRepo)
        try {
            val port = host.startHost(0, false).getOrThrow().substringAfterLast(':')
            val url = "http://127.0.0.1:$port"

            // Cross-dorm guest mode before onboarding leaves fresh install un-onboarded on exit.
            freshSync.joinGameAsGuest(url, "隔壁小王", "外寝").getOrThrow()
            assertTrue(freshRepo.inGuestMode.value)
            freshRepo.toggleDarkMode(currentlyDark = false)
            assertFalse(freshFile.exists())
            freshSync.disconnectClient()
            assertFalse(freshRepo.state.value.onboarded)
            assertTrue(freshRepo.state.value.members.isEmpty())
            assertEquals(true, freshRepo.state.value.darkMode)
            assertFalse(freshFile.exists())

            // Same-dorm join completes onboarding and persists host's dorm locally.
            freshSync.joinHost(url).getOrThrow()
            assertTrue(freshRepo.state.value.onboarded)
            assertEquals("8栋203", freshRepo.state.value.dormName)
            assertEquals(listOf("室长", "室友B"), freshRepo.state.value.members.map { it.name })
            assertEquals(freshRepo.state.value, DormRepository(freshFile).state.value)
        } finally {
            freshSync.shutdown()
            host.shutdown()
        }
    }

    @Test fun leaderBroadcastInviteAllowsOneTapMemberJoinWithOrWithoutNickname() = runBlocking {
        val leaderRepo = DormRepository(File(folder.root, "leader_bcast.json"))
        val leaderSync = LanSyncManager(leaderRepo)
        assertNull(leaderRepo.setupDorm("9栋501", "室长小王"))

        val mate1File = File(folder.root, "mate1.json")
        val mate1Repo = DormRepository(mate1File)
        val mate1Sync = LanSyncManager(mate1Repo)

        val mate2Repo = DormRepository(File(folder.root, "mate2.json"))
        val mate2Sync = LanSyncManager(mate2Repo)

        val mate3Repo = DormRepository(File(folder.root, "mate3.json"))
        val mate3Sync = LanSyncManager(mate3Repo)

        try {
            val port = leaderSync.startInviteBroadcast(0, false).getOrThrow().substringAfterLast(':')
            assertTrue(leaderSync.invitingRoommates.value)
            val url = "http://127.0.0.1:$port"

            // Roommate 1 joins with a nickname -> registered permanently on host & auto-selected as activeMemberId.
            val m1 = mate1Sync.joinDormAsMember(url, "阿远").getOrThrow()
            assertEquals("阿远", m1.name)
            assertTrue(mate1Repo.state.value.onboarded)
            assertEquals(m1.id, mate1Repo.state.value.activeMemberId)
            assertEquals(listOf("室长小王", "阿远"), leaderRepo.state.value.members.map { it.name })
            assertEquals(mate1Repo.state.value, DormRepository(mate1File).state.value)

            // Roommate 2 taps 1-tap join with blank nickname -> auto-assigned unique name ("室友3").
            val m2 = mate2Sync.joinDormAsMember(url, "").getOrThrow()
            assertEquals("室友3", m2.name)
            assertEquals(m2.id, mate2Repo.state.value.activeMemberId)
            assertEquals(listOf("室长小王", "阿远", "室友3"), leaderRepo.state.value.members.map { it.name })

            // Roommate 3 enters an already-existing name -> claims existing seat without duplicating.
            val m3 = mate3Sync.joinDormAsMember(url, "阿远").getOrThrow()
            assertEquals(m1.id, m3.id)
            assertEquals(3, leaderRepo.state.value.members.size)

            leaderSync.stopInviteBroadcast()
            assertFalse(leaderSync.invitingRoommates.value)
            assertTrue(leaderSync.hosting.value)
        } finally {
            mate3Sync.shutdown()
            mate2Sync.shutdown()
            mate1Sync.shutdown()
            leaderSync.shutdown()
        }
    }
}
