package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "story_interactions")
data class StoryInteractionEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val storyId: String,
  val storyOwnerId: String = "",
  val actorId: String,
  val actorName: String,
  val actorAvatar: String = "",
  val interactionType: String, // VIEW, REACTION, REPLY
  val payload: String = "", // Emoji for REACTION, message text for REPLY
  val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "story_config")
data class StorySystemConfigEntity(
  @PrimaryKey val id: String = "current",
  val isStoriesEnabled: Boolean = true,
  val defaultExpiryHours: Int = 24,
  val maxVideoSeconds: Int = 60,
  val maxImageSizeMb: Int = 10,
  val maxVideoSizeMb: Int = 12,
  val updatedBy: String = "SYSTEM",
  val updatedAt: Long = System.currentTimeMillis()
)

data class MediaUploadProgress(
  val uploadId: String,
  val progress: Float, // 0f..1f
  val stage: String, // VALIDATING, OPTIMIZING, UPLOADING, COMMITTING, COMPLETED, FAILED
  val bytesUploaded: Long = 0L,
  val totalBytes: Long = 0L,
  val errorMessage: String? = null
)

data class UploadedMediaResult(
  val assetId: String,
  val mediaUrl: String, // "livo-media://<assetId>"
  val thumbnailUrl: String, // "data:image/jpeg;base64,..." or local URI
  val mediaType: String, // IMAGE or VIDEO
  val mimeType: String,
  val byteSize: Long,
  val durationSec: Int
)
