package com.tongyan.app

import com.tongyan.app.data.DormRepository
import com.tongyan.app.domain.MultiplayerEngine
import com.tongyan.app.model.GameAction
import com.tongyan.app.model.MAX_DORM_MEMBERS
import com.tongyan.app.sync.LanSyncManager
import com.tongyan.app.sync.QrCodeUtils
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.random.Random

class MultiplayerLanTest {

    private fun tempRepo(tag: String): DormRepository {
        val f = File.createTempFile("tongyan_$tag", ".json").apply {
            delete()
            deleteOnExit()
        }
        return DormRepository(f)
    }

    @Test
    fun twoPhoneHttpLadyCardRequiresAllReadyAndEnforcesOwnTurn() = runBlocking {
        val hostRepo = tempRepo("host_lady")
        val clientRepo = tempRepo("client_lady")
        val hostSync = LanSyncManager(hostRepo)
        val clientSync = LanSyncManager(clientRepo)

        try {
            val addr = hostSync.startHost(port = 0, enableUdpBeacon = false).getOrThrow()
            val port = addr.substringAfterLast(":").toInt()
            clientSync.joinHost("http://127.0.0.1:$port").getOrThrow()
            clientRepo.switchActiveMember("m-2")

            // Both join, only 小禾 clicks ready -> CANNOT start until 阿远 ALSO clicks ready!
            assertTrue(hostSync.dispatchAction(GameAction("lady_ready", "m-1")).isSuccess)
            assertTrue(clientSync.dispatchAction(GameAction("lady_join", "m-2")).isSuccess)
            val notAllReady = hostSync.dispatchAction(GameAction("lady_start", "m-1"))
            assertTrue(notAllReady.isFailure)
            assertTrue(notAllReady.exceptionOrNull()?.message.orEmpty().contains("确认准备"))

            // 阿远 clicks ready on Client phone -> now ALL READY -> start succeeds!
            assertTrue(clientSync.dispatchAction(GameAction("lady_ready", "m-2")).isSuccess)
            assertTrue(hostSync.dispatchAction(GameAction("lady_start", "m-1")).isSuccess)

            // Turn is 小禾 (m-1): 阿远 trying to draw on 小禾's turn MUST be rejected!
            assertTrue(clientSync.dispatchAction(GameAction("lady_draw", "m-2")).isFailure)

            // 小禾 draws her own card -> Client phone pulls and sees 小禾's exact card!
            assertTrue(hostSync.dispatchAction(GameAction("lady_draw", "m-1")).isSuccess)
            val drawnByHost = hostRepo.state.value.mp.lady.lastCard
            assertNotNull(drawnByHost)

            clientSync.pullFrom("http://127.0.0.1:$port").getOrThrow()
            val seenByClient = clientRepo.state.value.mp.lady
            assertEquals("小禾", seenByClient.lastDrawerName)
            assertEquals(drawnByHost, seenByClient.lastCard)
            assertEquals("m-2", seenByClient.currentTurnId())

            // Now turn is 阿远 -> 小禾 rejected, 阿远 draws cleanly over HTTP
            assertTrue(hostSync.dispatchAction(GameAction("lady_draw", "m-1")).isFailure)
            assertTrue(clientSync.dispatchAction(GameAction("lady_draw", "m-2")).isSuccess)
            assertEquals("阿远", hostRepo.state.value.mp.lady.lastDrawerName)
        } finally {
            clientSync.shutdown()
            hostSync.shutdown()
        }
    }

    @Test
    fun undercoverRequiresThreeReadyDealsPrivateWordsAndTalliesVotes() {
        val repo = tempRepo("uc")
        var st = repo.state.value

        st = MultiplayerEngine.apply(st, GameAction("uc_ready", "m-1"), Random(1)).getOrThrow().first
        st = MultiplayerEngine.apply(st, GameAction("uc_ready", "m-2"), Random(1)).getOrThrow().first
        assertTrue(MultiplayerEngine.apply(st, GameAction("uc_start", "m-1"), Random(1)).isFailure)

        st = MultiplayerEngine.apply(st, GameAction("uc_join", "m-3"), Random(1)).getOrThrow().first
        assertTrue(MultiplayerEngine.apply(st, GameAction("uc_start", "m-1"), Random(1)).isFailure)

        st = MultiplayerEngine.apply(st, GameAction("uc_ready", "m-3"), Random(1)).getOrThrow().first
        st = MultiplayerEngine.apply(st, GameAction("uc_start", "m-1"), Random(1)).getOrThrow().first

        val uc = st.mp.undercover
        assertEquals("playing", uc.phase)
        assertEquals(3, uc.wordsByMember.size)
        val spyId = uc.spyId
        assertEquals(uc.spyWord, uc.wordsByMember[spyId])

        for (voter in listOf("m-1", "m-2", "m-3")) {
            st = MultiplayerEngine.apply(st, GameAction("uc_vote", voter, p1 = spyId), Random(1)).getOrThrow().first
        }
        assertEquals("finished", st.mp.undercover.phase)
        assertTrue(st.mp.undercover.winnerBanner.contains("平民胜利"))
    }

    @Test
    fun zhajinhuaRequiresAllReadyEnforcesTurnAndPrivatePeek() {
        val repo = tempRepo("zjh")
        var st = repo.state.value
        st = MultiplayerEngine.apply(st, GameAction("zjh_ready", "m-1"), Random(2)).getOrThrow().first
        st = MultiplayerEngine.apply(st, GameAction("zjh_join", "m-2"), Random(2)).getOrThrow().first
        assertTrue(MultiplayerEngine.apply(st, GameAction("zjh_start", "m-1"), Random(2)).isFailure)

        st = MultiplayerEngine.apply(st, GameAction("zjh_ready", "m-2"), Random(2)).getOrThrow().first
        st = MultiplayerEngine.apply(st, GameAction("zjh_start", "m-1"), Random(2)).getOrThrow().first

        assertTrue(MultiplayerEngine.apply(st, GameAction("zjh_call", "m-2"), Random(2)).isFailure)

        st = MultiplayerEngine.apply(st, GameAction("zjh_peek", "m-1"), Random(2)).getOrThrow().first
        assertTrue(st.mp.zjh.players.first { it.memberId == "m-1" }.peeked)
        assertFalse(st.mp.zjh.players.first { it.memberId == "m-2" }.peeked)

        st = MultiplayerEngine.apply(st, GameAction("zjh_call", "m-1"), Random(2)).getOrThrow().first
        assertEquals("m-2", st.mp.zjh.currentTurnMemberId())
    }

    @Test
    fun anonymousWallAndGameBoxStoreZeroAuthorIdentity() {
        val repo = tempRepo("anon")
        assertNull(repo.addAnonymousPost("💛 匿名夸夸", "谢谢室友顺手帮我拿快递！"))
        val post = repo.state.value.anonymousPosts.first()
        assertTrue(post.alias.startsWith("匿名"))
        assertFalse(post.alias.contains("小禾"))
        repo.reactAnonymousPost(post.id, "hug")
        assertEquals(1, repo.state.value.anonymousPosts.first().hugs)

        var st = repo.state.value
        st = MultiplayerEngine.apply(st, GameAction("tipsy_add_anon", "m-1", p1 = "大学最社死的一次？"), Random(3)).getOrThrow().first
        assertEquals(1, st.mp.tipsy.anonQuestions.size)
        st = MultiplayerEngine.apply(st, GameAction("tipsy_draw", "m-2", n1 = 3), Random(3)).getOrThrow().first
        assertTrue(st.mp.tipsy.currentCard.contains("大学最社死的一次"))
        assertEquals(0, st.mp.tipsy.anonQuestions.size)

        st = MultiplayerEngine.apply(st, GameAction("ml_add_prompt", "m-1", p1 = "今年脱单？"), Random(3)).getOrThrow().first
        assertTrue(st.mp.mostLikely.isAnonPrompt)
        assertEquals("谁最可能今年脱单？", st.mp.mostLikely.prompt)
    }

    @Test
    fun dormSupportsUpTo20Members() {
        val repo = tempRepo("max20")
        assertEquals(20, MAX_DORM_MEMBERS)
        // Starts with 4 seeded roommates -> add 16 more to reach 20
        for (i in 5..20) {
            assertNull(repo.addMember("室友$i"))
        }
        assertEquals(20, repo.state.value.members.size)
        // 21st member cleanly rejected
        val err = repo.addMember("室友21")
        assertNotNull(err)
        assertTrue(err!!.contains("20"))
    }

    @Test
    fun crossDormGuestScansQrJoinsPlaysAndPreservesOwnDorm() = runBlocking {
        val hostRepo = tempRepo("host_6402")
        val guestRepo = tempRepo("guest_3201")
        guestRepo.renameDorm("3栋201")
        val hostSync = LanSyncManager(hostRepo)
        val guestSync = LanSyncManager(guestRepo)

        try {
            val addr = hostSync.startHost(port = 0, enableUdpBeacon = false).getOrThrow()
            val port = addr.substringAfterLast(":").toInt()
            val inviteUrl = QrCodeUtils.buildInviteUrl("http://127.0.0.1:$port", "lady", "6栋402")
            val parsed = QrCodeUtils.parseInvitePayload(inviteUrl)
            assertNotNull(parsed)
            assertEquals("lady", parsed!!.gameRoute)
            assertEquals("6栋402", parsed.dormLabel)

            // Verify embedded browser Guest Web Client at GET /play responds 200 HTML
            val conn = (URL(inviteUrl).openConnection() as HttpURLConnection).apply { requestMethod = "GET" }
            assertEquals(200, conn.responseCode)
            val html = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            assertTrue(html.contains("扫码跨寝加入游戏"))
            conn.disconnect()

            // Cross-dorm guest joins Host game room without touching host's permanent dorm members
            val guest = guestSync.joinGameAsGuest(parsed.baseUrl, "隔壁阿杰", "3栋201").getOrThrow()
            assertTrue(guestRepo.inGuestMode.value)
            assertEquals(4, hostRepo.state.value.members.size) // Permanent dorm untouched!
            assertEquals(1, hostRepo.state.value.gameGuests.size)

            // Both host (小禾) and cross-dorm guest (隔壁阿杰) ready up and play 小姐牌
            assertTrue(hostSync.dispatchAction(GameAction("lady_ready", "m-1")).isSuccess)
            assertTrue(guestSync.dispatchAction(GameAction("lady_ready", guest.id)).isSuccess)
            assertTrue(hostSync.dispatchAction(GameAction("lady_start", "m-1")).isSuccess)
            assertTrue(hostSync.dispatchAction(GameAction("lady_draw", "m-1")).isSuccess)
            assertTrue(guestSync.dispatchAction(GameAction("lady_draw", guest.id)).isSuccess)
            assertEquals("隔壁阿杰", hostRepo.state.value.mp.lady.lastDrawerName)

            // Leaving guest room restores guest's own dorm (3栋201) intact!
            guestSync.disconnectClient()
            assertFalse(guestRepo.inGuestMode.value)
            assertEquals("3栋201", guestRepo.state.value.dormName)
        } finally {
            guestSync.shutdown()
            hostSync.shutdown()
        }
    }
}
