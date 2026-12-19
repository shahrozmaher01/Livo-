package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.audio.VoiceEngine
import com.example.data.local.LivoDatabase
import com.example.data.model.*
import com.example.data.repository.LivoRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PlatformUpgradeSystemTest {

  private lateinit var context: Context
  private lateinit var database: LivoDatabase
  private lateinit var voiceEngine: VoiceEngine
  private lateinit var repository: LivoRepository
  private lateinit var officialUser: UserEntity

  @Before
  fun setup() {
    context = ApplicationProvider.getApplicationContext()
    database = Room.inMemoryDatabaseBuilder(context, LivoDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    voiceEngine = VoiceEngine(context)
    repository = LivoRepository(context, database, voiceEngine)

    runBlocking {
      var attempts = 0
      while (!repository.roomsInitialized.value && attempts < 60) {
        delay(25)
        attempts++
      }
      val master = UserEntity(
        id = "uid_official_master",
        livoId = SUPER_OFFICIAL_ADMIN_LIVO_ID,
        email = "official@livo.app",
        nickname = "Official Master",
        avatarUrl = "",
        role = UserRole.OFFICIAL,
        isVerified = true,
        profileCompleted = true,
        level = 100
      )
      database.userDao().insertUser(master)
      database.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = master.id, balance = 10_000_000L))
      repository.switchAccount(master.id)
      officialUser = master
    }
  }

  @After
  fun tearDown() {
    repository.leaveCurrentRoom()
    database.close()
  }

  private suspend fun createUser(name: String, livoId: Long, role: UserRole = UserRole.USER): UserEntity {
    val user = UserEntity(
      id = "usr_$livoId",
      livoId = livoId,
      email = "${name.lowercase().replace(" ", "_")}@livo.test",
      nickname = name,
      avatarUrl = "",
      role = role,
      profileCompleted = true,
      level = 10
    )
    database.userDao().insertUser(user)
    database.walletDao().insertOrUpdateWallet(CoinWalletEntity(userId = user.id, balance = 50_000L))
    return user
  }

  @Test
  fun testPermanentMyRoomCreateCloseAndReopenWithoutDuplicates() = runBlocking {
    val host = createUser("HostOwner", 20001001L)
    repository.switchAccount(host.id)

    // First attempt without fallbackTitle asks UI for Create My Room
    val missingTitleRes = repository.openOrCreateMyRoom()
    assertTrue(missingTitleRes.isFailure)
    assertEquals("CREATE_MY_ROOM_REQUIRED", missingTitleRes.exceptionOrNull()?.message)

    // Create permanent My Room
    val createdRoom = repository.openOrCreateMyRoom(
      fallbackTitle = "HostOwner Lounge",
      category = RoomCategory.MUSIC
    ).getOrThrow()
    val updatedUser = database.userDao().getUserById(host.id)!!
    assertEquals(createdRoom.id, updatedUser.ownedRoomId)
    assertTrue(createdRoom.isActive)

    // Close the room cleanly
    repository.closeRoom(createdRoom.id)
    val closed = database.roomDao().getRoomById(createdRoom.id)!!
    assertFalse(closed.isActive)
    assertEquals("CLOSED", closed.status)

    // Reopening My Room reuses the exact same permanent room ID without duplicating
    val reopenedRoom = repository.openOrCreateMyRoom().getOrThrow()
    assertEquals(createdRoom.id, reopenedRoom.id)
    assertTrue(reopenedRoom.isActive)
    assertEquals("ACTIVE", reopenedRoom.status)

    val allOwnedRooms = database.roomDao().getAllRooms().filter { it.ownerId == host.id }
    assertEquals(1, allOwnedRooms.size)
  }

  @Test
  fun testFollowRoomLiveFirstSortingAndRecentRoomsCapAndClear() = runBlocking {
    val viewer = createUser("RoomViewer", 20001002L)
    val ownerA = createUser("OwnerA", 20001003L)
    val ownerB = createUser("OwnerB", 20001004L)

    val offlineRoom = RoomEntity(
      id = "room_follow_offline",
      roomNumber = 800101L,
      ownerId = ownerA.id,
      ownerLivoId = ownerA.livoId,
      ownerName = ownerA.nickname,
      ownerAvatar = "",
      coverUrl = "",
      backgroundUrl = "",
      title = "Chill Offline Room",
      category = RoomCategory.CHAT,
      isActive = false,
      status = "CLOSED",
      listenersCount = 0
    )
    val liveRoom = RoomEntity(
      id = "room_follow_live",
      roomNumber = 800102L,
      ownerId = ownerB.id,
      ownerLivoId = ownerB.livoId,
      ownerName = ownerB.nickname,
      ownerAvatar = "",
      coverUrl = "",
      backgroundUrl = "",
      title = "Party Live Room",
      category = RoomCategory.KARAOKE,
      isActive = true,
      status = "ACTIVE",
      listenersCount = 5
    )
    database.roomDao().insertRoom(offlineRoom)
    database.roomDao().insertRoom(liveRoom)

    repository.switchAccount(viewer.id)
    // Follow offline room later so its timestamp is newer, yet LIVE room must still sort first
    repository.followRoom(liveRoom).getOrThrow()
    delay(15)
    repository.followRoom(offlineRoom).getOrThrow()

    assertTrue(repository.observeIsFollowingRoom(liveRoom.id).first())
    val followedList = repository.observeFollowedRoomsWithDetails(viewer.id).first()
    assertEquals(2, followedList.size)
    assertEquals(liveRoom.id, followedList.first().roomId)
    assertTrue(followedList.first().isLive)
    assertFalse(followedList[1].isLive)

    repository.unfollowRoom(offlineRoom.id).getOrThrow()
    assertFalse(repository.observeIsFollowingRoom(offlineRoom.id).first())
    assertEquals(1, repository.observeFollowedRoomsWithDetails(viewer.id).first().size)

    // Record 25 recent room visits -> deduplicate & cap at 20 latest
    val roomsBatch = (1..25).map { idx ->
      RoomEntity(
        id = "recent_room_$idx",
        roomNumber = 810000L + idx,
        ownerId = ownerA.id,
        ownerLivoId = ownerA.livoId,
        ownerName = ownerA.nickname,
        ownerAvatar = "",
        coverUrl = "",
        backgroundUrl = "",
        title = "Recent Room $idx",
        category = RoomCategory.CHAT,
        isActive = true,
        status = "ACTIVE",
        listenersCount = 2
      ).also { database.roomDao().insertRoom(it) }
    }
    roomsBatch.forEach { r ->
      repository.recordRecentRoomVisit(r)
      delay(3)
    }

    val recent20 = repository.observeRecentRoomsWithDetails(viewer.id).first()
    assertEquals(20, recent20.size)
    assertEquals("recent_room_25", recent20.first().roomId)

    // Revisiting recent_room_10 moves it to the top without creating duplicates
    delay(5)
    repository.recordRecentRoomVisit(roomsBatch[9])
    val afterRevisit = repository.observeRecentRoomsWithDetails(viewer.id).first()
    assertEquals(20, afterRevisit.size)
    assertEquals("recent_room_10", afterRevisit.first().roomId)
    assertEquals(1, afterRevisit.count { it.roomId == "recent_room_10" })

    // Clear history
    repository.clearRecentRooms().getOrThrow()
    assertTrue(repository.observeRecentRoomsWithDetails(viewer.id).first().isEmpty())
  }

  @Test
  fun testRoomMusicRbacAndPlaybackDriftCalculation() = runBlocking {
    val host = createUser("MusicHost", 20002001L)
    val guest = createUser("MusicGuest", 20002002L)
    repository.switchAccount(host.id)
    val room = repository.openOrCreateMyRoom("Music Lounge", RoomCategory.MUSIC).getOrThrow()

    val track = RoomMusicTrackEntity(
      songId = "song_test_1",
      title = "Livo Midnight Beat",
      artistName = "DJ Livo",
      audioUrl = "",
      durationMs = 120_000L
    )
    database.roomMusicDao().upsertTrack(track)

    // All active-room participants can access room music; banned users and closed rooms cannot
    repository.switchAccount(guest.id)
    assertTrue(repository.roomMusic.canControlMusic(room, null, guest))
    assertFalse(repository.roomMusic.canControlMusic(room, null, guest.copy(isBanned = true)))
    assertFalse(repository.roomMusic.canControlMusic(room.copy(isActive = false, status = "CLOSED"), null, guest))

    // Host can still manage authorized controller records
    repository.switchAccount(host.id)
    repository.roomMusic.grantMusicControl(room, guest.id).getOrThrow()
    val stateAfterGrant = database.roomMusicDao().getMusicState(room.id)
    assertTrue(repository.roomMusic.canControlMusic(room, stateAfterGrant, guest))

    // Guest can now start track
    repository.switchAccount(guest.id)
    repository.roomMusic.playTrack(room, track).getOrThrow()
    val playingState = database.roomMusicDao().getMusicState(room.id)!!
    assertEquals("PLAYING", playingState.playbackStatus)
    assertEquals(track.songId, playingState.songId)

    // Drift calculation matches anchor + elapsed clamped to duration
    val expectedAt5s = repository.roomMusic.computeExpectedPlaybackPosition(
      state = playingState.copy(playbackPositionMs = 10_000L, startedAtMs = 1_000_000L),
      nowMs = 1_005_000L
    )
    assertEquals(15_000L, expectedAt5s)
    val clamped = repository.roomMusic.computeExpectedPlaybackPosition(
      state = playingState.copy(playbackPositionMs = 110_000L, startedAtMs = 1_000_000L, durationMs = 120_000L),
      nowMs = 1_030_000L
    )
    assertEquals(120_000L, clamped)

    // Host revokes guest from authorized controllers list; active non-banned participants still retain room music access
    repository.switchAccount(host.id)
    repository.roomMusic.revokeMusicControl(room, guest.id).getOrThrow()
    val stateAfterRevoke = database.roomMusicDao().getMusicState(room.id)
    assertFalse(repository.roomMusic.parseAuthorizedControllers(stateAfterRevoke).contains(guest.id))
    assertTrue(repository.roomMusic.canControlMusic(room, stateAfterRevoke, guest))
  }

  @Test
  fun testPanelInvitationLifecycleVipCeilingsAndSuperOfficialOverride() = runBlocking {
    val bdCandidate = createUser("BDCandidate", 20003001L)
    val superAdminCandidate = createUser("SuperAdminCand", 20003002L)
    val cancelTarget = createUser("CancelTarget", 20003003L)
    val vipRecipient = createUser("VipRecipient", 20003004L)

    // Official sends BD invitation -> target accepts -> panel activates with role BD
    repository.switchAccount(officialUser.id)
    val bdInv = repository.enterprise.sendPanelInvitation(
      targetLivoId = bdCandidate.livoId,
      panelType = PanelType.BD,
      requestedPermissions = setOf(EnterprisePermission.VIEW, EnterprisePermission.CREATE),
      durationDays = 30,
      note = "Welcome BD"
    ).getOrThrow()
    assertEquals("PENDING", bdInv.status)

    repository.switchAccount(bdCandidate.id)
    repository.enterprise.respondToPanelInvitation(bdInv.invitationId, accept = true).getOrThrow()
    val updatedBd = database.userDao().getUserById(bdCandidate.id)!!
    assertEquals(UserRole.BD, updatedBd.role)
    assertEquals(3, repository.vip.getMaxVipLevelAllowedForActor(updatedBd))

    // BD ceiling blocks VIP 4, allows VIP 3
    val bdVip4 = repository.vip.adminAssignOrExtendVip(vipRecipient.livoId, vipLevel = 4, durationDays = 7, reason = "Over cap")
    assertTrue(bdVip4.isFailure)
    val bdVip3 = repository.vip.adminAssignOrExtendVip(vipRecipient.livoId, vipLevel = 3, durationDays = 7, reason = "Within BD cap")
    assertTrue(bdVip3.isSuccess)

    // Official grants Super Admin -> default ceiling is 4
    repository.switchAccount(officialUser.id)
    val saInv = repository.enterprise.sendPanelInvitation(
      targetLivoId = superAdminCandidate.livoId,
      panelType = PanelType.SUPER_ADMIN,
      requestedPermissions = setOf(EnterprisePermission.VIEW, EnterprisePermission.EDIT),
      durationDays = 30
    ).getOrThrow()

    repository.switchAccount(superAdminCandidate.id)
    repository.enterprise.respondToPanelInvitation(saInv.invitationId, accept = true).getOrThrow()
    val updatedSa = database.userDao().getUserById(superAdminCandidate.id)!!
    assertEquals(4, repository.vip.getMaxVipLevelAllowedForActor(updatedSa))
    assertTrue(repository.vip.adminAssignOrExtendVip(vipRecipient.livoId, vipLevel = 6, durationDays = 7, reason = "No override yet").isFailure)

    // Super Official grants VIP 1..7 override to Super Admin
    repository.switchAccount(officialUser.id)
    repository.enterprise.setAdminVipCeilingOverride(updatedSa.livoId, maxVipLevel = 7).getOrThrow()
    repository.switchAccount(updatedSa.id)
    assertEquals(7, repository.vip.getMaxVipLevelAllowedForActor(updatedSa))
    assertTrue(repository.vip.adminAssignOrExtendVip(vipRecipient.livoId, vipLevel = 7, durationDays = 7, reason = "Override approved").isSuccess)

    // Pending invitation cancellation by Official
    repository.switchAccount(officialUser.id)
    val pendingToCancel = repository.enterprise.sendPanelInvitation(
      targetLivoId = cancelTarget.livoId,
      panelType = PanelType.COIN_RESELLER,
      requestedPermissions = setOf(EnterprisePermission.VIEW),
      durationDays = 30,
      coinAllocationLimit = 100_000L
    ).getOrThrow()
    repository.enterprise.cancelPanelInvitation(pendingToCancel.invitationId).getOrThrow()
    val cancelled = database.enterpriseUpgradeDao().getInvitationById(pendingToCancel.invitationId)!!
    assertEquals("CANCELLED", cancelled.status)
  }

  @Test
  fun testFiveDigitAgencyCodeEditProfileAndHostLeaveRules() = runBlocking {
    val agencyOwner = createUser("AgencyBoss", 20004001L)
    val hostMember = createUser("AgencyHost", 20004002L)

    repository.switchAccount(officialUser.id)
    val agInv = repository.enterprise.sendPanelInvitation(
      targetLivoId = agencyOwner.livoId,
      panelType = PanelType.AGENCY,
      requestedPermissions = setOf(EnterprisePermission.VIEW, EnterprisePermission.CREATE),
      durationDays = 90,
      agencyName = "Royal Voices",
      regionCountryCode = "US"
    ).getOrThrow()

    assertTrue(
      "Expected 5-digit numeric agency code, got '${agInv.agencyCode}'",
      Regex("^[0-9]{5}$").matches(agInv.agencyCode)
    )

    repository.switchAccount(agencyOwner.id)
    repository.enterprise.respondToPanelInvitation(agInv.invitationId, accept = true).getOrThrow()
    val agency = database.socialDao().getAgencyByCode(agInv.agencyCode)!!
    assertEquals(5, agency.agencyCode.length)
    assertTrue(agency.agencyCode.all { it.isDigit() })

    // Owner edits agency profile
    val edited = repository.enterprise.editAgencyProfile(
      agencyId = agency.id,
      newName = "Royal Voices Global",
      newLogoUrl = "https://livo.cdn/royal_logo.png",
      newDescription = "Top global voice creators"
    ).getOrThrow()
    assertEquals("Royal Voices Global", edited.name)
    assertEquals("https://livo.cdn/royal_logo.png", edited.logoUrl)
    assertEquals("Top global voice creators", edited.description)

    // Owner is blocked from leaving own agency
    val ownerLeaveRes = repository.enterprise.leaveAgencyAsHost(agency.id)
    assertTrue(ownerLeaveRes.isFailure)

    // Regular user joins via 5-digit code and then leaves cleanly
    repository.switchAccount(hostMember.id)
    repository.joinAgency(agency.agencyCode).getOrThrow()
    val joinedCount = database.socialDao().getAgencyById(agency.id)!!.totalMembers
    assertTrue(joinedCount >= 2)
    assertNotNull(database.socialDao().getUserAgencyMembership(hostMember.id))

    repository.enterprise.leaveAgencyAsHost(agency.id).getOrThrow()
    assertNull(database.socialDao().getUserAgencyMembership(hostMember.id))
    assertEquals(joinedCount - 1, database.socialDao().getAgencyById(agency.id)!!.totalMembers)
  }

  @Test
  fun testExpiredBannerPruningDeletesOnlyExpiredBanners() = runBlocking {
    val now = System.currentTimeMillis()
    val expired = HomeBannerEntity(
      id = "banner_expired_1",
      title = "Ended Promo",
      startTime = now - 200_000L,
      endTime = now - 5_000L,
      isEnabled = true
    )
    val active = HomeBannerEntity(
      id = "banner_active_1",
      title = "Live Promo",
      startTime = now - 60_000L,
      endTime = now + 3_600_000L,
      isEnabled = true
    )
    val perpetual = HomeBannerEntity(
      id = "banner_perpetual_1",
      title = "Always On",
      startTime = now - 60_000L,
      endTime = Long.MAX_VALUE,
      isEnabled = true
    )
    database.growthAndBannerDao().upsertBanner(expired)
    database.growthAndBannerDao().upsertBanner(active)
    database.growthAndBannerDao().upsertBanner(perpetual)

    val pruned = repository.banners.pruneExpiredBanners(now)
    assertEquals(1, pruned)
    val remainingIds = repository.banners.observeAllBanners().first().map { it.id }.toSet()
    assertFalse(remainingIds.contains(expired.id))
    assertTrue(remainingIds.contains(active.id))
    assertTrue(remainingIds.contains(perpetual.id))
  }

  @Test
  fun testLivoReelMutualFriendShareOwnershipDeleteAndOfficialModerationLog() = runBlocking {
    val creator = createUser("ReelCreator", 20005001L)
    val mutualFriend = createUser("MutualFriend", 20005002L)
    val stranger = createUser("Stranger", 20005003L)

    // Establish mutual follow between creator and mutualFriend
    repository.switchAccount(creator.id)
    repository.toggleFollow(mutualFriend.id)
    repository.switchAccount(mutualFriend.id)
    repository.toggleFollow(creator.id)

    repository.switchAccount(creator.id)
    val mutuals = repository.observeMutualFriends().first()
    assertEquals(listOf(mutualFriend.id), mutuals.map { it.id })

    val reel1 = ReelEntity(
      id = "reel_test_own",
      creatorId = creator.id,
      creatorName = creator.nickname,
      caption = "Sunset studio session",
      mediaType = "IMAGE"
    )
    val reel2 = ReelEntity(
      id = "reel_test_mod",
      creatorId = creator.id,
      creatorName = creator.nickname,
      caption = "Flagged post for moderation",
      mediaType = "VIDEO"
    )
    database.mediaStoriesDao().upsertReel(reel1)
    database.mediaStoriesDao().upsertReel(reel2)

    // Share reel1 to mutual friend -> sends PM + increments share counter
    val sharedCount = repository.shareReelToMutualFriends(reel1, listOf(mutualFriend.id)).getOrThrow()
    assertEquals(1, sharedCount)
    assertEquals(1L, database.mediaStoriesDao().getReelById(reel1.id)!!.sharesCount)

    // Non-creator cannot delete someone else's reel
    repository.switchAccount(stranger.id)
    assertTrue(repository.deleteOwnReel(reel1.id).isFailure)
    assertNotNull(database.mediaStoriesDao().getReelById(reel1.id))

    // Creator deletes own reel
    repository.switchAccount(creator.id)
    repository.deleteOwnReel(reel1.id).getOrThrow()
    assertNull(database.mediaStoriesDao().getReelById(reel1.id))

    // Official deletes reel2 via moderation with mandatory reason -> audit log recorded
    repository.switchAccount(officialUser.id)
    repository.enterprise.moderateDeleteReel(reel2.id, "Policy violation test").getOrThrow()
    assertNull(database.mediaStoriesDao().getReelById(reel2.id))

    val logs = repository.enterprise.observeReelModerationLogs().first()
    val logEntry = logs.firstOrNull { it.reelId == reel2.id }
    assertNotNull(logEntry)
    assertEquals("Policy violation test", logEntry!!.reason)
    assertEquals("DELETE", logEntry.action)
  }
}
