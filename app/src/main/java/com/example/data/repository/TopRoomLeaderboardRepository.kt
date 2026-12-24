package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.GiftTransactionEntity
import com.example.data.model.UserEntity
import com.example.data.model.UserLevelProgressEntity
import com.example.data.remote.cloud.FirestoreAuthManager
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.TimeZone

enum class TopRoomPeriod(val key: String, val label: String) {
  DAILY("daily", "Daily"),
  WEEKLY("weekly", "Weekly"),
  MONTHLY("monthly", "Monthly")
}

enum class TopRoomCategory(val key: String, val label: String) {
  WEALTH("wealth", "WEALTH"),
  CHARM("charm", "CHARM")
}

data class TopRoomRankEntry(
  val rank: Int,
  val userId: String,
  val userName: String,
  val miloId: Long,
  val avatarUrl: String,
  val userLevel: Int,
  val wealthLevel: Int,
  val charmLevel: Int,
  val totalValue: Long
)

class TopRoomLeaderboardRepository private constructor(
  private val appContext: Context
) {
  companion object {
    @Volatile private var instance: TopRoomLeaderboardRepository? = null

    fun get(context: Context): TopRoomLeaderboardRepository {
      return instance ?: synchronized(this) {
        instance ?: TopRoomLeaderboardRepository(context.applicationContext).also { instance = it }
      }
    }

    fun periodStartMillis(period: TopRoomPeriod, nowMs: Long = System.currentTimeMillis()): Long {
      val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
      cal.timeInMillis = nowMs
      cal.set(Calendar.HOUR_OF_DAY, 0)
      cal.set(Calendar.MINUTE, 0)
      cal.set(Calendar.SECOND, 0)
      cal.set(Calendar.MILLISECOND, 0)
      when (period) {
        TopRoomPeriod.DAILY -> Unit
        TopRoomPeriod.WEEKLY -> {
          cal.firstDayOfWeek = Calendar.MONDAY
          cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        }
        TopRoomPeriod.MONTHLY -> {
          cal.set(Calendar.DAY_OF_MONTH, 1)
        }
      }
      return cal.timeInMillis
    }
  }

  private fun firestoreOrNull(): FirebaseFirestore? {
    if (!FirestoreAuthManager.isFirebaseInitialized(appContext)) return null
    val dbId = runCatching { appContext.getString(R.string.firestore_database_id).trim() }.getOrDefault("")
    val projId = runCatching { FirebaseApp.getInstance().options.projectId.orEmpty() }.getOrDefault("")
    val useDefault = dbId.isBlank() || dbId.equals("(default)", ignoreCase = true) ||
      (projId == "livo-d83b1" && dbId.startsWith("ai-studio-"))
    return runCatching {
      if (useDefault) FirebaseFirestore.getInstance() else FirebaseFirestore.getInstance(dbId)
    }.getOrNull()
  }

  /**
   * Computes real, independent per-room leaderboard strictly from completed gift transactions.
   * Zero demo/fake entries.
   */
  fun computeRoomLeaderboard(
    roomId: String,
    period: TopRoomPeriod,
    category: TopRoomCategory,
    allGiftTransactions: List<GiftTransactionEntity>,
    usersById: Map<String, UserEntity>,
    levelProgressByUserId: Map<String, UserLevelProgressEntity>,
    nowMs: Long = System.currentTimeMillis()
  ): List<TopRoomRankEntry> {
    val startMs = periodStartMillis(period, nowMs)
    val eligible = allGiftTransactions.filter { tx ->
      tx.roomId == roomId &&
        tx.status.equals("COMPLETED", true) &&
        tx.totalCoins > 0L &&
        tx.timestamp >= startMs
    }
    if (eligible.isEmpty()) return emptyList()

    val totalsByUser = mutableMapOf<String, Long>()
    val fallbackNames = mutableMapOf<String, String>()
    eligible.forEach { tx ->
      val uid = if (category == TopRoomCategory.WEALTH) tx.senderId else tx.receiverId
      val name = if (category == TopRoomCategory.WEALTH) tx.senderName else tx.receiverName
      if (uid.isNotBlank()) {
        totalsByUser[uid] = (totalsByUser[uid] ?: 0L) + tx.totalCoins
        if (name.isNotBlank()) fallbackNames[uid] = name
      }
    }

    return totalsByUser.entries
      .sortedByDescending { it.value }
      .mapIndexed { index, (uid, total) ->
        val user = usersById[uid]
        val prog = levelProgressByUserId[uid]
        TopRoomRankEntry(
          rank = index + 1,
          userId = uid,
          userName = user?.nickname?.ifBlank { fallbackNames[uid].orEmpty() } ?: fallbackNames[uid].orEmpty().ifBlank { "MILO User" },
          miloId = user?.livoId ?: 0L,
          avatarUrl = user?.avatarUrl.orEmpty(),
          userLevel = user?.level ?: 1,
          wealthLevel = prog?.wealthLevel ?: 1,
          charmLevel = prog?.charmLevel ?: 1,
          totalValue = total
        )
      }
  }

  /**
   * Publishes verified room gift totals to Firestore structure:
   * leaderboards/{period}/{category}/users/{uid}
   */
  suspend fun recordVerifiedGift(
    roomId: String,
    senderId: String,
    senderName: String,
    receiverId: String,
    receiverName: String,
    coins: Long,
    txStatus: String
  ) = withContext(Dispatchers.IO) {
    if (!txStatus.equals("COMPLETED", true) || coins <= 0L || roomId.isBlank()) return@withContext
    val fs = firestoreOrNull() ?: return@withContext
    val now = System.currentTimeMillis()
    TopRoomPeriod.entries.forEach { period ->
      runCatching {
        fs.collection("leaderboards")
          .document("${roomId}_${period.key}")
          .collection(TopRoomCategory.WEALTH.key)
          .document(senderId)
          .set(
            mapOf(
              "roomId" to roomId,
              "userId" to senderId,
              "userName" to senderName,
              "totalValue" to com.google.firebase.firestore.FieldValue.increment(coins),
              "updatedAt" to now
            ),
            SetOptions.merge()
          )
        fs.collection("leaderboards")
          .document("${roomId}_${period.key}")
          .collection(TopRoomCategory.CHARM.key)
          .document(receiverId)
          .set(
            mapOf(
              "roomId" to roomId,
              "userId" to receiverId,
              "userName" to receiverName,
              "totalValue" to com.google.firebase.firestore.FieldValue.increment(coins),
              "updatedAt" to now
            ),
            SetOptions.merge()
          )
      }
    }
  }
}
