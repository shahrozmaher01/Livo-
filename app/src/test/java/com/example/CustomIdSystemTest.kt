package com.example

import com.example.data.model.LivoCustomIdDisplayCache
import com.example.data.model.LivoCustomIdRules
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Automated verification for the Livo Custom ID Management System rules,
 * leading-zero preservation, 1-8 digit role permissions, temporary ID expiry helpers,
 * and firestore.rules parity.
 *
 * NOTE: Live Spark Firestore transactions against project livo-d83b1 cannot be executed
 * from this sandboxed build container (no Firebase auth credentials / network rules deploy).
 */
class CustomIdSystemTest {

  @After
  fun tearDown() {
    LivoCustomIdDisplayCache.clear()
  }

  @Test
  fun formatValidation_supports1To8DigitsAndPreservesLeadingZeros() {
    val validIds = listOf("1", "0", "07", "007", "123", "0001", "12345", "000001", "1234567", "00000001")
    validIds.forEach { id ->
      assertTrue("Expected '$id' to be valid", LivoCustomIdRules.isValidFormat(id))
    }

    val invalidIds = listOf("", "123456789", "12a", "abc", "-1", "12 34", "0.5")
    invalidIds.forEach { id ->
      assertFalse("Expected '$id' to be invalid", LivoCustomIdRules.isValidFormat(id))
    }
  }

  @Test
  fun roleDigitLimits_enforceExact1to3_4to5_6to8Rules() {
    // Official: 1-3 digits ONLY
    assertTrue(LivoCustomIdRules.isAllowedForRole("7", "OFFICIAL"))
    assertTrue(LivoCustomIdRules.isAllowedForRole("07", "OFFICIAL"))
    assertTrue(LivoCustomIdRules.isAllowedForRole("007", "OFFICIAL"))
    assertFalse(LivoCustomIdRules.isAllowedForRole("0007", "OFFICIAL"))
    assertFalse(LivoCustomIdRules.isAllowedForRole("12345", "OFFICIAL"))
    assertFalse(LivoCustomIdRules.isAllowedForRole("123456", "OFFICIAL"))
    assertFalse(LivoCustomIdRules.isAllowedForRole("1234567", "OFFICIAL"))
    assertFalse(LivoCustomIdRules.isAllowedForRole("12345678", "OFFICIAL"))

    // Manager: 4-5 digits ONLY
    assertFalse(LivoCustomIdRules.isAllowedForRole("1", "MANAGER"))
    assertFalse(LivoCustomIdRules.isAllowedForRole("12", "MANAGER"))
    assertFalse(LivoCustomIdRules.isAllowedForRole("123", "MANAGER"))
    assertTrue(LivoCustomIdRules.isAllowedForRole("0001", "MANAGER"))
    assertTrue(LivoCustomIdRules.isAllowedForRole("12345", "MANAGER"))
    assertFalse(LivoCustomIdRules.isAllowedForRole("123456", "MANAGER"))
    assertFalse(LivoCustomIdRules.isAllowedForRole("1234567", "MANAGER"))
    assertFalse(LivoCustomIdRules.isAllowedForRole("12345678", "MANAGER"))

    // Super Admin: 6-8 digits ONLY
    assertFalse(LivoCustomIdRules.isAllowedForRole("1", "SUPER_ADMIN"))
    assertFalse(LivoCustomIdRules.isAllowedForRole("12", "SUPER_ADMIN"))
    assertFalse(LivoCustomIdRules.isAllowedForRole("123", "SUPER_ADMIN"))
    assertFalse(LivoCustomIdRules.isAllowedForRole("1234", "SUPER_ADMIN"))
    assertFalse(LivoCustomIdRules.isAllowedForRole("12345", "SUPER_ADMIN"))
    assertTrue(LivoCustomIdRules.isAllowedForRole("000001", "SUPER_ADMIN"))
    assertTrue(LivoCustomIdRules.isAllowedForRole("1234567", "SUPER_ADMIN"))
    assertTrue(LivoCustomIdRules.isAllowedForRole("12345678", "SUPER_ADMIN"))

    // Regular user / unknown role: ALWAYS rejected
    listOf("1", "12", "123", "1234", "12345", "123456", "1234567", "12345678").forEach { id ->
      assertFalse(LivoCustomIdRules.isAllowedForRole(id, "USER"))
      assertFalse(LivoCustomIdRules.isAllowedForRole(id, "BD"))
    }
  }

  @Test
  fun displayCache_preservesLeadingZerosAndExistingNumericIds() {
    LivoCustomIdDisplayCache.put(
      uid = "uid_vip_007",
      currentId = "007",
      permanentId = "10293847",
      tempId = "007",
      tempExpiresAtMillis = System.currentTimeMillis() + 86_400_000L * 7
    )
    assertEquals("007", LivoCustomIdDisplayCache.displayId("uid_vip_007", 7L))
    assertEquals("10293847", LivoCustomIdDisplayCache.get("uid_vip_007")?.permanentId)

    // Existing legacy user with no cache override keeps original ID intact
    assertEquals("10293847", LivoCustomIdDisplayCache.displayId("uid_legacy_user", 10293847L))
  }

  @Test
  fun temporaryIdExpiryHelpers_reportRemainingDaysAndExpiredAccurately() {
    val now = 1_700_000_000_000L
    val sevenDaysLater = now + (7L * 86_400_000L)
    val thirtyMinLater = now + (30L * 60_000L)
    val past = now - 5_000L

    assertEquals(7, LivoCustomIdRules.remainingDaysCount(sevenDaysLater, now))
    assertEquals("7d 0h left", LivoCustomIdRules.remainingDaysLabel(sevenDaysLater, now))
    assertEquals(1, LivoCustomIdRules.remainingDaysCount(thirtyMinLater, now))
    assertEquals("<1h left", LivoCustomIdRules.remainingDaysLabel(thirtyMinLater, now))
    assertEquals(0, LivoCustomIdRules.remainingDaysCount(past, now))
    assertEquals("Expired", LivoCustomIdRules.remainingDaysLabel(past, now))
  }

  @Test
  fun firestoreRules_containRequiredCustomIdSecurityInvariants() {
    val candidates = listOf(File("firestore.rules"), File("../firestore.rules"))
    val rulesFile = candidates.firstOrNull { it.exists() }
    assertTrue("firestore.rules must exist at workspace root", rulesFile != null)
    val content = rulesFile!!.readText()

    assertTrue(content.contains("match /livoIdRegistry/{livoId}"))
    assertTrue(content.contains("match /livoIdAudit/{auditId}"))
    assertTrue(content.contains("match /flaggedDuplicates/{dupId}"))
    assertTrue(content.contains("function getServerCustomIdRole()"))
    assertTrue(content.contains("function isAllowedCustomIdForRole(idStr, role)"))
    assertTrue(content.contains("getAfter("))
    assertTrue(content.contains("request.time > existing().tempExpiresAt"))
    assertTrue(content.contains("allow delete: if false;"))
    assertTrue(content.contains("idStr.size() >= 1 && idStr.size() <= 3"))
    assertTrue(content.contains("idStr.size() >= 4 && idStr.size() <= 5"))
    assertTrue(content.contains("idStr.size() >= 6 && idStr.size() <= 8"))
  }

  @Test
  fun animatedIdBanner_autoFontSizing_scalesSmoothlyFromShortToVeryLong() {
    val boxW = 280f * com.example.ui.components.MiloCustomIdBannerSpec.RED_BOX_WIDTH_FRACTION
    val boxH = (280f / com.example.ui.components.MiloCustomIdBannerSpec.ASPECT_RATIO) *
      com.example.ui.components.MiloCustomIdBannerSpec.RED_BOX_HEIGHT_FRACTION

    val shortSize = com.example.ui.components.estimateAutoIdFontSizeSp("12345", boxW, boxH, minFontSizeSp = 6f, maxFontSizeSp = 26f)
    val mediumSize = com.example.ui.components.estimateAutoIdFontSizeSp("12345678", boxW, boxH, minFontSizeSp = 6f, maxFontSizeSp = 26f)
    val longSize = com.example.ui.components.estimateAutoIdFontSizeSp("123456789012", boxW, boxH, minFontSizeSp = 6f, maxFontSizeSp = 26f)
    val veryLongSize = com.example.ui.components.estimateAutoIdFontSizeSp("123456789012345678901234", boxW, boxH, minFontSizeSp = 6f, maxFontSizeSp = 26f)

    assertTrue("Short ID ($shortSize) should be larger than or equal to medium ($mediumSize)", shortSize >= mediumSize)
    assertTrue("Medium ID ($mediumSize) should be larger than long ($longSize)", mediumSize > longSize)
    assertTrue("Long ID ($longSize) should be larger than very long ($veryLongSize)", longSize > veryLongSize)
    assertTrue("Very long ID ($veryLongSize) must stay >= minFontSizeSp (6f)", veryLongSize >= 6f)
    assertTrue("Short ID ($shortSize) must stay <= maxFontSizeSp (26f)", shortSize <= 26f)
  }
}
