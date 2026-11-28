package com.example.scoretrack.ui

import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.example.scoretrack.R
import com.example.scoretrack.model.Match
import com.example.scoretrack.model.MatchState
import com.example.scoretrack.util.MatchStatusFormatter

// Listede iki tür satır var: lig başlığı ve maç.
// Başlıkları ayrı satır yapmak, filtreleme sonrası başlıkların kaybolması hatasını engelliyor.
sealed class MatchListItem {
    data class Header(
        val competitionId: String,
        val leagueName: String,
        val countryName: String,
        val flagUrl: String
    ) : MatchListItem()

    // isFavorite: bu maç tek başına favorilere eklendi mi (satırdaki yıldız dolu mu)
    data class Row(val match: Match, val isFavorite: Boolean = false) : MatchListItem()
}

class MatchAdapter(
    private val onMatchClick: (Match) -> Unit,
    private val onLeagueClick: (MatchListItem.Header) -> Unit,
    private val onFavoriteClick: (Match) -> Unit
) : ListAdapter<MatchListItem, RecyclerView.ViewHolder>(DIFF) {

    // favoriteTeamIds: favori takımların kimlikleri, favoriteMatchIds: yıldızlanan maçların kimlikleri.
    // İkisine uyan maçlar en üstte "Favorilerim" bölümünde gösterilir.
    fun submitMatches(
        matches: List<Match>,
        favoriteTeamIds: Set<String> = emptySet(),
        favoriteMatchIds: Set<String> = emptySet()
    ) {
        val items = ArrayList<MatchListItem>(matches.size + 16)

        val favorites = matches
            .filter {
                it.id in favoriteMatchIds ||
                        it.homeTeamId in favoriteTeamIds || it.awayTeamId in favoriteTeamIds
            }
            .sortedBy { it.kickoffMillis }
        if (favorites.isNotEmpty()) {
            items += MatchListItem.Header(
                competitionId = FAVORITES_ID,
                leagueName = "★ Favorilerim",
                countryName = "",
                flagUrl = ""
            )
            favorites.forEach { items += MatchListItem.Row(it, it.id in favoriteMatchIds) }
        }

        // Favori bölümündeki maçlar aşağıda tekrar görünmesin
        val shownOnTop = favorites.map { it.id }.toSet()
        var lastCompetition: String? = null
        for (match in matches) {
            if (match.id in shownOnTop) continue
            if (match.competitionId != lastCompetition) {
                items += MatchListItem.Header(
                    competitionId = match.competitionId,
                    leagueName = match.leagueName,
                    countryName = match.countryName,
                    flagUrl = match.leagueFlag
                )
                lastCompetition = match.competitionId
            }
            items += MatchListItem.Row(match, false)
        }
        submitList(items)
    }

    // Canlı maçların dakikasını yeniler (sadece durum yazısı değişir, logolar tekrar yüklenmez)
    fun tickLiveMinutes() {
        if (itemCount > 0) notifyItemRangeChanged(0, itemCount, PAYLOAD_TICK)
    }

    override fun getItemViewType(position: Int): Int = when (getItem(position)) {
        is MatchListItem.Header -> TYPE_HEADER
        is MatchListItem.Row -> TYPE_MATCH
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_HEADER) {
            HeaderViewHolder(inflater.inflate(R.layout.item_league_header, parent, false))
        } else {
            MatchViewHolder(inflater.inflate(R.layout.item_match, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            is MatchListItem.Header -> (holder as HeaderViewHolder).bind(item, onLeagueClick)
            is MatchListItem.Row -> (holder as MatchViewHolder).bind(item, onMatchClick, onFavoriteClick)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int, payloads: MutableList<Any>) {
        val item = getItem(position)
        if (payloads.contains(PAYLOAD_TICK) && holder is MatchViewHolder && item is MatchListItem.Row) {
            holder.bindStatus(item.match)
        } else {
            onBindViewHolder(holder, position)
        }
    }

    class HeaderViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val ivFlag: ImageView = view.findViewById(R.id.ivLeagueFlag)
        private val tvCountry: TextView = view.findViewById(R.id.tvCountry)
        private val tvLeague: TextView = view.findViewById(R.id.tvLeagueName)
        private val tvTableHint: TextView = view.findViewById(R.id.tvTableHint)

        fun bind(header: MatchListItem.Header, onClick: (MatchListItem.Header) -> Unit) {
            val isFavorites = header.competitionId == FAVORITES_ID
            tvLeague.text = header.leagueName
            tvCountry.text = header.countryName
            tvCountry.visibility = if (header.countryName.isEmpty()) View.GONE else View.VISIBLE
            ivFlag.visibility = if (isFavorites) View.GONE else View.VISIBLE
            ivFlag.load(header.flagUrl)

            // Favoriler bir lig değil: puan tablosu yok, dokununca bir şey olmasın
            tvTableHint.visibility = if (isFavorites) View.GONE else View.VISIBLE
            if (isFavorites) {
                itemView.setOnClickListener(null)
                itemView.isClickable = false
            } else {
                // Lig başlığına dokununca puan durumu açılır
                itemView.setOnClickListener { onClick(header) }
            }
        }
    }

    class MatchViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val tvStatus: TextView = view.findViewById(R.id.tvStatus)
        private val tvHome: TextView = view.findViewById(R.id.tvHomeTeam)
        private val tvAway: TextView = view.findViewById(R.id.tvAwayTeam)
        private val tvScore: TextView = view.findViewById(R.id.tvScore)
        private val tvExtra: TextView = view.findViewById(R.id.tvExtra)
        private val tvHomeRed: TextView = view.findViewById(R.id.tvHomeRed)
        private val tvAwayRed: TextView = view.findViewById(R.id.tvAwayRed)
        private val ivHomeLogo: ImageView = view.findViewById(R.id.ivHomeLogo)
        private val ivAwayLogo: ImageView = view.findViewById(R.id.ivAwayLogo)
        private val tvFavorite: TextView = view.findViewById(R.id.tvFavorite)

        fun bind(row: MatchListItem.Row, onClick: (Match) -> Unit, onFavoriteClick: (Match) -> Unit) {
            val match = row.match
            val context = itemView.context
            val primary = ContextCompat.getColor(context, R.color.text_primary)
            val live = ContextCompat.getColor(context, R.color.live)

            tvHome.text = match.homeTeam
            tvAway.text = match.awayTeam

            bindStatus(match)

            // Skor
            tvScore.text = if (match.hasScore) "${match.homeScore} - ${match.awayScore}" else "-"
            tvScore.setTextColor(if (match.isLive) live else primary)

            // Biten maçta kazanan takımı kalın yaz
            val homeWon = match.state == MatchState.FINISHED && winnerIsHome(match)
            val awayWon = match.state == MatchState.FINISHED && winnerIsAway(match)
            tvHome.setTypeface(null, if (homeWon) Typeface.BOLD else Typeface.NORMAL)
            tvAway.setTypeface(null, if (awayWon) Typeface.BOLD else Typeface.NORMAL)

            // Ertelenen maçı soluk göster
            itemView.alpha = if (match.state == MatchState.POSTPONED) 0.55f else 1f

            val extra = MatchStatusFormatter.extraInfo(match)
            tvExtra.text = extra
            tvExtra.visibility = if (extra == null) View.GONE else View.VISIBLE

            bindRedCards(tvHomeRed, match.homeRedCards)
            bindRedCards(tvAwayRed, match.awayRedCards)

            ivHomeLogo.load(match.homeLogo)
            ivAwayLogo.load(match.awayLogo)

            itemView.setOnClickListener { onClick(match) }

            // Sağdaki yıldız: favori maçsa dolu kırmızı, değilse boş gri
            tvFavorite.text = if (row.isFavorite) "★" else "☆"
            tvFavorite.setTextColor(
                ContextCompat.getColor(context, if (row.isFavorite) R.color.accent else R.color.text_secondary)
            )
            tvFavorite.contentDescription = if (row.isFavorite) "Favori maçlardan çıkar" else "Favori maçlara ekle"
            tvFavorite.setOnClickListener { onFavoriteClick(match) }
        }

        // Durum sütunu: 21:45 / 67' / İY / MS
        fun bindStatus(match: Match) {
            val context = itemView.context
            val secondary = ContextCompat.getColor(context, R.color.text_secondary)
            val live = ContextCompat.getColor(context, R.color.live)
            tvStatus.text = MatchStatusFormatter.statusText(match)
            tvStatus.setTextColor(if (match.isLive) live else secondary)
        }

        private fun bindRedCards(view: TextView, count: Int) {
            view.visibility = if (count > 0) View.VISIBLE else View.GONE
            view.text = if (count > 1) count.toString() else ""
        }

        // Penaltıyla bitenlerde normal skor eşit olabilir, o yüzden penaltıya da bakıyoruz
        private fun winnerIsHome(m: Match): Boolean = compareScores(m) > 0
        private fun winnerIsAway(m: Match): Boolean = compareScores(m) < 0

        private fun compareScores(m: Match): Int {
            val home = m.homeScore.toIntOrNull() ?: return 0
            val away = m.awayScore.toIntOrNull() ?: return 0
            if (home != away) return home.compareTo(away)
            val pen = m.penaltyScore?.split(" - ")?.mapNotNull { it.trim().toIntOrNull() }
            return if (pen != null && pen.size == 2) pen[0].compareTo(pen[1]) else 0
        }
    }

    companion object {
        const val FAVORITES_ID = "favorites"
        private const val TYPE_HEADER = 0
        private const val TYPE_MATCH = 1
        private const val PAYLOAD_TICK = "tick"

        private val DIFF = object : DiffUtil.ItemCallback<MatchListItem>() {
            override fun areItemsTheSame(oldItem: MatchListItem, newItem: MatchListItem): Boolean =
                when {
                    oldItem is MatchListItem.Header && newItem is MatchListItem.Header ->
                        oldItem.competitionId == newItem.competitionId
                    oldItem is MatchListItem.Row && newItem is MatchListItem.Row ->
                        oldItem.match.id == newItem.match.id
                    else -> false
                }

            override fun areContentsTheSame(oldItem: MatchListItem, newItem: MatchListItem): Boolean =
                oldItem == newItem
        }
    }
}