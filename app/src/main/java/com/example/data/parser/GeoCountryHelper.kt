package com.example.data.parser

import java.util.Locale

data class GeoCountryInfo(
    val code: String,
    val nameFa: String
)

object GeoCountryHelper {

    private val countryNamesFa = mapOf(
        "DE" to "آلمان",
        "NL" to "هلند",
        "US" to "آمریکا",
        "GB" to "انگلیس",
        "UK" to "انگلیس",
        "FR" to "فرانسه",
        "FI" to "فنلاند",
        "SE" to "سوئد",
        "CH" to "سوئیس",
        "CA" to "کانادا",
        "TR" to "ترکیه",
        "AE" to "امارات",
        "SG" to "سنگاپور",
        "JP" to "ژاپن",
        "KR" to "کره جنوبی",
        "PL" to "لهستان",
        "AT" to "اتریش",
        "IT" to "ایتالیا",
        "ES" to "اسپانیا",
        "NO" to "نروژ",
        "DK" to "دانمارک",
        "IE" to "ایرلند",
        "BE" to "بلژیک",
        "CZ" to "چک",
        "RO" to "رومانی",
        "HU" to "مجارستان",
        "UA" to "اوکراین",
        "RU" to "روسیه",
        "IR" to "ایران",
        "IN" to "هند",
        "HK" to "هنگ‌کنگ",
        "TW" to "تایوان",
        "AU" to "استرالیا",
        "BR" to "برزیل",
        "LV" to "لتونی",
        "EE" to "استونی",
        "LT" to "لیتوانی",
        "BG" to "بلغارستان",
        "LU" to "لوکزامبورگ",
        "MD" to "مولداوی",
        "AM" to "ارمنستان",
        "GE" to "گرجستان",
        "AZ" to "آذربایجان",
        "KZ" to "قزاقستان",
        "UN" to "نامشخص"
    )

    private val keywordPatterns: List<Pair<String, Regex>> = listOf(
        "DE" to Regex("""\b(germany|deutschland|frankfurt|munich|berlin|de)\b""", RegexOption.IGNORE_CASE),
        "NL" to Regex("""\b(netherlands|holland|amsterdam|rotterdam|nl)\b""", RegexOption.IGNORE_CASE),
        "US" to Regex("""\b(usa|united\s*states|new\s*york|los\s*angeles|dallas|miami|seattle|chicago|us)\b""", RegexOption.IGNORE_CASE),
        "GB" to Regex("""\b(uk|united\s*kingdom|britain|london|manchester|gb)\b""", RegexOption.IGNORE_CASE),
        "FR" to Regex("""\b(france|paris|marseille|strasbourg|fr)\b""", RegexOption.IGNORE_CASE),
        "FI" to Regex("""\b(finland|helsinki|fi)\b""", RegexOption.IGNORE_CASE),
        "SE" to Regex("""\b(sweden|stockholm|se)\b""", RegexOption.IGNORE_CASE),
        "CH" to Regex("""\b(switzerland|zurich|geneva|ch)\b""", RegexOption.IGNORE_CASE),
        "CA" to Regex("""\b(canada|toronto|montreal|vancouver|ca)\b""", RegexOption.IGNORE_CASE),
        "TR" to Regex("""\b(turkey|turkiye|istanbul|ankara|tr)\b""", RegexOption.IGNORE_CASE),
        "AE" to Regex("""\b(uae|dubai|emirates|abu\s*dhabi|ae)\b""", RegexOption.IGNORE_CASE),
        "SG" to Regex("""\b(singapore|sg)\b""", RegexOption.IGNORE_CASE),
        "JP" to Regex("""\b(japan|tokyo|osaka|jp)\b""", RegexOption.IGNORE_CASE),
        "KR" to Regex("""\b(korea|seoul|kr)\b""", RegexOption.IGNORE_CASE),
        "PL" to Regex("""\b(poland|warsaw|pl)\b""", RegexOption.IGNORE_CASE),
        "AT" to Regex("""\b(austria|vienna|at)\b""", RegexOption.IGNORE_CASE),
        "IT" to Regex("""\b(italy|milan|rome|it)\b""", RegexOption.IGNORE_CASE),
        "ES" to Regex("""\b(spain|madrid|barcelona|es)\b""", RegexOption.IGNORE_CASE),
        "HK" to Regex("""\b(hong\s*kong|hk)\b""", RegexOption.IGNORE_CASE),
        "AU" to Regex("""\b(australia|sydney|melbourne|au)\b""", RegexOption.IGNORE_CASE),
        "LV" to Regex("""\b(latvia|riga|lv)\b""", RegexOption.IGNORE_CASE),
        "EE" to Regex("""\b(estonia|tallinn|ee)\b""", RegexOption.IGNORE_CASE),
        "LT" to Regex("""\b(lithuania|vilnius|lt)\b""", RegexOption.IGNORE_CASE),
        "RO" to Regex("""\b(romania|bucharest|ro)\b""", RegexOption.IGNORE_CASE),
        "UA" to Regex("""\b(ukraine|kyiv|ua)\b""", RegexOption.IGNORE_CASE),
        "RU" to Regex("""\b(russia|moscow|ru)\b""", RegexOption.IGNORE_CASE),
        "IN" to Regex("""\b(india|mumbai|delhi|in)\b""", RegexOption.IGNORE_CASE),
        "AM" to Regex("""\b(armenia|yerevan|am)\b""", RegexOption.IGNORE_CASE),
        "GE" to Regex("""\b(georgia|tbilisi|ge)\b""", RegexOption.IGNORE_CASE)
    )

    fun detect(name: String, host: String): GeoCountryInfo {
        val flagCode = extractFlagCountryCode(name)
        if (flagCode != null) {
            val normalized = if (flagCode == "UK") "GB" else flagCode
            return GeoCountryInfo(normalized, countryNameFa(normalized))
        }

        val combined = "$name $host"
        for ((code, regex) in keywordPatterns) {
            if (regex.containsMatchIn(combined)) {
                return GeoCountryInfo(code, countryNameFa(code))
            }
        }

        val tld = host.substringAfterLast('.', "").uppercase(Locale.US)
        if (tld.length == 2 && countryNamesFa.containsKey(tld)) {
            val normalized = if (tld == "UK") "GB" else tld
            return GeoCountryInfo(normalized, countryNameFa(normalized))
        }

        return GeoCountryInfo("UN", "نامشخص")
    }

    private fun extractFlagCountryCode(text: String): String? {
        val cps = text.codePoints().toArray()
        for (i in 0 until cps.size - 1) {
            val first = cps[i]
            val second = cps[i + 1]
            if (first in 0x1F1E6..0x1F1FF && second in 0x1F1E6..0x1F1FF) {
                val c1 = ('A'.code + (first - 0x1F1E6)).toChar()
                val c2 = ('A'.code + (second - 0x1F1E6)).toChar()
                return "$c1$c2"
            }
        }
        return null
    }

    fun countryNameFa(code: String): String {
        return countryNamesFa[code.uppercase(Locale.US)] ?: "نامشخص"
    }

    fun flagEmoji(code: String): String {
        val clean = code.trim().uppercase(Locale.US)
        if (clean.length != 2 || clean == "UN" || !clean.all { it in 'A'..'Z' }) {
            return "🌐"
        }
        val first = 0x1F1E6 + (clean[0].code - 'A'.code)
        val second = 0x1F1E6 + (clean[1].code - 'A'.code)
        return String(Character.toChars(first)) + String(Character.toChars(second))
    }
}
