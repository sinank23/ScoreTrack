package com.example.scoretrack.model

// Takım sayfasının üst kısmı
data class TeamInfo(
    val id: String,
    val name: String,
    val logo: String,
    val coach: String?
)

// Takım açısından maç sonucu
enum class TeamResult(val letter: String) { WIN("G"), DRAW("B"), LOSS("M") }

// Takımın fikstüründeki bir maç
data class TeamMatch(
    val id: String,
    val competitionId: String,
    val competitionName: String,
    val kickoffMillis: Long,
    val homeId: String,
    val homeName: String,
    val awayId: String,
    val awayName: String,
    val homeScore: String?,      // oynanmamışsa null
    val awayScore: String?,
    val result: TeamResult?      // oynanmamışsa null
) {
    val isPlayed: Boolean get() = homeScore != null && awayScore != null

    // Maç detayı ekranı bizim ortak Match modelimizi bekliyor, ona çeviriyoruz
    fun toMatch(): Match = Match(
        id = id,
        competitionId = competitionId,
        leagueName = competitionName,
        countryName = "",
        leagueFlag = "",
        leagueRank = 0,
        homeTeam = homeName,
        awayTeam = awayName,
        homeLogo = teamLogo(homeId),
        awayLogo = teamLogo(awayId),
        homeScore = homeScore.orEmpty(),
        awayScore = awayScore.orEmpty(),
        kickoffMillis = kickoffMillis,
        state = if (isPlayed) MatchState.FINISHED else MatchState.SCHEDULED,
        statusLabel = if (isPlayed) "MS" else null,
        periodId = null,
        periodStart = null,
        halfTimeScore = null,
        penaltyScore = null,
        homeRedCards = 0,
        awayRedCards = 0,
        sortOrder = 0,
        homeTeamId = homeId,
        awayTeamId = awayId
    )
}

// Kadro sayfasındaki bir oyuncu
data class TeamPlayer(
    val number: String,
    val name: String,
    val position: String,        // K, D, O, F
    val age: String,
    val flag: String?,
    val photo: String?,
    val profileUrl: String?,
    val appearances: String,     // Mackolik oynamamışlara "-" yazıyor, olduğu gibi gösteriyoruz
    val goals: String,
    val assists: String
)

data class TeamPage(
    val info: TeamInfo,
    val matches: List<TeamMatch>
)

fun teamLogo(teamId: String): String =
    if (teamId.isEmpty()) "" else "https://file.mackolikfeeds.com/teams/$teamId"