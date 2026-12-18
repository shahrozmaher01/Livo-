package com.example.data.repository

import com.example.data.model.AdminBadgeConfigEntity
import com.example.data.model.FloatingScreenEntity
import com.example.data.model.ProfileCardEntity
import com.example.data.remote.cloud.deleteAssetDoc
import com.example.data.remote.cloud.syncAdminBadgeConfig
import com.example.data.remote.cloud.syncFloatingScreen
import com.example.data.remote.cloud.syncProfileCard
import com.example.data.remote.cloud.syncUserDecorationOwnership
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

fun ManagerAssetsEngine.observeAllProfileCards(): Flow<List<ProfileCardEntity>> =
  upgradeDao.observeAllProfileCards()

fun ManagerAssetsEngine.observeEnabledProfileCards(): Flow<List<ProfileCardEntity>> =
  upgradeDao.observeEnabledProfileCards()

fun ManagerAssetsEngine.observeAllFloatingScreens(): Flow<List<FloatingScreenEntity>> =
  upgradeDao.observeAllFloatingScreens()

fun ManagerAssetsEngine.observeEnabledFloatingScreens(): Flow<List<FloatingScreenEntity>> =
  upgradeDao.observeEnabledFloatingScreens()

fun ManagerAssetsEngine.observeAdminBadgeConfig(): Flow<AdminBadgeConfigEntity> =
  upgradeDao.observeAdminBadgeConfig().map { it ?: AdminBadgeConfigEntity() }

suspend fun ManagerAssetsEngine.saveProfileCard(card: ProfileCardEntity): Result<String> = withContext(Dispatchers.IO) {
  val clean = card.copy(updatedAt = System.currentTimeMillis())
  upgradeDao.upsertProfileCard(clean)
  writers().syncProfileCard(clean)
  Result.success("Profile card '${clean.name}' saved")
}

suspend fun ManagerAssetsEngine.deleteProfileCard(cardId: String): Result<String> = withContext(Dispatchers.IO) {
  upgradeDao.deleteProfileCard(cardId)
  upgradeDao.deleteOwnershipForAsset("PROFILE_CARD", cardId)
  writers().deleteAssetDoc("profile_cards", cardId)
  Result.success("Profile card deleted")
}

suspend fun ManagerAssetsEngine.saveFloatingScreen(screen: FloatingScreenEntity): Result<String> =
  withContext(Dispatchers.IO) {
    val clean = screen.copy(updatedAt = System.currentTimeMillis())
    upgradeDao.upsertFloatingScreen(clean)
    writers().syncFloatingScreen(clean)
    Result.success("Floating screen '${clean.name}' saved")
  }

suspend fun ManagerAssetsEngine.deleteFloatingScreen(screenId: String): Result<String> =
  withContext(Dispatchers.IO) {
    upgradeDao.deleteFloatingScreen(screenId)
    upgradeDao.deleteOwnershipForAsset("FLOATING_SCREEN", screenId)
    writers().deleteAssetDoc("floating_screens", screenId)
    Result.success("Floating screen deleted")
  }

suspend fun ManagerAssetsEngine.saveAdminBadgeConfig(config: AdminBadgeConfigEntity): Result<String> =
  withContext(Dispatchers.IO) {
    val actor = currentUserOrNull()?.nickname ?: "OFFICIAL"
    val clean = config.copy(id = "current", updatedBy = actor, updatedAt = System.currentTimeMillis())
    upgradeDao.upsertAdminBadgeConfig(clean)
    writers().syncAdminBadgeConfig(clean)
    Result.success("Admin badge configuration saved")
  }

suspend fun ManagerAssetsEngine.equipChatBubble(bubbleId: String): Result<String> = withContext(Dispatchers.IO) {
  val user = currentUserOrNull() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
  if (bubbleId.isBlank()) {
    upgradeDao.unequipDecorationType(user.id, "BUBBLE")
    val updated = user.copy(chatBubbleId = "")
    engineDb.userDao().updateUser(updated)
    notifyUserMutated(user.id)
    writers().updateUserProfiles(updated)
    return@withContext Result.success("Reset to default chat bubble")
  }
  val bubble = upgradeDao.getBubbleById(bubbleId)
    ?: return@withContext Result.failure(IllegalArgumentException("Bubble not found"))
  assignDecorationToUser(user.id, "BUBBLE", bubble.bubbleId, bubble.name, bubble.durationDays)
}

suspend fun ManagerAssetsEngine.equipProfileCard(cardId: String): Result<String> = withContext(Dispatchers.IO) {
  val user = currentUserOrNull() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
  if (cardId.isBlank()) {
    upgradeDao.unequipDecorationType(user.id, "PROFILE_CARD")
    val updated = user.copy(equippedProfileCardId = "")
    engineDb.userDao().updateUser(updated)
    notifyUserMutated(user.id)
    writers().updateUserProfiles(updated)
    return@withContext Result.success("Removed profile card")
  }
  val card = upgradeDao.getProfileCardById(cardId)
    ?: return@withContext Result.failure(IllegalArgumentException("Profile card not found"))
  assignDecorationToUser(user.id, "PROFILE_CARD", card.cardId, card.name, card.durationDays)
}

suspend fun ManagerAssetsEngine.equipFloatingScreen(screenId: String): Result<String> = withContext(Dispatchers.IO) {
  val user = currentUserOrNull() ?: return@withContext Result.failure(IllegalStateException("Not logged in"))
  if (screenId.isBlank()) {
    upgradeDao.unequipDecorationType(user.id, "FLOATING_SCREEN")
    val updated = user.copy(equippedFloatingScreenId = "")
    engineDb.userDao().updateUser(updated)
    notifyUserMutated(user.id)
    writers().updateUserProfiles(updated)
    return@withContext Result.success("Removed floating screen")
  }
  val screen = upgradeDao.getFloatingScreenById(screenId)
    ?: return@withContext Result.failure(IllegalArgumentException("Floating screen not found"))
  assignDecorationToUser(user.id, "FLOATING_SCREEN", screen.screenId, screen.name, screen.durationDays)
}

suspend fun ManagerAssetsEngine.assignCosmeticToUserByLivoId(
  livoId: Long,
  assetType: String,
  assetId: String,
  durationDays: Int = -1
): Result<String> = withContext(Dispatchers.IO) {
  val target = engineDb.userDao().getUserByLivoId(livoId)
    ?: return@withContext Result.failure(IllegalArgumentException("No user found with Livo ID $livoId"))
  val resolvedName = when (assetType) {
    "FRAME", "AVATAR_DECORATION" -> upgradeDao.getFrameById(assetId)?.name ?: assetId
    "BUBBLE" -> upgradeDao.getBubbleById(assetId)?.name ?: assetId
    "ENTRY_EFFECT" -> upgradeDao.getEntryEffectById(assetId)?.name ?: assetId
    "PROFILE_CARD" -> upgradeDao.getProfileCardById(assetId)?.name ?: assetId
    "FLOATING_SCREEN" -> upgradeDao.getFloatingScreenById(assetId)?.name ?: assetId
    "SOUND_WAVE" -> upgradeDao.getSoundWaveById(assetId)?.name ?: assetId
    "BADGE" -> upgradeDao.getBadgeById(assetId)?.name ?: assetId
    else -> assetId
  }
  assignDecorationToUser(target.id, assetType, assetId, resolvedName, durationDays)
}

suspend fun ManagerAssetsEngine.removeCosmeticFromUserByLivoId(
  livoId: Long,
  assetType: String,
  assetId: String
): Result<String> = withContext(Dispatchers.IO) {
  val target = engineDb.userDao().getUserByLivoId(livoId)
    ?: return@withContext Result.failure(IllegalArgumentException("No user found with Livo ID $livoId"))
  val owned = upgradeDao.observeUserDecorations(target.id).firstOrNull().orEmpty()
    .firstOrNull { it.assetType == assetType && it.assetId == assetId }
  if (owned != null) {
    val unequipped = owned.copy(isEquipped = false, expiresAt = System.currentTimeMillis() - 1000L)
    upgradeDao.upsertUserDecoration(unequipped)
    writers().syncUserDecorationOwnership(unequipped)
  }
  if (assetType == "BADGE") {
    upgradeDao.removeUserBadgeAssignment(target.id, assetId)
  }
  val updated = when {
    (assetType == "FRAME" || assetType == "AVATAR_DECORATION") && target.equippedFrameId == assetId ->
      target.copy(equippedFrameId = null, activeFrameUrl = "")
    assetType == "ENTRY_EFFECT" && target.equippedEntryEffectId == assetId ->
      target.copy(equippedEntryEffectId = null)
    assetType == "BUBBLE" && target.chatBubbleId == assetId ->
      target.copy(chatBubbleId = "")
    assetType == "PROFILE_CARD" && target.equippedProfileCardId == assetId ->
      target.copy(equippedProfileCardId = "")
    assetType == "FLOATING_SCREEN" && target.equippedFloatingScreenId == assetId ->
      target.copy(equippedFloatingScreenId = "")
    else -> target
  }
  if (updated != target) {
    engineDb.userDao().updateUser(updated)
    notifyUserMutated(target.id)
    writers().updateUserProfiles(updated)
  }
  Result.success("Removed $assetType from ${target.nickname}")
}
