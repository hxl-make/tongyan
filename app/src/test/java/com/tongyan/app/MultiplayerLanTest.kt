package com.tongyan.app

import com.tongyan.app.data.DormRepository
import com.tongyan.app.domain.MultiplayerEngine
import com.tongyan.app.model.DormState
import com.tongyan.app.model.GameAction
import com.tongyan.app.model.MAX_DORM_MEMBERS
import com.tongyan.app.sync.LanSyncManager
import com.tongyan.app.sync.QrCodeUtils
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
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

    private fun DormState.act(type: String, id: String = "m-1", p1: String = ""): DormState =
        MultiplayerEngine.apply(this, GameAction(type, id, p1 = p1), Random(1)).getOrThrow().first

    @Test
    fun duplicateStartCannotReplaceAnActiveRound() {
        val seed = tempRepo("start").state.value
        for (game in listOf("lady", "zjh", "uc", "rl", "mine", "bomb")) {
            val ready = seed.act("${game}_ready").act("${game}_ready", "m-2").act("${game}_ready", "m-3")
            val playing = ready.act("${game}_start")
            assertTrue(game, MultiplayerEngine.apply(playing, GameAction("${game}_start", "m-2")).isFailure)
        }
        val finished = seed.act("zjh_ready").act("zjh_ready", "m-2").act("zjh_start").act("zjh_fold")
        assertEquals("playing", finished.act("zjh_start").mp.zjh.phase)
    }

    @Test
    fun undercoverStartUsesSubmittedWordsAndHonoursAnExplicitlyEmptyForm() {
        val seed = tempRepo("words").state.value
        val ready = seed.act("uc_ready").act("uc_ready", "m-2").act("uc_ready", "m-3")
        val withOldWords = MultiplayerEngine.apply(ready, GameAction("uc_words", "m-1", "旧词甲", "旧词乙")).getOrThrow().first
        assertEquals("旧词甲", withOldWords.act("uc_start").mp.undercover.civWord)
        val custom = MultiplayerEngine.apply(withOldWords, GameAction("uc_start", "m-1", "新词甲", "新词乙", b1 = true)).getOrThrow().first
        assertEquals(setOf("新词甲", "新词乙"), custom.mp.undercover.wordsByMember.values.toSet())
        val cleared = MultiplayerEngine.apply(withOldWords, GameAction("uc_start", "m-1", b1 = true)).getOrThrow().first.mp.undercover
        assertEquals("", cleared.customCivWord)
        assertTrue((cleared.civWord to cleared.spyWord) in MultiplayerEngine.UNDERCOVER_PAIRS)
    }

    @Test
    fun blindVoteWaitsForAllPlayersUnlessRevealedEarly() {
        val seed = tempRepo("blind").state.value
        val twoVotes = seed.act("ml_vote", "m-1", "m-2").act("ml_vote", "m-2", "m-2")
        assertFalse(twoVotes.mp.mostLikely.revealed)
        val early = twoVotes.act("ml_reveal")
        assertTrue(early.mp.mostLikely.revealed)
        val allVotes = twoVotes.act("ml_vote", "m-3", "m-1").act("ml_vote", "m-4", "m-2")
        assertTrue(allVotes.mp.mostLikely.revealed)
        assertEquals(1, allVotes.gameHistory.size)
        assertTrue(MultiplayerEngine.apply(allVotes, GameAction("ml_reveal", "m-2")).isFailure)
    }

    @Test
    fun leaving789KeepsTheNextPlayersTurn() {
        val seed = tempRepo("dice789").state.value
        val playing = seed.act("dice_789_ready").act("dice_789_ready", "m-2").act("dice_789_ready", "m-3")
            .act("dice_789_roll")
        val afterFirstLeft = playing.act("dice_789_leave")
        assertEquals("阿远", afterFirstLeft.act("dice_789_roll", "m-2").mp.dice.dice789LastBy)
        val afterCurrentLeft = playing.act("dice_789_leave", "m-2")
        assertEquals("陈晨", afterCurrentLeft.act("dice_789_roll", "m-3").mp.dice.dice789LastBy)
    }

    @Test
    fun clearingGuestsFreesLobbySeatsWithoutInterruptingAPlayingGuest() {
        val repo = tempRepo("clear_guests")
        val guest = repo.registerGameGuest("访客甲", "隔壁").getOrThrow()
        repo.applyGameAction(GameAction("lady_join", guest.id)).getOrThrow()
        repo.applyGameAction(GameAction("mine_ready", guest.id)).getOrThrow()
        repo.applyGameAction(GameAction("mine_ready", "m-1")).getOrThrow()
        repo.applyGameAction(GameAction("mine_start", "m-1")).getOrThrow()
        assertNotNull(repo.clearGameGuests())
        assertEquals(guest.id, repo.state.value.gameGuests.single().id)
        assertEquals("playing", repo.state.value.mp.roulette.minePhase)
        repo.applyGameAction(GameAction("mine_reset", "m-1")).getOrThrow()
        assertNull(repo.clearGameGuests())
        assertTrue(repo.state.value.gameGuests.isEmpty())
        assertTrue(repo.state.value.mp.lady.playerIds.isEmpty())
        assertEquals(listOf("m-1"), repo.state.value.mp.roulette.minePlayerIds)
    }

    @Test
    fun olderSaveFreesMissingSeatsAndRecoversOnlyGamesThatRequireThem() {
        val repo = tempRepo("orphan")
        val guest = repo.registerGameGuest("访客乙", "隔壁").getOrThrow()
        val playing = repo.state.value.act("lady_join", guest.id)
            .act("bomb_ready", guest.id).act("bomb_ready", "m-1").act("bomb_start")
            .act("mine_ready", "m-1").act("mine_ready", "m-2").act("mine_start")
            .act("zjh_ready", guest.id).act("zjh_ready", "m-1").act("zjh_ready", "m-2").act("zjh_start")
            .act("zjh_fold", guest.id)
        val oldFile = File.createTempFile("tongyan_orphan", ".json").apply {
            deleteOnExit()
            writeText(Json.encodeToString(playing.copy(gameGuests = emptyList())))
        }
        val rooms = DormRepository(oldFile).state.value.mp
        assertTrue(rooms.lady.playerIds.isEmpty())
        assertEquals("lobby", rooms.bomb.phase)
        assertEquals(listOf("m-1"), rooms.bomb.playerIds)
        assertEquals("playing", rooms.zjh.phase)
        assertEquals(playing.mp.zjh.players, rooms.zjh.players)
        assertEquals(playing.mp.roulette, rooms.roulette)
    }

    @Test
    fun anonymousBoxReportsWhenFullAndAcceptsAgainAfterADraw() {
        val seed = tempRepo("full_box").state.value
        val full = (1..30).fold(seed) { state, number -> state.act("tipsy_add_anon", p1 = "问题$number") }
        assertTrue(MultiplayerEngine.apply(full, GameAction("tipsy_add_anon", "m-1", "再来一道")).isFailure)
        val afterDraw = MultiplayerEngine.apply(full, GameAction("tipsy_draw", "m-1", n1 = 3)).getOrThrow().first
        assertTrue("再来一道" in afterDraw.act("tipsy_add_anon", p1 = "再来一道").mp.tipsy.anonQuestions)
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

            clientSync.dispatchAction(GameAction("lady_rule", "m-2", " 新牌规 ", " 由室友指定 ", n1 = 3)).getOrThrow()
            assertEquals("新牌规", hostRepo.state.value.ladyRules["4"]?.title)
            assertEquals(hostRepo.state.value.ladyRules["4"], clientRepo.state.value.ladyRules["4"])
            assertTrue(clientSync.dispatchAction(GameAction("lady_rule", "m-2", "  ", n1 = 3)).isFailure)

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
            assertTrue(guestSync.dispatchAction(GameAction("lady_rule", guest.id, "新牌规", n1 = 3)).isFailure)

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
