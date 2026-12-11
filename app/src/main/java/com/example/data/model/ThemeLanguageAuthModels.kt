package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

// ============================================================================
// Theme Customization, 18-Language Global Localization + RTL, Multi-Auth
// ============================================================================

@Entity(tableName = "app_theme_presets")
data class AppThemePresetEntity(
  @PrimaryKey val themeId: String = "thm_${UUID.randomUUID().toString().take(10)}",
  val name: String,
  val category: String = "DARK", // WHITE, BLACK, GRADIENT, ANIMATED, ROOM, PROFILE, VIP
  val baseMode: String = "BLACK", // WHITE, BLACK, CUSTOM
  val primaryColorHex: Long = 0xFF8B5CF6,
  val secondaryColorHex: Long = 0xFF22D3EE,
  val backgroundStartHex: Long = 0xFF060714,
  val backgroundEndHex: Long = 0xFF14102C,
  val cardSurfaceHex: Long = 0xFF13152A,
  val backgroundImageUrl: String = "",
  val coinPrice: Long = 0L,
  val isFree: Boolean = true,
  val isVipOnly: Boolean = false,
  val isEnabled: Boolean = true,
  val sortOrder: Int = 1,
  val createdBy: String = "OFFICIAL",
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "user_theme_preferences")
data class UserThemePreferencesEntity(
  @PrimaryKey val userId: String,
  val themeMode: String = "BLACK", // WHITE, BLACK, CUSTOM
  val activePresetId: String = "preset_livo_night",
  val customBackgroundUrl: String = "",
  val customBgType: String = "SOLID", // SOLID, GRADIENT, IMAGE
  val customBgPrimaryHex: Long = 0xFF0A0D1C,
  val customBgSecondaryHex: Long = 0xFF1F1638,
  val backgroundBrightness: Float = 0.72f,
  val overlayAlpha: Float = 0.85f,
  val blurIntensity: Float = 0f,
  val imageFitMode: String = "CROP", // CROP, FIT, CENTER
  val applyScope: String = "WHOLE_APP", // WHOLE_APP, PER_SCREEN
  val homeOverridePresetId: String = "",
  val roomOverridePresetId: String = "",
  val profileOverridePresetId: String = "",
  val chatOverridePresetId: String = "",
  val updatedAt: Long = System.currentTimeMillis(),
  val bgBase64: String = "",
  val bgHash: String = ""
)

@Entity(tableName = "app_languages")
data class AppLanguageEntity(
  @PrimaryKey val languageCode: String, // en, ur, ar, hi, tr, id, bn, fa, fr, es, pt, ru, zh, ja, ko, de, th, vi
  val englishName: String,
  val nativeName: String,
  val isRtl: Boolean = false,
  val isEnabled: Boolean = true,
  val sortOrder: Int = 1,
  val completionPercent: Int = 100,
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "translation_entries", primaryKeys = ["languageCode", "stringKey"])
data class TranslationEntryEntity(
  val languageCode: String,
  val stringKey: String,
  val translatedText: String,
  val updatedBy: String = "SYSTEM",
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "auth_system_settings")
data class AuthSystemSettingsEntity(
  @PrimaryKey val id: String = "current",
  val enableGoogleSignIn: Boolean = true,
  val enableGmailPassword: Boolean = true,
  val enableGmailCode: Boolean = true,
  val enableMobilePassword: Boolean = true,
  val enableMobileOtp: Boolean = true,
  val enableWhatsAppOtp: Boolean = true,
  val enableLivoIdPassword: Boolean = true,
  val otpExpirySeconds: Int = 300,
  val otpCooldownSeconds: Int = 60,
  val maxLoginAttempts: Int = 5,
  val lockoutMinutes: Int = 15,
  val otpWebhookUrl: String = "", // Optional real server webhook for WhatsApp / Email OTP
  val isWhatsAppProviderConfigured: Boolean = false,
  val updatedBy: String = "SYSTEM",
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "user_auth_methods")
data class UserAuthMethodEntity(
  @PrimaryKey val methodId: String = "auth_${UUID.randomUUID().toString().take(12)}",
  val userId: String,
  val livoId: Long,
  val methodType: String, // GOOGLE, GMAIL_PASSWORD, MOBILE_PASSWORD, MOBILE_OTP, WHATSAPP_OTP, LIVO_ID_PASSWORD
  val identifier: String, // Email, normalized phone, or Livo ID string
  val passwordSalt: String = "", // Random 16-byte Base64 salt (PBKDF2WithHmacSHA256)
  val passwordHash: String = "", // Never plaintext
  val isVerified: Boolean = false,
  val isEnabled: Boolean = true,
  val failedAttempts: Int = 0,
  val lockedUntilMillis: Long = 0L,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "user_auth_sessions")
data class UserAuthSessionEntity(
  @PrimaryKey val sessionId: String = "sess_${UUID.randomUUID().toString().take(12)}",
  val userId: String,
  val deviceLabel: String,
  val authMethod: String,
  val isActive: Boolean = true,
  val createdAt: Long = System.currentTimeMillis(),
  val lastSeenAt: Long = System.currentTimeMillis(),
  val revokedAt: Long = 0L
)

@Entity(tableName = "login_audit_logs")
data class LoginAuditLogEntity(
  @PrimaryKey val id: String = UUID.randomUUID().toString(),
  val userId: String = "",
  val identifier: String,
  val authMethod: String,
  val status: String, // SUCCESS, FAILED, LOCKED, LOGOUT_ALL
  val detail: String = "",
  val timestamp: Long = System.currentTimeMillis()
)
