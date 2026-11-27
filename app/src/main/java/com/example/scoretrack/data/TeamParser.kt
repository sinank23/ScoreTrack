package com.example.scoretrack.data

import com.example.scoretrack.model.TeamInfo
import com.example.scoretrack.model.TeamMatch
import com.example.scoretrack.model.TeamPage
import com.example.scoretrack.model.TeamPlayer
import com.example.scoretrack.model.TeamResult
import com.example.scoretrack.model.teamLogo
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

// Mackolik takım sayfalarını (maçlar ve kadro) okur.
object TeamParser {

    private const val M = "p0c-team-matches"
    private const val SQ = "p0c-team-squad__cell-player"

    // ---------------- MAÇLAR ----------------

    fun parseMatches(html: String, teamId: String): TeamPage? {
        val doc = Jsoup.parse(html)

        val infoBlock = doc.selectFirst(".p0c-team-information")
        val info = TeamInfo(
            id = teamId,
            name = infoBlock?.selectFirst(".p0c-team-information__name")?.text()?.trim()
                ?: doc.title().substringBefore(" Fikstür").trim(),
            logo = teamLogo(teamId),
            coach = infoBlock?.selectFirst(".p0c-team-information__item--manager a")?.text()?.trim()
        )

        val table = doc.selectFirst(".$M table") ?: return null

        // Tabloda önce lig satırı geliyor, altında o ligin maçları. Hangi ligde olduğumuzu takip ediyoruz.
        var competitionName = ""
        var competitionId = ""
        val matches = mutableListOf<TeamMatch>()

        for (tr in table.select("tbody > tr.${M}__row")) {
            val league = tr.selectFirst(".${M}__league-link")
            if (league != null) {
                competitionName = league.text().trim()
                competitionId = lastPathSegment(league.attr("href"))
                continue
            }
            parseMatchRow(tr, competitionId, competitionName)?.let { matches += it }
        }

        // Ligleri Mackolik'in verdiği sırada tut (Süper Lig önce gelir),
        // her ligin kendi içinde maçları eskiden yeniye sırala
        val leagueOrder = matches.map { it.competitionId }.distinct()
        val ordered = matches.sortedWith(
            compareBy<TeamMatch>({ leagueOrder.indexOf(it.competitionId) }, { it.kickoffMillis })
        )
        return TeamPage(info = info, matches = ordered)
    }

    private fun parseMatchRow(tr: Element, competitionId: String, competitionName: String): TeamMatch? {
        val button = tr.selectFirst("a.${M}__button") ?: return null
        val home = tr.selectFirst(".${M}__team--home") ?: return null
        val away = tr.selectFirst(".${M}__team--away") ?: return null

        val homeScore = home.selectFirst(".${M}__score")?.text()?.trim()?.takeIf { it.isNotEmpty() }
        val awayScore = away.selectFirst(".${M}__score")?.text()?.trim()?.takeIf { it.isNotEmpty() }

        val result = when {
            button.hasClass("${M}__button--win") -> TeamResult.WIN
            button.hasClass("${M}__button--draw") -> TeamResult.DRAW
            button.hasClass("${M}__button--lose") -> TeamResult.LOSS
            else -> null
        }

        return TeamMatch(
            id = lastPathSegment(button.attr("href")),
            competitionId = competitionId,
            competitionName = competitionName,
            kickoffMillis = (button.attr("data-start-timestamp").toLongOrNull() ?: 0L) * 1000L,
            homeId = lastPathSegment(home.selectFirst("a.${M}__team-name")?.attr("href").orEmpty()),
            homeName = home.selectFirst(".${M}__team-full-name")?.text()?.trim().orEmpty(),
            awayId = lastPathSegment(away.selectFirst("a.${M}__team-name")?.attr("href").orEmpty()),
            awayName = away.selectFirst(".${M}__team-full-name")?.text()?.trim().orEmpty(),
            homeScore = homeScore,
            awayScore = awayScore,
            result = result
        )
    }

    // ---------------- KADRO ----------------

    fun parseSquad(html: String): List<TeamPlayer> {
        val doc = Jsoup.parse(html)
        return doc.select(".p0c-team-squad__row").map { row ->
            fun cell(name: String) = row.selectFirst(".$SQ--$name")?.text()?.trim().orEmpty()
            val nameLink = row.selectFirst(".p0c-team-squad__player-name")

            TeamPlayer(
                number = cell("shirt-number"),
                name = nameLink?.text()?.trim().orEmpty(),
                position = cell("position"),
                age = cell("age"),
                flag = row.selectFirst(".p0c-team-squad__nationality-flag")?.attr("src")
                    ?.let { if (it.startsWith("//")) "https:$it" else it },
                // Fotoğraf sayfada geç yükleniyor, gerçek adres "data-lazy" içinde
                photo = row.selectFirst(".p0c-team-squad__player-photo")?.attr("data-lazy")
                    ?.takeIf { it.isNotEmpty() },
                profileUrl = nameLink?.attr("href")?.takeIf { it.contains("/futbolcu/") },
                appearances = cell("appearances"),
                goals = cell("goals"),
                assists = cell("assists")
            )
        }
    }

    // ".../takim/galatasaray/maçlar/esa748l653sss1wurz5ps3228" -> "esa748l653sss1wurz5ps3228"
    private fun lastPathSegment(url: String): String =
        url.trimEnd('/').substringAfterLast('/').substringBefore('?').substringBefore('#')
}