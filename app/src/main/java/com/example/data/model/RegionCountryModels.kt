package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * Canonical 8-Region catalog for Milo's global community partitioning.
 * Every country belongs to strictly one region (Turkey is included in EUROPE).
 */
enum class MiloRegion(
  val code: String,
  val displayName: String,
  val shortName: String,
  val emoji: String,
  val description: String,
  val accentColorHex: Long
) {
  SOUTH_ASIA(
    code = "SOUTH_ASIA",
    displayName = "South Asia",
    shortName = "South Asia",
    emoji = "🌏",
    description = "Pakistan, India, Bangladesh, Nepal, Sri Lanka & neighbors",
    accentColorHex = 0xFFFF9800L
  ),
  GULF(
    code = "GULF",
    displayName = "Gulf Countries",
    shortName = "Gulf",
    emoji = "🏜️",
    description = "UAE, Saudi Arabia, Qatar, Kuwait, Oman, Bahrain & MENA Gulf",
    accentColorHex = 0xFFFFC107L
  ),
  EUROPE(
    code = "EUROPE",
    displayName = "Europe",
    shortName = "Europe",
    emoji = "🌍",
    description = "UK, Germany, France, Italy, Spain, Turkey & across Europe",
    accentColorHex = 0xFF42A5F5L
  ),
  EAST_ASIA(
    code = "EAST_ASIA",
    displayName = "East Asia",
    shortName = "East Asia",
    emoji = "🏯",
    description = "Japan, South Korea, China, Taiwan, Hong Kong & Mongolia",
    accentColorHex = 0xFFEC407AL
  ),
  SOUTHEAST_ASIA(
    code = "SOUTHEAST_ASIA",
    displayName = "Southeast Asia",
    shortName = "SE Asia",
    emoji = "🌴",
    description = "Indonesia, Malaysia, Philippines, Thailand, Vietnam & Singapore",
    accentColorHex = 0xFF26A69AL
  ),
  NORTH_AMERICA(
    code = "NORTH_AMERICA",
    displayName = "North America",
    shortName = "N. America",
    emoji = "🗽",
    description = "United States, Canada, Mexico & Central America",
    accentColorHex = 0xFF7E57C2L
  ),
  AFRICA(
    code = "AFRICA",
    displayName = "Africa",
    shortName = "Africa",
    emoji = "🦁",
    description = "Egypt, Morocco, Nigeria, Kenya, South Africa & across Africa",
    accentColorHex = 0xFF66BB6AL
  ),
  SOUTH_AMERICA(
    code = "SOUTH_AMERICA",
    displayName = "South America",
    shortName = "S. America",
    emoji = "🌎",
    description = "Brazil, Argentina, Colombia, Chile, Peru & neighbors",
    accentColorHex = 0xFFFF7043L
  );

  companion object {
    fun fromCode(code: String?): MiloRegion? {
      val clean = code?.trim().orEmpty()
      if (clean.isBlank()) return null
      return entries.firstOrNull {
        it.code.equals(clean, ignoreCase = true) ||
          it.displayName.equals(clean, ignoreCase = true) ||
          it.shortName.equals(clean, ignoreCase = true)
      }
    }
  }
}

data class RegionCountry(
  val code: String,
  val name: String,
  val flag: String,
  val regionCode: String,
  val dialCode: String = "+1"
) {
  val region: MiloRegion
    get() = MiloRegion.fromCode(regionCode) ?: MiloRegion.SOUTH_ASIA
}

object RegionCountryCatalog {
  val REGIONS: List<MiloRegion> = MiloRegion.entries

  /**
   * Authoritative country-to-region mapping.
   * Each ISO country code appears strictly ONCE across all 8 regions.
   * Turkey (TR) is strictly assigned to EUROPE.
   */
  val COUNTRIES: List<RegionCountry> = listOf(
    // 1. SOUTH_ASIA
    RegionCountry("PK", "Pakistan", "🇵🇰", MiloRegion.SOUTH_ASIA.code, "+92"),
    RegionCountry("IN", "India", "🇮🇳", MiloRegion.SOUTH_ASIA.code, "+91"),
    RegionCountry("BD", "Bangladesh", "🇧🇩", MiloRegion.SOUTH_ASIA.code, "+880"),
    RegionCountry("NP", "Nepal", "🇳🇵", MiloRegion.SOUTH_ASIA.code, "+977"),
    RegionCountry("LK", "Sri Lanka", "🇱🇰", MiloRegion.SOUTH_ASIA.code, "+94"),
    RegionCountry("AF", "Afghanistan", "🇦🇫", MiloRegion.SOUTH_ASIA.code, "+93"),
    RegionCountry("MV", "Maldives", "🇲🇻", MiloRegion.SOUTH_ASIA.code, "+960"),
    RegionCountry("BT", "Bhutan", "🇧🇹", MiloRegion.SOUTH_ASIA.code, "+975"),

    // 2. GULF (Gulf Countries)
    RegionCountry("AE", "United Arab Emirates", "🇦🇪", MiloRegion.GULF.code, "+971"),
    RegionCountry("SA", "Saudi Arabia", "🇸🇦", MiloRegion.GULF.code, "+966"),
    RegionCountry("QA", "Qatar", "🇶🇦", MiloRegion.GULF.code, "+974"),
    RegionCountry("KW", "Kuwait", "🇰🇼", MiloRegion.GULF.code, "+965"),
    RegionCountry("OM", "Oman", "🇴🇲", MiloRegion.GULF.code, "+968"),
    RegionCountry("BH", "Bahrain", "🇧🇭", MiloRegion.GULF.code, "+973"),
    RegionCountry("IQ", "Iraq", "🇮🇶", MiloRegion.GULF.code, "+964"),
    RegionCountry("YE", "Yemen", "🇾🇪", MiloRegion.GULF.code, "+967"),
    RegionCountry("JO", "Jordan", "🇯🇴", MiloRegion.GULF.code, "+962"),
    RegionCountry("LB", "Lebanon", "🇱🇧", MiloRegion.GULF.code, "+961"),
    RegionCountry("SY", "Syria", "🇸🇾", MiloRegion.GULF.code, "+963"),
    RegionCountry("PS", "Palestine", "🇵🇸", MiloRegion.GULF.code, "+970"),
    RegionCountry("IR", "Iran", "🇮🇷", MiloRegion.GULF.code, "+98"),

    // 3. EUROPE (Turkey included strictly here)
    RegionCountry("TR", "Turkey", "🇹🇷", MiloRegion.EUROPE.code, "+90"),
    RegionCountry("GB", "United Kingdom", "🇬🇧", MiloRegion.EUROPE.code, "+44"),
    RegionCountry("DE", "Germany", "🇩🇪", MiloRegion.EUROPE.code, "+49"),
    RegionCountry("FR", "France", "🇫🇷", MiloRegion.EUROPE.code, "+33"),
    RegionCountry("IT", "Italy", "🇮🇹", MiloRegion.EUROPE.code, "+39"),
    RegionCountry("ES", "Spain", "🇪🇸", MiloRegion.EUROPE.code, "+34"),
    RegionCountry("NL", "Netherlands", "🇳🇱", MiloRegion.EUROPE.code, "+31"),
    RegionCountry("BE", "Belgium", "🇧🇪", MiloRegion.EUROPE.code, "+32"),
    RegionCountry("CH", "Switzerland", "🇨🇭", MiloRegion.EUROPE.code, "+41"),
    RegionCountry("AT", "Austria", "🇦🇹", MiloRegion.EUROPE.code, "+43"),
    RegionCountry("SE", "Sweden", "🇸🇪", MiloRegion.EUROPE.code, "+46"),
    RegionCountry("NO", "Norway", "🇳🇴", MiloRegion.EUROPE.code, "+47"),
    RegionCountry("DK", "Denmark", "🇩🇰", MiloRegion.EUROPE.code, "+45"),
    RegionCountry("FI", "Finland", "🇫🇮", MiloRegion.EUROPE.code, "+358"),
    RegionCountry("PT", "Portugal", "🇵🇹", MiloRegion.EUROPE.code, "+351"),
    RegionCountry("GR", "Greece", "🇬🇷", MiloRegion.EUROPE.code, "+30"),
    RegionCountry("IE", "Ireland", "🇮🇪", MiloRegion.EUROPE.code, "+353"),
    RegionCountry("PL", "Poland", "🇵🇱", MiloRegion.EUROPE.code, "+48"),
    RegionCountry("CZ", "Czechia", "🇨🇿", MiloRegion.EUROPE.code, "+420"),
    RegionCountry("HU", "Hungary", "🇭🇺", MiloRegion.EUROPE.code, "+36"),
    RegionCountry("RO", "Romania", "🇷🇴", MiloRegion.EUROPE.code, "+40"),
    RegionCountry("BG", "Bulgaria", "🇧🇬", MiloRegion.EUROPE.code, "+359"),
    RegionCountry("HR", "Croatia", "🇭🇷", MiloRegion.EUROPE.code, "+385"),
    RegionCountry("RS", "Serbia", "🇷🇸", MiloRegion.EUROPE.code, "+381"),
    RegionCountry("SK", "Slovakia", "🇸🇰", MiloRegion.EUROPE.code, "+421"),
    RegionCountry("SI", "Slovenia", "🇸🇮", MiloRegion.EUROPE.code, "+386"),
    RegionCountry("LT", "Lithuania", "🇱🇹", MiloRegion.EUROPE.code, "+370"),
    RegionCountry("LV", "Latvia", "🇱🇻", MiloRegion.EUROPE.code, "+371"),
    RegionCountry("EE", "Estonia", "🇪🇪", MiloRegion.EUROPE.code, "+372"),
    RegionCountry("UA", "Ukraine", "🇺🇦", MiloRegion.EUROPE.code, "+380"),
    RegionCountry("BY", "Belarus", "🇧🇾", MiloRegion.EUROPE.code, "+375"),
    RegionCountry("RU", "Russia", "🇷🇺", MiloRegion.EUROPE.code, "+7"),
    RegionCountry("GE", "Georgia", "🇬🇪", MiloRegion.EUROPE.code, "+995"),
    RegionCountry("AM", "Armenia", "🇦🇲", MiloRegion.EUROPE.code, "+374"),
    RegionCountry("AZ", "Azerbaijan", "🇦🇿", MiloRegion.EUROPE.code, "+994"),

    // 4. EAST_ASIA
    RegionCountry("JP", "Japan", "🇯🇵", MiloRegion.EAST_ASIA.code, "+81"),
    RegionCountry("KR", "South Korea", "🇰🇷", MiloRegion.EAST_ASIA.code, "+82"),
    RegionCountry("CN", "China", "🇨🇳", MiloRegion.EAST_ASIA.code, "+86"),
    RegionCountry("TW", "Taiwan", "🇹🇼", MiloRegion.EAST_ASIA.code, "+886"),
    RegionCountry("HK", "Hong Kong", "🇭🇰", MiloRegion.EAST_ASIA.code, "+852"),
    RegionCountry("MO", "Macau", "🇲🇴", MiloRegion.EAST_ASIA.code, "+853"),
    RegionCountry("MN", "Mongolia", "🇲🇳", MiloRegion.EAST_ASIA.code, "+976"),

    // 5. SOUTHEAST_ASIA
    RegionCountry("ID", "Indonesia", "🇮🇩", MiloRegion.SOUTHEAST_ASIA.code, "+62"),
    RegionCountry("MY", "Malaysia", "🇲🇾", MiloRegion.SOUTHEAST_ASIA.code, "+60"),
    RegionCountry("PH", "Philippines", "🇵🇭", MiloRegion.SOUTHEAST_ASIA.code, "+63"),
    RegionCountry("TH", "Thailand", "🇹🇭", MiloRegion.SOUTHEAST_ASIA.code, "+66"),
    RegionCountry("VN", "Vietnam", "🇻🇳", MiloRegion.SOUTHEAST_ASIA.code, "+84"),
    RegionCountry("SG", "Singapore", "🇸🇬", MiloRegion.SOUTHEAST_ASIA.code, "+65"),
    RegionCountry("MM", "Myanmar", "🇲🇲", MiloRegion.SOUTHEAST_ASIA.code, "+95"),
    RegionCountry("KH", "Cambodia", "🇰🇭", MiloRegion.SOUTHEAST_ASIA.code, "+855"),
    RegionCountry("LA", "Laos", "🇱🇦", MiloRegion.SOUTHEAST_ASIA.code, "+856"),
    RegionCountry("BN", "Brunei", "🇧🇳", MiloRegion.SOUTHEAST_ASIA.code, "+673"),

    // 6. NORTH_AMERICA
    RegionCountry("US", "United States", "🇺🇸", MiloRegion.NORTH_AMERICA.code, "+1"),
    RegionCountry("CA", "Canada", "🇨🇦", MiloRegion.NORTH_AMERICA.code, "+1"),
    RegionCountry("MX", "Mexico", "🇲🇽", MiloRegion.NORTH_AMERICA.code, "+52"),
    RegionCountry("CR", "Costa Rica", "🇨🇷", MiloRegion.NORTH_AMERICA.code, "+506"),
    RegionCountry("PA", "Panama", "🇵🇦", MiloRegion.NORTH_AMERICA.code, "+507"),
    RegionCountry("GT", "Guatemala", "🇬🇹", MiloRegion.NORTH_AMERICA.code, "+502"),
    RegionCountry("DO", "Dominican Republic", "🇩🇴", MiloRegion.NORTH_AMERICA.code, "+1"),
    RegionCountry("PR", "Puerto Rico", "🇵🇷", MiloRegion.NORTH_AMERICA.code, "+1"),
    RegionCountry("JM", "Jamaica", "🇯🇲", MiloRegion.NORTH_AMERICA.code, "+1"),
    RegionCountry("TT", "Trinidad & Tobago", "🇹🇹", MiloRegion.NORTH_AMERICA.code, "+1"),

    // 7. AFRICA
    RegionCountry("EG", "Egypt", "🇪🇬", MiloRegion.AFRICA.code, "+20"),
    RegionCountry("MA", "Morocco", "🇲🇦", MiloRegion.AFRICA.code, "+212"),
    RegionCountry("DZ", "Algeria", "🇩🇿", MiloRegion.AFRICA.code, "+213"),
    RegionCountry("TN", "Tunisia", "🇹🇳", MiloRegion.AFRICA.code, "+216"),
    RegionCountry("LY", "Libya", "🇱🇾", MiloRegion.AFRICA.code, "+218"),
    RegionCountry("SD", "Sudan", "🇸🇩", MiloRegion.AFRICA.code, "+249"),
    RegionCountry("NG", "Nigeria", "🇳🇬", MiloRegion.AFRICA.code, "+234"),
    RegionCountry("KE", "Kenya", "🇰🇪", MiloRegion.AFRICA.code, "+254"),
    RegionCountry("ZA", "South Africa", "🇿🇦", MiloRegion.AFRICA.code, "+27"),
    RegionCountry("GH", "Ghana", "🇬🇭", MiloRegion.AFRICA.code, "+233"),
    RegionCountry("ET", "Ethiopia", "🇪🇹", MiloRegion.AFRICA.code, "+251"),
    RegionCountry("TZ", "Tanzania", "🇹🇿", MiloRegion.AFRICA.code, "+255"),
    RegionCountry("UG", "Uganda", "🇺🇬", MiloRegion.AFRICA.code, "+256"),
    RegionCountry("SO", "Somalia", "🇸🇴", MiloRegion.AFRICA.code, "+252"),
    RegionCountry("SN", "Senegal", "🇸🇳", MiloRegion.AFRICA.code, "+221"),
    RegionCountry("CI", "Cote d'Ivoire", "🇨🇮", MiloRegion.AFRICA.code, "+225"),
    RegionCountry("CM", "Cameroon", "🇨🇲", MiloRegion.AFRICA.code, "+237"),

    // 8. SOUTH_AMERICA
    RegionCountry("BR", "Brazil", "🇧🇷", MiloRegion.SOUTH_AMERICA.code, "+55"),
    RegionCountry("AR", "Argentina", "🇦🇷", MiloRegion.SOUTH_AMERICA.code, "+54"),
    RegionCountry("CO", "Colombia", "🇨🇴", MiloRegion.SOUTH_AMERICA.code, "+57"),
    RegionCountry("CL", "Chile", "🇨🇱", MiloRegion.SOUTH_AMERICA.code, "+56"),
    RegionCountry("PE", "Peru", "🇵🇪", MiloRegion.SOUTH_AMERICA.code, "+51"),
    RegionCountry("VE", "Venezuela", "🇻🇪", MiloRegion.SOUTH_AMERICA.code, "+58"),
    RegionCountry("EC", "Ecuador", "🇪🇨", MiloRegion.SOUTH_AMERICA.code, "+593"),
    RegionCountry("BO", "Bolivia", "🇧🇴", MiloRegion.SOUTH_AMERICA.code, "+591"),
    RegionCountry("PY", "Paraguay", "🇵🇾", MiloRegion.SOUTH_AMERICA.code, "+595"),
    RegionCountry("UY", "Uruguay", "🇺🇾", MiloRegion.SOUTH_AMERICA.code, "+598")
  )

  private val BY_CODE: Map<String, RegionCountry> =
    COUNTRIES.associateBy { it.code.uppercase() }

  private val BY_REGION: Map<String, List<RegionCountry>> =
    COUNTRIES.groupBy { it.regionCode }

  fun findCountry(codeOrName: String?): RegionCountry? {
    val q = codeOrName?.trim().orEmpty()
    if (q.isBlank()) return null
    return BY_CODE[q.uppercase()] ?: COUNTRIES.firstOrNull {
      it.name.equals(q, ignoreCase = true)
    }
  }

  fun findRegion(code: String?): MiloRegion? = MiloRegion.fromCode(code)

  fun regionForCountry(countryCode: String?): MiloRegion? =
    findCountry(countryCode)?.let { findRegion(it.regionCode) }

  fun countriesInRegion(regionCode: String): List<RegionCountry> =
    BY_REGION[regionCode.trim().uppercase()].orEmpty()

  fun countriesInRegion(region: MiloRegion): List<RegionCountry> =
    countriesInRegion(region.code)

  fun isValidRegionCountryPair(regionCode: String?, countryCode: String?): Boolean {
    val region = findRegion(regionCode) ?: return false
    val country = findCountry(countryCode) ?: return false
    return country.regionCode.equals(region.code, ignoreCase = true)
  }

  fun searchCountries(query: String, regionCodeFilter: String? = null): List<RegionCountry> {
    val pool = if (regionCodeFilter.isNullOrBlank()) COUNTRIES else countriesInRegion(regionCodeFilter)
    val q = query.trim()
    if (q.isBlank()) return pool
    return pool.filter { c ->
      c.name.contains(q, ignoreCase = true) ||
        c.code.contains(q, ignoreCase = true) ||
        c.region.displayName.contains(q, ignoreCase = true) ||
        c.dialCode.contains(q, ignoreCase = true)
    }
  }

  fun searchRegions(query: String): List<MiloRegion> {
    val q = query.trim()
    if (q.isBlank()) return REGIONS
    return REGIONS.filter { r ->
      r.displayName.contains(q, ignoreCase = true) ||
        r.shortName.contains(q, ignoreCase = true) ||
        r.code.contains(q, ignoreCase = true) ||
        countriesInRegion(r.code).any { c ->
          c.name.contains(q, ignoreCase = true) || c.code.contains(q, ignoreCase = true)
        }
    }
  }
}

/**
 * Immutable audit record for every initial region lock and Official reassignment.
 */
@Entity(
  tableName = "region_change_history",
  indices = [
    Index(value = ["targetUserId", "timestamp"]),
    Index(value = ["targetLivoId", "timestamp"]),
    Index(value = ["timestamp"])
  ]
)
data class RegionChangeHistoryEntity(
  @PrimaryKey val id: String = "RCH-${UUID.randomUUID().toString().take(12).uppercase()}",
  val targetUserId: String,
  val targetLivoId: Long,
  val targetUserName: String,
  val previousRegionCode: String = "",
  val previousRegionName: String = "",
  val previousCountryCode: String = "",
  val previousCountryName: String = "",
  val newRegionCode: String,
  val newRegionName: String,
  val newCountryCode: String,
  val newCountryName: String,
  val changedByUserId: String,
  val changedByLivoId: Long,
  val changedByName: String,
  val changedByRole: String,
  val reason: String,
  val actionType: String = ACTION_INITIAL_LOCK, // INITIAL_LOCK or OFFICIAL_REASSIGN
  val timestamp: Long = System.currentTimeMillis()
) {
  companion object {
    const val ACTION_INITIAL_LOCK = "INITIAL_LOCK"
    const val ACTION_OFFICIAL_REASSIGN = "OFFICIAL_REASSIGN"
  }
}
