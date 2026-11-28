package com.example.scoretrack.data

import com.example.scoretrack.model.StatGroup
import com.example.scoretrack.model.StatLine
import org.jsoup.Jsoup

// Mackolik maç istatistik sayfasındaki (Opta) takım istatistiklerini okur.
// Sayfada 5 sekme var; her sekmenin başlığı bir listede, tablosu başka bir listede aynı sırayla duruyor.
object MatchStatsParser {

    private val DEFAULT_TITLES = listOf("Genel", "Pas", "Hücum", "Savunma", "Faul")

    // Maç başlamadıysa boş liste döner
    fun parse(html: String): List<StatGroup> {
        val doc = Jsoup.parse(html)
        val widget = doc.selectFirst("#widget-match-live-stats-1") ?: return emptyList()

        val titles = widget.select("ul.Opta-Cf li a").map { it.text().trim() }
        val tables = widget.select("table.Opta-Stats-Bars")

        return tables.mapIndexedNotNull { index, table ->
            val lines = mutableListOf<StatLine>()
            var currentName: String? = null

            // Satırlar ikili geliyor: önce istatistiğin adı (th), sonra değerler (td ... td)
            for (tr in table.select("tr")) {
                val header = tr.selectFirst("th.Opta-Stats-Bars-Text")
                if (header != null) {
                    currentName = header.text().trim()
                    continue
                }
                val values = tr.select("td.Opta-Outer")
                if (currentName != null && values.size >= 2) {
                    lines += StatLine(
                        name = currentName,
                        home = values.first()!!.text().trim(),
                        away = values.last()!!.text().trim()
                    )
                    currentName = null
                }
            }

            if (lines.isEmpty()) null
            else StatGroup(
                title = titles.getOrNull(index) ?: DEFAULT_TITLES.getOrElse(index) { "Diğer" },
                lines = lines
            )
        }
    }
}