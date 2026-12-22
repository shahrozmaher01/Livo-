package com.example.data.local

import androidx.room.*
import com.example.data.model.*
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
  @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
  suspend fun getUserById(userId: String): UserEntity?

  @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
  fun observeUserById(userId: String): Flow<UserEntity?>

  @Query("SELECT * FROM users WHERE livoId = :livoId LIMIT 1")
  suspend fun getUserByLivoId(livoId: Long): UserEntity?

  @Query("SELECT * FROM users WHERE email = :email LIMIT 1")
  suspend fun getUserByEmail(email: String): UserEntity?

  @Query("SELECT * FROM users WHERE googleSubId = :subId LIMIT 1")
  suspend fun getUserByGoogleSubId(subId: String): UserEntity?

  @Query("SELECT * FROM users WHERE phoneNumber = :phoneE164 LIMIT 1")
  suspend fun getUserByPhoneNumber(phoneE164: String): UserEntity?

  @Query("SELECT * FROM users WHERE livoId = :livoId OR nickname LIKE '%' || :query || '%' LIMIT 30")
  suspend fun searchUsers(livoId: Long, query: String): List<UserEntity>

  @Query("SELECT * FROM users ORDER BY level DESC LIMIT 50")
  fun observeAllUsers(): Flow<List<UserEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertUser(user: UserEntity)

  @Update
  suspend fun updateUser(user: UserEntity)

  @Query("DELETE FROM users WHERE id = :userId")
  suspend fun deleteUser(userId: String)

  @Query("DELETE FROM users WHERE email = :email")
  suspend fun deleteUserByEmail(email: String)

  @Query("SELECT COUNT(*) FROM follows WHERE followerId = :followerId AND followingId = :followingId")
  suspend fun isFollowing(followerId: String, followingId: String): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertFollow(follow: FollowEntity)

  @Query("DELETE FROM follows WHERE followerId = :followerId AND followingId = :followingId")
  suspend fun deleteFollow(followerId: String, followingId: String)

  @Query("SELECT COUNT(*) FROM follows WHERE followerId = :userId")
  suspend fun getFollowingCount(userId: String): Int

  @Query("SELECT COUNT(*) FROM follows WHERE followingId = :userId")
  suspend fun getFollowersCount(userId: String): Int

  @Query("SELECT * FROM users ORDER BY role DESC, level DESC")
  fun observeAllUsersFull(): Flow<List<UserEntity>>

  @Query("SELECT * FROM users WHERE CAST(livoId AS TEXT) LIKE '%' || :query || '%' OR LOWER(nickname) LIKE '%' || LOWER(:query) || '%' OR LOWER(email) LIKE '%' || LOWER(:query) || '%' ORDER BY level DESC LIMIT 50")
  suspend fun searchUsersComprehensive(query: String): List<UserEntity>

  @Query("SELECT u.* FROM users u INNER JOIN follows f ON u.id = f.followerId WHERE f.followingId = :userId ORDER BY f.createdAt DESC")
  suspend fun getFollowersList(userId: String): List<UserEntity>

  @Query("SELECT u.* FROM users u INNER JOIN follows f ON u.id = f.followingId WHERE f.followerId = :userId ORDER BY f.createdAt DESC")
  suspend fun getFollowingList(userId: String): List<UserEntity>

  @Query("UPDATE users SET followersCount = :followersCount, followingCount = :followingCount WHERE id = :userId")
  suspend fun updateSocialCounts(userId: String, followersCount: Int, followingCount: Int)

  @Query("SELECT COUNT(*) FROM follows WHERE followerId = :userId")
  fun observeFollowingCount(userId: String): Flow<Int>

  @Query("SELECT COUNT(*) FROM follows WHERE followingId = :userId")
  fun observeFollowersCount(userId: String): Flow<Int>

  @Query(
    """
    SELECT u.* FROM users u
    WHERE u.id != :userId
      AND EXISTS (SELECT 1 FROM follows f1 WHERE f1.followerId = :userId AND f1.followingId = u.id)
      AND EXISTS (SELECT 1 FROM follows f2 WHERE f2.followerId = u.id AND f2.followingId = :userId)
    ORDER BY u.isOnline DESC, u.nickname ASC
    """
  )
  fun observeMutualFriends(userId: String): Flow<List<UserEntity>>

  @Query(
    """
    SELECT CASE WHEN (
      EXISTS (SELECT 1 FROM follows f1 WHERE f1.followerId = :uidA AND f1.followingId = :uidB)
      AND EXISTS (SELECT 1 FROM follows f2 WHERE f2.followerId = :uidB AND f2.followingId = :uidA)
    ) THEN 1 ELSE 0 END
    """
  )
  suspend fun isMutualFriend(uidA: String, uidB: String): Int

  @Query("SELECT * FROM follows WHERE followerId = :userId")
  suspend fun getFollowingRows(userId: String): List<FollowEntity>

  @Query("SELECT followingId FROM follows WHERE followerId = :userId")
  fun observeFollowingIds(userId: String): Flow<List<String>>

  @Query("SELECT * FROM follows WHERE followingId = :userId")
  suspend fun getFollowerRows(userId: String): List<FollowEntity>

  @Query("UPDATE users SET ownedRoomId = :roomId WHERE id = :userId")
  suspend fun updateOwnedRoomId(userId: String, roomId: String?)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertProfileVisit(visit: ProfileVisitEntity)

  @Query("SELECT * FROM profile_visits WHERE id = :id LIMIT 1")
  suspend fun getProfileVisitById(id: String): ProfileVisitEntity?

  @Query("SELECT * FROM profile_visits WHERE profileUserId = :profileUserId ORDER BY visitedAt DESC LIMIT :limit OFFSET :offset")
  suspend fun getProfileVisitsPaged(profileUserId: String, limit: Int, offset: Int): List<ProfileVisitEntity>

  @Query("SELECT * FROM profile_visits WHERE profileUserId = :profileUserId ORDER BY visitedAt DESC LIMIT 150")
  fun observeProfileVisits(profileUserId: String): Flow<List<ProfileVisitEntity>>

  @Query("SELECT COUNT(*) FROM profile_visits WHERE profileUserId = :profileUserId")
  fun observeUniqueVisitorsCount(profileUserId: String): Flow<Int>

  @Query("SELECT u.* FROM users u INNER JOIN follows f ON u.id = f.followerId WHERE f.followingId = :userId ORDER BY f.createdAt DESC LIMIT :limit OFFSET :offset")
  suspend fun getFollowersPaged(userId: String, limit: Int, offset: Int): List<UserEntity>

  @Query("SELECT u.* FROM users u INNER JOIN follows f ON u.id = f.followingId WHERE f.followerId = :userId ORDER BY f.createdAt DESC LIMIT :limit OFFSET :offset")
  suspend fun getFollowingPaged(userId: String, limit: Int, offset: Int): List<UserEntity>
}

@Dao
interface RoomDao {
  @Query("SELECT * FROM rooms WHERE isActive = 1 AND status = 'ACTIVE' ORDER BY listenersCount DESC, createdAt DESC")
  fun observeActiveRooms(): Flow<List<RoomEntity>>

  @Query("SELECT * FROM rooms WHERE isActive = 1 AND status = 'ACTIVE' ORDER BY listenersCount DESC, createdAt DESC LIMIT :limit")
  fun observeActiveRoomsPaged(limit: Int): Flow<List<RoomEntity>>

  @Query("SELECT * FROM rooms")
  suspend fun getAllRooms(): List<RoomEntity>

  @Query("SELECT * FROM rooms WHERE isActive = 1 AND status = 'ACTIVE'")
  suspend fun getActiveRoomsSnapshot(): List<RoomEntity>

  @Query("SELECT * FROM rooms WHERE id = :roomId LIMIT 1")
  suspend fun getRoomById(roomId: String): RoomEntity?

  @Query("SELECT * FROM rooms WHERE id = :roomId LIMIT 1")
  fun observeRoomById(roomId: String): Flow<RoomEntity?>

  @Query("SELECT * FROM rooms WHERE ownerId = :ownerId AND isActive = 1 AND status = 'ACTIVE' LIMIT 1")
  suspend fun getRoomByOwnerId(ownerId: String): RoomEntity?

  @Query("SELECT * FROM rooms WHERE ownerId = :ownerId AND LOWER(TRIM(title)) = LOWER(TRIM(:title)) AND isActive = 1 AND status = 'ACTIVE' LIMIT 1")
  suspend fun getActiveRoomByOwnerAndTitle(ownerId: String, title: String): RoomEntity?

  @Query("SELECT * FROM rooms WHERE ownerId = :ownerId AND isActive = 1 AND status = 'ACTIVE' LIMIT 1")
  fun observeRoomByOwnerId(ownerId: String): Flow<RoomEntity?>

  @Query("SELECT * FROM rooms WHERE ownerId = :ownerId ORDER BY isActive DESC, reopenedAt DESC, createdAt DESC LIMIT 1")
  suspend fun getRoomByOwnerAnyStatus(ownerId: String): RoomEntity?

  @Query("SELECT * FROM rooms WHERE ownerId = :ownerId ORDER BY isActive DESC, reopenedAt DESC, createdAt DESC LIMIT 1")
  fun observeRoomByOwnerAnyStatus(ownerId: String): Flow<RoomEntity?>

  @Query("SELECT * FROM rooms WHERE (isActive = 1 AND status = 'ACTIVE') AND (roomNumber = :number OR ownerLivoId = :number OR title LIKE '%' || :query || '%')")
  suspend fun searchRooms(number: Long, query: String): List<RoomEntity>

  @Query("SELECT * FROM rooms WHERE (roomNumber = :number OR ownerLivoId = :number) ORDER BY isActive DESC, reopenedAt DESC, createdAt DESC LIMIT 1")
  suspend fun getRoomByNumberOrOwnerLivoId(number: Long): RoomEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertRoom(room: RoomEntity)

  @Update
  suspend fun updateRoom(room: RoomEntity)

  @Query("UPDATE rooms SET isActive = 0, status = 'CLOSED', listenersCount = 0 WHERE id = :roomId")
  suspend fun closeRoom(roomId: String)

  @Query("UPDATE rooms SET isActive = 0, status = 'INACTIVE', listenersCount = 0 WHERE id = :roomId")
  suspend fun markRoomInactive(roomId: String)

  @Query("DELETE FROM rooms WHERE id = :roomId")
  suspend fun deleteRoom(roomId: String)

  @Query("DELETE FROM rooms WHERE roomNumber = :roomNumber")
  suspend fun deleteRoomByNumber(roomNumber: Long)

  @Query("SELECT * FROM rooms ORDER BY isActive DESC, createdAt DESC")
  fun observeAllRooms(): Flow<List<RoomEntity>>

  @Query("UPDATE rooms SET isActive = 1, status = 'ACTIVE', reopenedAt = :reopenedAt WHERE id = :roomId")
  suspend fun reopenRoom(roomId: String, reopenedAt: Long)

  @Query("UPDATE rooms SET ownerId = :newOwnerId, ownerLivoId = :newOwnerLivoId, ownerName = :newOwnerName, ownerAvatar = :newOwnerAvatar WHERE id = :roomId")
  suspend fun reassignRoomOwner(roomId: String, newOwnerId: String, newOwnerLivoId: Long, newOwnerName: String, newOwnerAvatar: String)

  @Query("DELETE FROM room_seats WHERE roomId = :roomId")
  suspend fun deleteSeatsForRoom(roomId: String)

  // Real-Time Participants & Heartbeat Tracking
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertParticipant(participant: RoomParticipantEntity)

  @Query("DELETE FROM room_participants WHERE roomId = :roomId AND userId = :userId")
  suspend fun removeParticipant(roomId: String, userId: String)

  @Query("DELETE FROM room_participants WHERE roomId = :roomId")
  suspend fun removeParticipantsForRoom(roomId: String)

  @Query("DELETE FROM room_participants WHERE userId = :userId")
  suspend fun removeParticipantsForUser(userId: String)

  @Query("DELETE FROM room_participants WHERE lastHeartbeatAt < :cutoffMillis")
  suspend fun removeStaleParticipants(cutoffMillis: Long)

  @Query("SELECT COUNT(*) FROM room_participants WHERE roomId = :roomId AND isConnected = 1")
  suspend fun getConnectedParticipantCount(roomId: String): Int

  @Query("SELECT * FROM room_participants WHERE roomId = :roomId AND isConnected = 1 ORDER BY joinedAt ASC")
  fun observeConnectedParticipants(roomId: String): Flow<List<RoomParticipantEntity>>

  @Query("UPDATE room_participants SET lastHeartbeatAt = :timestamp WHERE roomId = :roomId AND userId = :userId")
  suspend fun updateParticipantHeartbeat(roomId: String, userId: String, timestamp: Long)

  // Room & Host Activity Logs
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertActivityLog(log: RoomActivityLogEntity)

  @Update
  suspend fun updateActivityLog(log: RoomActivityLogEntity)

  @Query("SELECT * FROM room_activity_logs WHERE roomId = :roomId AND hostUserId = :hostUserId AND activityType = 'HOST_SESSION' ORDER BY startedAt DESC LIMIT 1")
  suspend fun getLatestHostSession(roomId: String, hostUserId: String): RoomActivityLogEntity?

  @Query("SELECT * FROM room_activity_logs WHERE roomId = :roomId AND participantUserId = :userId AND activityType = 'PARTICIPANT_JOIN' ORDER BY startedAt DESC LIMIT 1")
  suspend fun getLastJoinLog(roomId: String, userId: String): RoomActivityLogEntity?

  @Query("SELECT * FROM room_activity_logs WHERE isVerified = 1 AND endedAt >= :sinceTimestamp")
  fun observeActivityLogsSince(sinceTimestamp: Long): Flow<List<RoomActivityLogEntity>>

  @Query("SELECT * FROM room_activity_logs WHERE isVerified = 1 AND endedAt >= :sinceTimestamp")
  suspend fun getActivityLogsSince(sinceTimestamp: Long): List<RoomActivityLogEntity>

  // Seats
  @Query("SELECT * FROM room_seats WHERE roomId = :roomId ORDER BY seatIndex ASC")
  fun observeSeatsForRoom(roomId: String): Flow<List<RoomSeatEntity>>

  @Query("SELECT * FROM room_seats WHERE roomId = :roomId ORDER BY seatIndex ASC")
  suspend fun getSeatsForRoom(roomId: String): List<RoomSeatEntity>

  @Query("SELECT * FROM room_seats WHERE userId = :userId")
  suspend fun getOccupiedSeatsForUser(userId: String): List<RoomSeatEntity>

  @Query("UPDATE room_seats SET userName = :userName, userAvatar = :userAvatar, equippedFrameId = :equippedFrameId WHERE userId = :userId")
  suspend fun updateSeatProfileForUser(userId: String, userName: String, userAvatar: String, equippedFrameId: String?)

  @Query("UPDATE room_participants SET userName = :userName, userAvatar = :userAvatar WHERE userId = :userId")
  suspend fun updateParticipantProfileForUser(userId: String, userName: String, userAvatar: String)

  @Query("UPDATE rooms SET ownerName = :ownerName, ownerAvatar = :ownerAvatar WHERE ownerId = :ownerId")
  suspend fun updateOwnerProfileForRooms(ownerId: String, ownerName: String, ownerAvatar: String)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSeats(seats: List<RoomSeatEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertOrUpdateSeat(seat: RoomSeatEntity)

  // Room chat messages
  @Query("SELECT * FROM room_messages WHERE roomId = :roomId ORDER BY timestamp ASC LIMIT 100")
  fun observeMessagesForRoom(roomId: String): Flow<List<RoomMessageEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertRoomMessage(message: RoomMessageEntity)

  @Query("UPDATE room_messages SET isDeleted = 1 WHERE id = :messageId")
  suspend fun softDeleteRoomMessage(messageId: String)

  @Query("DELETE FROM room_messages WHERE roomId = :roomId")
  suspend fun clearAllRoomMessages(roomId: String)

  @Query("UPDATE room_messages SET isPinned = :isPinned WHERE id = :messageId")
  suspend fun setRoomMessagePinned(messageId: String, isPinned: Boolean)
}

@Dao
interface MessageDao {
  @Query("SELECT * FROM conversations ORDER BY lastTimestamp DESC")
  fun observeConversations(): Flow<List<ConversationEntity>>

  @Query("SELECT * FROM conversations WHERE id = :convId LIMIT 1")
  suspend fun getConversation(convId: String): ConversationEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertConversation(conv: ConversationEntity)

  @Query("SELECT * FROM private_messages WHERE conversationId = :convId ORDER BY timestamp ASC")
  fun observePrivateMessages(convId: String): Flow<List<PrivateMessageEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertPrivateMessage(message: PrivateMessageEntity)

  @Query("UPDATE private_messages SET isRead = 1 WHERE conversationId = :convId AND receiverId = :userId")
  suspend fun markMessagesAsRead(convId: String, userId: String)

  @Query("UPDATE conversations SET unreadCount = 0 WHERE id = :convId")
  suspend fun clearUnreadCount(convId: String)

  @Query("SELECT SUM(unreadCount) FROM conversations")
  fun observeTotalUnreadCount(): Flow<Int?>
}

@Dao
interface WalletDao {
  @Query("SELECT * FROM coin_wallets WHERE userId = :userId LIMIT 1")
  fun observeWallet(userId: String): Flow<CoinWalletEntity?>

  @Query("SELECT * FROM coin_wallets WHERE userId = :userId LIMIT 1")
  suspend fun getWallet(userId: String): CoinWalletEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertOrUpdateWallet(wallet: CoinWalletEntity)

  @Query("SELECT * FROM coin_transactions WHERE userId = :userId ORDER BY timestamp DESC LIMIT 100")
  fun observeTransactions(userId: String): Flow<List<CoinTransactionEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertTransaction(tx: CoinTransactionEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertGiftTransaction(tx: GiftTransactionEntity)

  @Query("SELECT * FROM gift_transactions WHERE transactionId = :txId LIMIT 1")
  suspend fun getGiftTransactionByTxId(txId: String): GiftTransactionEntity?

  @Query("SELECT * FROM gift_transactions ORDER BY timestamp DESC")
  fun observeAllGiftTransactions(): Flow<List<GiftTransactionEntity>>

  @Query("SELECT * FROM gift_transactions WHERE status = 'COMPLETED' AND timestamp >= :sinceTimestamp ORDER BY timestamp DESC")
  suspend fun getCompletedGiftTransactionsSince(sinceTimestamp: Long): List<GiftTransactionEntity>

  @Query("SELECT * FROM gift_transactions WHERE senderId = :userId OR receiverId = :userId ORDER BY timestamp DESC LIMIT 50")
  fun observeGiftTransactions(userId: String): Flow<List<GiftTransactionEntity>>

  // Diamond Ledger Transactions
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertDiamondTransaction(tx: DiamondTransactionEntity)

  @Query("SELECT * FROM diamond_transactions WHERE userId = :userId ORDER BY timestamp DESC LIMIT 100")
  fun observeDiamondTransactions(userId: String): Flow<List<DiamondTransactionEntity>>

  @Query("SELECT * FROM coin_transactions WHERE transactionId = :txId LIMIT 1")
  suspend fun getTransactionById(txId: String): CoinTransactionEntity?

  // Exchange Transactions
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertExchangeTransaction(tx: ExchangeTransactionEntity)

  @Query("SELECT * FROM exchange_transactions WHERE userId = :userId ORDER BY timestamp DESC LIMIT 100")
  fun observeExchangeTransactions(userId: String): Flow<List<ExchangeTransactionEntity>>

  @Query("SELECT * FROM exchange_transactions ORDER BY timestamp DESC LIMIT 200")
  fun observeAllExchangeTransactions(): Flow<List<ExchangeTransactionEntity>>

  @Query("SELECT * FROM exchange_transactions WHERE transactionId = :txId LIMIT 1")
  suspend fun getExchangeTransactionById(txId: String): ExchangeTransactionEntity?

  // Payout Requests (Diamond Withdrawals)
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertPayoutRequest(request: PayoutRequestEntity)

  @Update
  suspend fun updatePayoutRequest(request: PayoutRequestEntity)

  @Query("SELECT * FROM payout_requests WHERE userId = :userId ORDER BY createdAt DESC LIMIT 100")
  fun observePayoutRequests(userId: String): Flow<List<PayoutRequestEntity>>

  @Query("SELECT * FROM payout_requests WHERE resellerUserId = :resellerUserId ORDER BY createdAt DESC LIMIT 200")
  fun observePayoutRequestsForReseller(resellerUserId: String): Flow<List<PayoutRequestEntity>>

  @Query("SELECT * FROM payout_requests ORDER BY createdAt DESC LIMIT 200")
  fun observeAllPayoutRequests(): Flow<List<PayoutRequestEntity>>

  @Query("SELECT * FROM payout_requests WHERE id = :id LIMIT 1")
  suspend fun getPayoutRequestById(id: String): PayoutRequestEntity?

  // Recharge Packages
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertRechargePackages(packages: List<RechargePackageEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertRechargePackage(pkg: RechargePackageEntity)

  @Query("SELECT * FROM recharge_packages WHERE isEnabled = 1 ORDER BY sortOrder ASC, usdPrice ASC")
  fun observeRechargePackages(): Flow<List<RechargePackageEntity>>

  @Query("SELECT * FROM coin_wallets")
  fun observeAllWallets(): Flow<List<CoinWalletEntity>>

  @Query("SELECT * FROM coin_transactions ORDER BY timestamp DESC LIMIT 300")
  fun observeAllCoinTransactions(): Flow<List<CoinTransactionEntity>>

  @Query("SELECT * FROM diamond_transactions ORDER BY timestamp DESC LIMIT 300")
  fun observeAllDiamondTransactions(): Flow<List<DiamondTransactionEntity>>

  @Query("SELECT * FROM recharge_packages ORDER BY sortOrder ASC, usdPrice ASC")
  fun observeAllRechargePackagesAdmin(): Flow<List<RechargePackageEntity>>

  @Query("DELETE FROM recharge_packages WHERE id = :id")
  suspend fun deleteRechargePackage(id: String)
}


@Dao
interface SocialDao {
  // Agencies
  @Query("SELECT * FROM agencies WHERE agencyCode = :code LIMIT 1")
  suspend fun getAgencyByCode(code: String): AgencyEntity?

  @Query("SELECT * FROM agencies WHERE LOWER(TRIM(name)) = LOWER(TRIM(:name)) LIMIT 1")
  suspend fun getAgencyByName(name: String): AgencyEntity?

  @Query("SELECT * FROM agencies WHERE id = :id LIMIT 1")
  suspend fun getAgencyById(id: String): AgencyEntity?

  @Query("SELECT * FROM agencies ORDER BY totalMonthlyDiamonds DESC")
  fun observeAgencies(): Flow<List<AgencyEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAgency(agency: AgencyEntity)

  @Update
  suspend fun updateAgency(agency: AgencyEntity)

  @Query("SELECT * FROM agency_members WHERE agencyId = :agencyId AND status = 'ACTIVE'")
  fun observeAgencyMembers(agencyId: String): Flow<List<AgencyMemberEntity>>

  @Query("SELECT * FROM agency_members WHERE agencyId = :agencyId")
  fun observeAllAgencyMemberHistory(agencyId: String): Flow<List<AgencyMemberEntity>>

  @Query("SELECT * FROM agency_members WHERE userId = :userId ORDER BY joinedAt DESC")
  fun observeUserAgencyHistory(userId: String): Flow<List<AgencyMemberEntity>>

  @Query("SELECT * FROM agency_members WHERE userId = :userId AND status = 'ACTIVE' LIMIT 1")
  suspend fun getUserAgencyMembership(userId: String): AgencyMemberEntity?

  @Query("SELECT * FROM agency_members WHERE agencyId = :agencyId AND userId = :userId LIMIT 1")
  suspend fun getAgencyMemberRecord(agencyId: String, userId: String): AgencyMemberEntity?

  @Query("SELECT COUNT(*) FROM agency_members WHERE agencyId = :agencyId AND status = 'ACTIVE'")
  suspend fun getActiveMemberCount(agencyId: String): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAgencyMember(member: AgencyMemberEntity)

  // Notifications
  @Query("SELECT * FROM notifications WHERE userId = :userId ORDER BY timestamp DESC")
  fun observeNotifications(userId: String): Flow<List<NotificationEntity>>

  @Query("SELECT COUNT(*) FROM notifications WHERE userId = :userId AND isRead = 0")
  fun observeUnreadNotificationsCount(userId: String): Flow<Int>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertNotification(notification: NotificationEntity)

  @Query("UPDATE notifications SET isRead = 1 WHERE userId = :userId")
  suspend fun markAllNotificationsAsRead(userId: String)

  // Reports & Blocks
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertReport(report: ReportEntity)

  @Update
  suspend fun updateReport(report: ReportEntity)

  @Query("SELECT * FROM reports WHERE id = :reportId LIMIT 1")
  suspend fun getReportById(reportId: String): ReportEntity?

  @Query("SELECT * FROM reports ORDER BY timestamp DESC")
  fun observeReports(): Flow<List<ReportEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertBlock(block: BlockEntity)

  @Query("DELETE FROM blocks WHERE userId = :userId AND blockedUserId = :blockedId")
  suspend fun removeBlock(userId: String, blockedId: String)

  @Query("SELECT * FROM blocks WHERE userId = :userId")
  fun observeBlocks(userId: String): Flow<List<BlockEntity>>

  // Inventory
  @Query("SELECT * FROM user_inventory WHERE userId = :userId")
  fun observeInventory(userId: String): Flow<List<UserInventoryEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertInventoryItem(item: UserInventoryEntity)

  @Query("UPDATE user_inventory SET isEquipped = 0 WHERE userId = :userId")
  suspend fun unequipAllFrames(userId: String)

  @Query("UPDATE user_inventory SET isEquipped = 1 WHERE userId = :userId AND itemId = :itemId")
  suspend fun equipFrame(userId: String, itemId: String)

  // Audit Logs
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAuditLog(log: AuditLogEntity)

  @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC LIMIT 100")
  fun observeAuditLogs(): Flow<List<AuditLogEntity>>
}

@Dao
interface PanelDao {
  // Panel Configurations
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertPanelConfig(config: PanelConfigEntity)

  @Query("SELECT * FROM panel_configurations")
  fun observePanelConfigs(): Flow<List<PanelConfigEntity>>

  @Query("SELECT * FROM panel_configurations WHERE panelType = :panelType LIMIT 1")
  suspend fun getPanelConfigByType(panelType: String): PanelConfigEntity?

  // Panel Templates
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertTemplate(template: PanelTemplateEntity)

  @Query("SELECT * FROM panel_templates")
  fun observeTemplates(): Flow<List<PanelTemplateEntity>>

  @Query("DELETE FROM panel_templates WHERE id = :templateId")
  suspend fun deleteTemplate(templateId: String)

  // User Panel Assignments
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAssignment(assignment: UserPanelAssignmentEntity)

  @Query("SELECT * FROM user_panel_assignments ORDER BY assignedAt DESC")
  fun observeAllAssignments(): Flow<List<UserPanelAssignmentEntity>>

  @Query("SELECT * FROM user_panel_assignments WHERE userId = :userId AND status = 'ACTIVE'")
  fun observeActiveAssignmentsForUser(userId: String): Flow<List<UserPanelAssignmentEntity>>

  @Query("SELECT * FROM user_panel_assignments WHERE userId = :userId AND panelType = :panelType LIMIT 1")
  suspend fun getAssignment(userId: String, panelType: String): UserPanelAssignmentEntity?

  @Query("UPDATE user_panel_assignments SET status = :status WHERE id = :assignmentId")
  suspend fun updateAssignmentStatus(assignmentId: String, status: String)

  @Query("DELETE FROM user_panel_assignments WHERE id = :assignmentId")
  suspend fun deleteAssignment(assignmentId: String)

  @Query("SELECT * FROM user_panel_assignments WHERE id = :assignmentId LIMIT 1")
  suspend fun getAssignmentById(assignmentId: String): UserPanelAssignmentEntity?

  // Currency Settings
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertCurrencySettings(settings: SystemCurrencySettingsEntity)

  @Query("SELECT * FROM system_currency_settings WHERE id = 'global_currency_settings' LIMIT 1")
  fun observeCurrencySettings(): Flow<SystemCurrencySettingsEntity?>

  @Query("SELECT * FROM system_currency_settings WHERE id = 'global_currency_settings' LIMIT 1")
  suspend fun getCurrencySettings(): SystemCurrencySettingsEntity?

  // System App Configuration
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertSystemSettings(settings: SystemSettingsEntity)

  @Query("SELECT * FROM system_settings WHERE id = 'current' LIMIT 1")
  fun observeSystemSettings(): Flow<SystemSettingsEntity?>

  @Query("SELECT * FROM system_settings WHERE id = 'current' LIMIT 1")
  suspend fun getSystemSettings(): SystemSettingsEntity?
}

