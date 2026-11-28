package com.example.scoretrack.model

// Tek bir istatistik satırı: "Toplam Şut   13 - 13"
data class StatLine(
    val name: String,
    val home: String,   // ekranda olduğu gibi gösterilen değer: "%52", "0,98", "13"
    val away: String
) {
    // Çubuk grafik için sayıya çeviriyoruz: "%52" -> 52.0, "0,98" -> 0.98
    val homeValue: Double get() = toNumber(home)
    val awayValue: Double get() = toNumber(away)

    private fun toNumber(text: String): Double =
        text.replace("%", "").replace(",", ".").trim().toDoubleOrNull() ?: 0.0
}

// Bir istatistik grubu: Genel, Pas, Hücum, Savunma, Faul
data class StatGroup(
    val title: String,
    val lines: List<StatLine>
)