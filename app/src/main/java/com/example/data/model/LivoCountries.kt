package com.example.data.model

data class LivoCountry(
  val code: String,
  val name: String,
  val flag: String
)

object LivoCountries {
  val ALL: List<LivoCountry> = listOf(
    LivoCountry("PK", "Pakistan", "🇵🇰"),
    LivoCountry("IN", "India", "🇮🇳"),
    LivoCountry("BD", "Bangladesh", "🇧🇩"),
    LivoCountry("AE", "United Arab Emirates", "🇦🇪"),
    LivoCountry("SA", "Saudi Arabia", "🇸🇦"),
    LivoCountry("US", "United States", "🇺🇸"),
    LivoCountry("GB", "United Kingdom", "🇬🇧"),
    LivoCountry("CA", "Canada", "🇨🇦"),
    LivoCountry("AU", "Australia", "🇦🇺"),
    LivoCountry("DE", "Germany", "🇩🇪"),
    LivoCountry("FR", "France", "🇫🇷"),
    LivoCountry("IT", "Italy", "🇮🇹"),
    LivoCountry("ES", "Spain", "🇪🇸"),
    LivoCountry("TR", "Turkey", "🇹🇷"),
    LivoCountry("EG", "Egypt", "🇪🇬"),
    LivoCountry("ID", "Indonesia", "🇮🇩"),
    LivoCountry("MY", "Malaysia", "🇲🇾"),
    LivoCountry("PH", "Philippines", "🇵🇭"),
    LivoCountry("TH", "Thailand", "🇹🇭"),
    LivoCountry("VN", "Vietnam", "🇻🇳"),
    LivoCountry("JP", "Japan", "🇯🇵"),
    LivoCountry("KR", "South Korea", "🇰🇷"),
    LivoCountry("CN", "China", "🇨🇳"),
    LivoCountry("SG", "Singapore", "🇸🇬"),
    LivoCountry("QA", "Qatar", "🇶🇦"),
    LivoCountry("KW", "Kuwait", "🇰🇼"),
    LivoCountry("OM", "Oman", "🇴🇲"),
    LivoCountry("BH", "Bahrain", "🇧🇭"),
    LivoCountry("JO", "Jordan", "🇯🇴"),
    LivoCountry("LB", "Lebanon", "🇱🇧"),
    LivoCountry("IQ", "Iraq", "🇮🇶"),
    LivoCountry("MA", "Morocco", "🇲🇦"),
    LivoCountry("DZ", "Algeria", "🇩🇿"),
    LivoCountry("TN", "Tunisia", "🇹🇳"),
    LivoCountry("NG", "Nigeria", "🇳🇬"),
    LivoCountry("KE", "Kenya", "🇰🇪"),
    LivoCountry("ZA", "South Africa", "🇿🇦"),
    LivoCountry("GH", "Ghana", "🇬🇭"),
    LivoCountry("ET", "Ethiopia", "🇪🇹"),
    LivoCountry("BR", "Brazil", "🇧🇷"),
    LivoCountry("MX", "Mexico", "🇲🇽"),
    LivoCountry("AR", "Argentina", "🇦🇷"),
    LivoCountry("CO", "Colombia", "🇨🇴"),
    LivoCountry("CL", "Chile", "🇨🇱"),
    LivoCountry("PE", "Peru", "🇵🇪"),
    LivoCountry("RU", "Russia", "🇷🇺"),
    LivoCountry("UA", "Ukraine", "🇺🇦"),
    LivoCountry("PL", "Poland", "🇵🇱"),
    LivoCountry("NL", "Netherlands", "🇳🇱"),
    LivoCountry("BE", "Belgium", "🇧🇪"),
    LivoCountry("CH", "Switzerland", "🇨🇭"),
    LivoCountry("SE", "Sweden", "🇸🇪"),
    LivoCountry("NO", "Norway", "🇳🇴"),
    LivoCountry("DK", "Denmark", "🇩🇰"),
    LivoCountry("FI", "Finland", "🇫🇮"),
    LivoCountry("AT", "Austria", "🇦🇹"),
    LivoCountry("PT", "Portugal", "🇵🇹"),
    LivoCountry("GR", "Greece", "🇬🇷"),
    LivoCountry("IE", "Ireland", "🇮🇪"),
    LivoCountry("NZ", "New Zealand", "🇳🇿"),
    LivoCountry("NP", "Nepal", "🇳🇵"),
    LivoCountry("LK", "Sri Lanka", "🇱🇰"),
    LivoCountry("AF", "Afghanistan", "🇦🇫"),
    LivoCountry("IR", "Iran", "🇮🇷"),
    LivoCountry("AZ", "Azerbaijan", "🇦🇿"),
    LivoCountry("KZ", "Kazakhstan", "🇰🇿"),
    LivoCountry("UZ", "Uzbekistan", "🇺🇿"),
    LivoCountry("MM", "Myanmar", "🇲🇲"),
    LivoCountry("KH", "Cambodia", "🇰🇭"),
    LivoCountry("TW", "Taiwan", "🇹🇼"),
    LivoCountry("HK", "Hong Kong", "🇭🇰"),
    LivoCountry("IL", "Israel", "🇮🇱"),
    LivoCountry("RO", "Romania", "🇷🇴"),
    LivoCountry("CZ", "Czechia", "🇨🇿"),
    LivoCountry("HU", "Hungary", "🇭🇺")
  )

  fun findByCodeOrName(codeOrName: String?): LivoCountry? {
    val q = codeOrName?.trim().orEmpty()
    if (q.isBlank()) return null
    return ALL.firstOrNull { it.code.equals(q, ignoreCase = true) || it.name.equals(q, ignoreCase = true) }
  }

  fun findByCode(code: String?): LivoCountry? = findByCodeOrName(code)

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
