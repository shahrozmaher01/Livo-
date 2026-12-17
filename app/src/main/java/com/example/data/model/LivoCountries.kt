package com.example.data.model

data class LivoCountry(
  val code: String,
  val name: String,
  val flag: String,
  val dialCode: String = "+1"
)

object LivoCountries {
  val ALL: List<LivoCountry> = listOf(
    LivoCountry("PK", "Pakistan", "🇵🇰", "+92"),
    LivoCountry("IN", "India", "🇮🇳", "+91"),
    LivoCountry("BD", "Bangladesh", "🇧🇩", "+880"),
    LivoCountry("AE", "United Arab Emirates", "🇦🇪", "+971"),
    LivoCountry("SA", "Saudi Arabia", "🇸🇦", "+966"),
    LivoCountry("US", "United States", "🇺🇸", "+1"),
    LivoCountry("GB", "United Kingdom", "🇬🇧", "+44"),
    LivoCountry("CA", "Canada", "🇨🇦", "+1"),
    LivoCountry("AU", "Australia", "🇦🇺", "+61"),
    LivoCountry("DE", "Germany", "🇩🇪", "+49"),
    LivoCountry("FR", "France", "🇫🇷", "+33"),
    LivoCountry("IT", "Italy", "🇮🇹", "+39"),
    LivoCountry("ES", "Spain", "🇪🇸", "+34"),
    LivoCountry("TR", "Turkey", "🇹🇷", "+90"),
    LivoCountry("EG", "Egypt", "🇪🇬", "+20"),
    LivoCountry("ID", "Indonesia", "🇮🇩", "+62"),
    LivoCountry("MY", "Malaysia", "🇲🇾", "+60"),
    LivoCountry("PH", "Philippines", "🇵🇭", "+63"),
    LivoCountry("TH", "Thailand", "🇹🇭", "+66"),
    LivoCountry("VN", "Vietnam", "🇻🇳", "+84"),
    LivoCountry("JP", "Japan", "🇯🇵", "+81"),
    LivoCountry("KR", "South Korea", "🇰🇷", "+82"),
    LivoCountry("CN", "China", "🇨🇳", "+86"),
    LivoCountry("SG", "Singapore", "🇸🇬", "+65"),
    LivoCountry("QA", "Qatar", "🇶🇦", "+974"),
    LivoCountry("KW", "Kuwait", "🇰🇼", "+965"),
    LivoCountry("OM", "Oman", "🇴🇲", "+968"),
    LivoCountry("BH", "Bahrain", "🇧🇭", "+973"),
    LivoCountry("JO", "Jordan", "🇯🇴", "+962"),
    LivoCountry("LB", "Lebanon", "🇱🇧", "+961"),
    LivoCountry("IQ", "Iraq", "🇮🇶", "+964"),
    LivoCountry("MA", "Morocco", "🇲🇦", "+212"),
    LivoCountry("DZ", "Algeria", "🇩🇿", "+213"),
    LivoCountry("TN", "Tunisia", "🇹🇳", "+216"),
    LivoCountry("NG", "Nigeria", "🇳🇬", "+234"),
    LivoCountry("KE", "Kenya", "🇰🇪", "+254"),
    LivoCountry("ZA", "South Africa", "🇿🇦", "+27"),
    LivoCountry("GH", "Ghana", "🇬🇭", "+233"),
    LivoCountry("ET", "Ethiopia", "🇪🇹", "+251"),
    LivoCountry("BR", "Brazil", "🇧🇷", "+55"),
    LivoCountry("MX", "Mexico", "🇲🇽", "+52"),
    LivoCountry("AR", "Argentina", "🇦🇷", "+54"),
    LivoCountry("CO", "Colombia", "🇨🇴", "+57"),
    LivoCountry("CL", "Chile", "🇨🇱", "+56"),
    LivoCountry("PE", "Peru", "🇵🇪", "+51"),
    LivoCountry("RU", "Russia", "🇷🇺", "+7"),
    LivoCountry("UA", "Ukraine", "🇺🇦", "+380"),
    LivoCountry("PL", "Poland", "🇵🇱", "+48"),
    LivoCountry("NL", "Netherlands", "🇳🇱", "+31"),
    LivoCountry("BE", "Belgium", "🇧🇪", "+32"),
    LivoCountry("CH", "Switzerland", "🇨🇭", "+41"),
    LivoCountry("SE", "Sweden", "🇸🇪", "+46"),
    LivoCountry("NO", "Norway", "🇳🇴", "+47"),
    LivoCountry("DK", "Denmark", "🇩🇰", "+45"),
    LivoCountry("FI", "Finland", "🇫🇮", "+358"),
    LivoCountry("AT", "Austria", "🇦🇹", "+43"),
    LivoCountry("PT", "Portugal", "🇵🇹", "+351"),
    LivoCountry("GR", "Greece", "🇬🇷", "+30"),
    LivoCountry("IE", "Ireland", "🇮🇪", "+353"),
    LivoCountry("NZ", "New Zealand", "🇳🇿", "+64"),
    LivoCountry("NP", "Nepal", "🇳🇵", "+977"),
    LivoCountry("LK", "Sri Lanka", "🇱🇰", "+94"),
    LivoCountry("AF", "Afghanistan", "🇦🇫", "+93"),
    LivoCountry("IR", "Iran", "🇮🇷", "+98"),
    LivoCountry("AZ", "Azerbaijan", "🇦🇿", "+994"),
    LivoCountry("KZ", "Kazakhstan", "🇰🇿", "+7"),
    LivoCountry("UZ", "Uzbekistan", "🇺🇿", "+998"),
    LivoCountry("MM", "Myanmar", "🇲🇲", "+95"),
    LivoCountry("KH", "Cambodia", "🇰🇭", "+855"),
    LivoCountry("TW", "Taiwan", "🇹🇼", "+886"),
    LivoCountry("HK", "Hong Kong", "🇭🇰", "+852"),
    LivoCountry("IL", "Israel", "🇮🇱", "+972"),
    LivoCountry("RO", "Romania", "🇷🇴", "+40"),
    LivoCountry("CZ", "Czechia", "🇨🇿", "+420"),
    LivoCountry("HU", "Hungary", "🇭🇺", "+36"),
    LivoCountry("SY", "Syria", "🇸🇾", "+963"),
    LivoCountry("YE", "Yemen", "🇾🇪", "+967"),
    LivoCountry("PS", "Palestine", "🇵🇸", "+970"),
    LivoCountry("SD", "Sudan", "🇸🇩", "+249"),
    LivoCountry("LY", "Libya", "🇱🇾", "+218"),
    LivoCountry("SO", "Somalia", "🇸🇴", "+252"),
    LivoCountry("TZ", "Tanzania", "🇹🇿", "+255"),
    LivoCountry("UG", "Uganda", "🇺🇬", "+256"),
    LivoCountry("SN", "Senegal", "🇸🇳", "+221"),
    LivoCountry("CI", "Cote d'Ivoire", "🇨🇮", "+225"),
    LivoCountry("CM", "Cameroon", "🇨🇲", "+237"),
    LivoCountry("MV", "Maldives", "🇲🇻", "+960"),
    LivoCountry("BT", "Bhutan", "🇧🇹", "+975"),
    LivoCountry("BN", "Brunei", "🇧🇳", "+673"),
    LivoCountry("LA", "Laos", "🇱🇦", "+856"),
    LivoCountry("MN", "Mongolia", "🇲🇳", "+976"),
    LivoCountry("GE", "Georgia", "🇬🇪", "+995"),
    LivoCountry("AM", "Armenia", "🇦🇲", "+374"),
    LivoCountry("KG", "Kyrgyzstan", "🇰🇬", "+996"),
    LivoCountry("TJ", "Tajikistan", "🇹🇯", "+992"),
    LivoCountry("TM", "Turkmenistan", "🇹🇲", "+993"),
    LivoCountry("RS", "Serbia", "🇷🇸", "+381"),
    LivoCountry("HR", "Croatia", "🇭🇷", "+385"),
    LivoCountry("BG", "Bulgaria", "🇧🇬", "+359"),
    LivoCountry("SK", "Slovakia", "🇸🇰", "+421"),
    LivoCountry("SI", "Slovenia", "🇸🇮", "+386"),
    LivoCountry("LT", "Lithuania", "🇱🇹", "+370"),
    LivoCountry("LV", "Latvia", "🇱🇻", "+371"),
    LivoCountry("EE", "Estonia", "🇪🇪", "+372"),
    LivoCountry("BY", "Belarus", "🇧🇾", "+375"),
    LivoCountry("VE", "Venezuela", "🇻🇪", "+58"),
    LivoCountry("EC", "Ecuador", "🇪🇨", "+593"),
    LivoCountry("BO", "Bolivia", "🇧🇴", "+591"),
    LivoCountry("PY", "Paraguay", "🇵🇾", "+595"),
    LivoCountry("UY", "Uruguay", "🇺🇾", "+598"),
    LivoCountry("DO", "Dominican Republic", "🇩🇴", "+1"),
    LivoCountry("PR", "Puerto Rico", "🇵🇷", "+1"),
    LivoCountry("CR", "Costa Rica", "🇨🇷", "+506"),
    LivoCountry("PA", "Panama", "🇵🇦", "+507"),
    LivoCountry("GT", "Guatemala", "🇬🇹", "+502")
  )

  fun findByCodeOrName(codeOrName: String?): LivoCountry? {
    val q = codeOrName?.trim().orEmpty()
    if (q.isBlank()) return null
    return ALL.firstOrNull {
      it.code.equals(q, ignoreCase = true) ||
        it.name.equals(q, ignoreCase = true) ||
        it.dialCode.equals(q, ignoreCase = true)
    }
  }

  fun findByCode(code: String?): LivoCountry? = findByCodeOrName(code)

  fun findByDialCodeOrQuery(query: String): List<LivoCountry> {
    val q = query.trim()
    if (q.isBlank()) return ALL
    val cleanDigits = q.removePrefix("+")
    return ALL.filter { c ->
      c.name.contains(q, ignoreCase = true) ||
        c.code.contains(q, ignoreCase = true) ||
        c.dialCode.contains(q, ignoreCase = true) ||
        (cleanDigits.isNotEmpty() && c.dialCode.removePrefix("+").contains(cleanDigits))
    }
  }

  fun normalizeE164(dialCode: String, nationalNumber: String): String {
    val raw = nationalNumber.trim()
    if (raw.startsWith("+")) {
      val digits = raw.filter { it.isDigit() }
      return if (digits.isNotEmpty()) "+$digits" else ""
    }
    val ccDigits = dialCode.filter { it.isDigit() }
    var localDigits = raw.filter { it.isDigit() }
    if (localDigits.startsWith("00") && localDigits.length > 6) {
      return "+${localDigits.drop(2)}"
    }
    if (localDigits.startsWith("0") && localDigits.length > 6) {
      localDigits = localDigits.dropWhile { it == '0' }
    }
    if (ccDigits.isBlank() || localDigits.isBlank()) return ""
    return "+$ccDigits$localDigits"
  }

  fun isValidE164(e164: String): Boolean {
    return Regex("^\\+[1-9][0-9]{6,14}$").matches(e164.trim())
  }

  fun flagFor(code: String?): String {
    return findByCodeOrName(code)?.flag ?: ""
  }

  fun displayLabel(code: String?, countryName: String? = null, flag: String? = null): String {
    val resolved = findByCodeOrName(code) ?: findByCodeOrName(countryName)
    val f = flag?.takeIf { it.isNotBlank() } ?: resolved?.flag.orEmpty()
    val n = countryName?.takeIf { it.isNotBlank() } ?: resolved?.name ?: code.orEmpty()
    return if (n.isBlank()) "" else if (f.isNotBlank()) "$f $n" else n
  }
}
