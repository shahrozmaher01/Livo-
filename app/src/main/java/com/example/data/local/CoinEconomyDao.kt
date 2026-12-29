package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.*
import kotlinx.coroutines.flow.Flow

@Dao
interface CoinEconomyDao {
  // ---- Official Coin Profit Records ----
  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertProfitRecordIgnore(record: CoinProfitRecordEntity): Long

  @Query("SELECT * FROM coin_profit_records WHERE sourceTxId = :sourceTxId LIMIT 1")
  suspend fun getProfitBySourceTxId(sourceTxId: String): CoinProfitRecordEntity?

  @Query("SELECT * FROM coin_profit_records WHERE profitId = :profitId LIMIT 1")
  suspend fun getProfitById(profitId: String): CoinProfitRecordEntity?

  @Query("UPDATE coin_profit_records SET status = :status WHERE profitId = :profitId")
  suspend fun updateProfitStatus(profitId: String, status: String)

  @Query("SELECT * FROM coin_profit_records ORDER BY timestamp DESC")
  fun observeAllProfitRecords(): Flow<List<CoinProfitRecordEntity>>

  @Query("SELECT * FROM coin_profit_records ORDER BY timestamp DESC")
  suspend fun getAllProfitRecords(): List<CoinProfitRecordEntity>

  // ---- Lucky Gift Transactions ----
  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertLuckyGiftTxIgnore(tx: LuckyGiftTransactionEntity): Long

  @Query("SELECT * FROM lucky_gift_transactions WHERE sourceTxId = :sourceTxId LIMIT 1")
  suspend fun getLuckyGiftTxBySourceId(sourceTxId: String): LuckyGiftTransactionEntity?

  @Query("SELECT * FROM lucky_gift_transactions ORDER BY timestamp DESC")
  fun observeAllLuckyGiftTransactions(): Flow<List<LuckyGiftTransactionEntity>>

  @Query("SELECT * FROM lucky_gift_transactions ORDER BY timestamp DESC")
  suspend fun getAllLuckyGiftTransactions(): List<LuckyGiftTransactionEntity>

  @Query("UPDATE lucky_gift_transactions SET status = :status WHERE sourceTxId = :sourceTxId")
  suspend fun updateLuckyGiftTxStatus(sourceTxId: String, status: String)

  // ---- Game Profit Transactions ----
  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertGameProfitTxIgnore(tx: GameProfitTransactionEntity): Long

  @Query("SELECT * FROM game_profit_transactions WHERE betTxId = :betTxId LIMIT 1")
  suspend fun getGameProfitByBetTxId(betTxId: String): GameProfitTransactionEntity?

  @Query("UPDATE game_profit_transactions SET status = :status, payoutAmount = :payoutAmount, settleTxId = :settleTxId WHERE betTxId = :betTxId")
  suspend fun updateGameProfitSettlement(betTxId: String, settleTxId: String, payoutAmount: Long, status: String)

  @Query("SELECT * FROM game_profit_transactions ORDER BY timestamp DESC")
  fun observeAllGameProfitTransactions(): Flow<List<GameProfitTransactionEntity>>

  // ---- VIP Purchases ----
  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertVipPurchaseIgnore(purchase: VipPurchaseEntity): Long

  @Query("SELECT * FROM vip_purchases ORDER BY timestamp DESC")
  fun observeAllVipPurchases(): Flow<List<VipPurchaseEntity>>

  @Query("UPDATE vip_purchases SET status = :status WHERE sourceTxId = :sourceTxId")
  suspend fun updateVipPurchaseStatus(sourceTxId: String, status: String)

  // ---- Store Purchases ----
  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertStorePurchaseIgnore(purchase: StorePurchaseEntity): Long

  @Query("SELECT * FROM store_purchases ORDER BY timestamp DESC")
  fun observeAllStorePurchases(): Flow<List<StorePurchaseEntity>>

  @Query("UPDATE store_purchases SET status = :status WHERE sourceTxId = :sourceTxId")
  suspend fun updateStorePurchaseStatus(sourceTxId: String, status: String)

  // ---- Official Free Rewards History (Excluded from Profit) ----
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertOfficialRewardHistory(record: OfficialRewardHistoryEntity)

  @Query("SELECT * FROM official_reward_history ORDER BY timestamp DESC")
  fun observeAllOfficialRewardHistory(): Flow<List<OfficialRewardHistoryEntity>>

  @Query("SELECT * FROM official_reward_history WHERE receiverUserId = :userId ORDER BY timestamp DESC")
  fun observeRewardsForUser(userId: String): Flow<List<OfficialRewardHistoryEntity>>

  // ---- Rocket Launch Transactions ----
  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertRocketTransaction(tx: RocketLaunchTransactionEntity)

  @Query("SELECT * FROM rocket_launch_transactions WHERE roomId = :roomId ORDER BY timestamp DESC LIMIT 200")
  fun observeRocketTransactionsForRoom(roomId: String): Flow<List<RocketLaunchTransactionEntity>>

  @Query("SELECT * FROM rocket_launch_transactions ORDER BY timestamp DESC LIMIT 300")
  fun observeAllRocketTransactions(): Flow<List<RocketLaunchTransactionEntity>>
}
