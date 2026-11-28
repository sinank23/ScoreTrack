package com.example.scoretrack

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import coil.load
import coil.transform.CircleCropTransformation
import com.example.scoretrack.model.TeamMatch
import com.example.scoretrack.model.TeamPage
import com.example.scoretrack.model.TeamPlayer
import com.example.scoretrack.model.TeamResult
import com.example.scoretrack.model.teamLogo
import com.example.scoretrack.ui.SquadState
import com.example.scoretrack.ui.TeamPageState
import com.example.scoretrack.ui.TeamViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.widget.Toast
import com.example.scoretrack.data.FavoritesStore
import com.example.scoretrack.notify.MatchNotifier

class TeamActivity : AppCompatActivity() {

    private val viewModel: TeamViewModel by viewModels()

    private lateinit var llContent: LinearLayout
    private lateinit var llForm: LinearLayout
    private lateinit var tvEmpty: TextView
    private lateinit var progress: ProgressBar
    private lateinit var tabMatches: TextView
    private lateinit var tabSquad: TextView
    private lateinit var btnFavorite: TextView

    private var teamId = ""
    private var teamName = ""
    private var showingMatches = true

    private val dateFormat = SimpleDateFormat("dd.MM", Locale.US)
    private val yearFormat = SimpleDateFormat("yyyy", Locale.US)
    private val timeFormat = SimpleDateFormat("HH:mm", Locale.US)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_team)

        llContent = findViewById(R.id.llContent)
        llForm = findViewById(R.id.llForm)
        tvEmpty = findViewById(R.id.tvEmpty)
        progress = findViewById(R.id.progress)
        tabMatches = findViewById(R.id.tabMatches)
        tabSquad = findViewById(R.id.tabSquad)

        teamId = intent.getStringExtra(EXTRA_TEAM_ID).orEmpty()

        teamName = intent.getStringExtra(EXTRA_TEAM_NAME).orEmpty()

        btnFavorite = findViewById(R.id.btnFavorite)
        btnFavorite.setOnClickListener { toggleFavorite() }
        updateFavoriteButton()

        // Sayfa yüklenene kadar elimizdeki bilgiyle başlığı hemen doldur
        findViewById<TextView>(R.id.tvName).text = intent.getStringExtra(EXTRA_TEAM_NAME).orEmpty()
        findViewById<ImageView>(R.id.ivLogo).load(teamLogo(teamId))

        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }
        tabMatches.setOnClickListener { selectTab(matches = true) }
        tabSquad.setOnClickListener { selectTab(matches = false) }
        tvEmpty.setOnClickListener { retry() }

        viewModel.page.observe(this) { state ->
            if (state is TeamPageState.Ready) bindHeader(state.page)
            if (showingMatches) render()
        }
        viewModel.squad.observe(this) { if (!showingMatches) render() }

        viewModel.loadPage(teamId)
        selectTab(matches = true)
    }

    private fun retry() {
        if (showingMatches) viewModel.loadPage(teamId, force = true)
        else viewModel.loadSquadIfNeeded(teamId)
    }

    // ---------------- ÜST KISIM ----------------

    private fun bindHeader(page: TeamPage) {
        teamName = page.info.name
        findViewById<TextView>(R.id.tvName).text = page.info.name
        findViewById<TextView>(R.id.tvCoach).text =
            page.info.coach?.let { "Teknik Direktör: $it" }.orEmpty()

        // Son 5 maçın sonucu, soldan sağa eskiden yeniye
        llForm.removeAllViews()
        page.matches.filter { it.result != null }.sortedBy { it.kickoffMillis }.takeLast(5).forEach { match ->
            llForm.addView(resultBadge(match.result!!).apply {
                layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(4) }
            })
        }
    }

    // ---------------- FAVORİ ----------------

    private fun toggleFavorite() {
        val nowFavorite = FavoritesStore.toggle(this, teamId, teamName)
        if (nowFavorite) MatchNotifier.askPermissionIfNeeded(this)
        updateFavoriteButton()
        val message = if (nowFavorite) "$teamName favorilerine eklendi" else "$teamName favorilerinden çıkarıldı"
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    // Favoriyse dolu kırmızı yıldız, değilse boş gri yıldız
    private fun updateFavoriteButton() {
        val favorite = FavoritesStore.isFavorite(this, teamId)
        btnFavorite.text = if (favorite) "★" else "☆"
        btnFavorite.setTextColor(color(if (favorite) R.color.accent else R.color.text_secondary))
        btnFavorite.contentDescription = if (favorite) "Favorilerden çıkar" else "Favorilere ekle"
    }


    // ---------------- SEKMELER ----------------

    private fun selectTab(matches: Boolean) {
        showingMatches = matches
        if (!matches) viewModel.loadSquadIfNeeded(teamId)
        styleTab(tabMatches, matches)
        styleTab(tabSquad, !matches)
        render()
    }

    private fun styleTab(tab: TextView, selected: Boolean) {
        tab.setTextColor(color(if (selected) R.color.accent else R.color.text_secondary))
        tab.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun render() {
        llContent.removeAllViews()
        tvEmpty.visibility = View.GONE
        progress.visibility = View.GONE
        if (showingMatches) renderMatches() else renderSquad()
    }

    private fun showEmpty(message: String) {
        tvEmpty.text = message
        tvEmpty.visibility = View.VISIBLE
    }

    // ---------------- MAÇLAR ----------------

    private fun renderMatches() {
        when (val state = viewModel.page.value) {
            null, TeamPageState.Loading -> progress.visibility = View.VISIBLE
            is TeamPageState.Failed -> showEmpty("${state.message}\n\nTekrar denemek için dokun.")
            is TeamPageState.Ready -> {
                val all = state.page.matches
                if (all.isEmpty()) {
                    showEmpty("Bu sezon için maç bulunamadı.")
                    return
                }
                // Liglere göre grupla. Sıra parser'dan geliyor: ligler Mackolik'in sırasıyla,
                // her ligin içinde maçlar eskiden yeniye.
                all.groupBy { it.competitionName }.forEach { (competition, matches) ->
                    addSectionTitle(competition.uppercase(Locale("tr", "TR")))
                    matches.forEach { addMatchRow(it) }
                }
            }
        }
    }

    private fun addMatchRow(match: TeamMatch) {
        val row = LayoutInflater.from(this).inflate(R.layout.item_team_match, llContent, false)
        val date = Date(match.kickoffMillis)

        row.findViewById<TextView>(R.id.tvDate).text = dateFormat.format(date)
        row.findViewById<TextView>(R.id.tvTime).text = yearFormat.format(date)
        // Lig adı zaten bölüm başlığında yazıyor, satırda tekrar göstermiyoruz
        row.findViewById<TextView>(R.id.tvCompetition).visibility = View.GONE

        row.findViewById<TextView>(R.id.tvHome).apply {
            text = match.homeName
            setTypeface(null, if (match.homeId == teamId) Typeface.BOLD else Typeface.NORMAL)
        }
        row.findViewById<TextView>(R.id.tvAway).apply {
            text = match.awayName
            setTypeface(null, if (match.awayId == teamId) Typeface.BOLD else Typeface.NORMAL)
        }
        // Oynanmış maçta skor, oynanmamış maçta başlama saati
        row.findViewById<TextView>(R.id.tvScore).text =
            if (match.isPlayed) "${match.homeScore} - ${match.awayScore}" else timeFormat.format(date)
        val tvResult = row.findViewById<TextView>(R.id.tvResult)
        if (match.result != null) {
            tvResult.visibility = View.VISIBLE
            tvResult.text = match.result.letter
            tvResult.background = roundedBackground(resultColor(match.result))
        } else {
            tvResult.visibility = View.INVISIBLE
        }

        // Maça dokununca maç detayı açılır
        row.setOnClickListener { MatchDetailActivity.start(this, match.toMatch()) }
        addRipple(row)

        llContent.addView(row)
        addDivider()
    }

    // ---------------- KADRO ----------------

    private fun renderSquad() {
        when (val state = viewModel.squad.value) {
            null, SquadState.Loading -> progress.visibility = View.VISIBLE
            is SquadState.Failed -> showEmpty("${state.message}\n\nTekrar denemek için dokun.")
            is SquadState.Ready -> {
                if (state.players.isEmpty()) {
                    showEmpty("Kadro bilgisi bulunamadı.")
                    return
                }
                val groups = listOf(
                    "K" to "KALECİLER", "D" to "DEFANS", "O" to "ORTA SAHA", "F" to "FORVET"
                )
                for ((code, title) in groups) {
                    val players = state.players.filter { it.position == code }
                    if (players.isEmpty()) continue
                    addSectionTitle(title)
                    addSquadHeader()
                    players.forEach { addSquadRow(it) }
                }
                val others = state.players.filter { p -> groups.none { it.first == p.position } }
                if (others.isNotEmpty()) {
                    addSectionTitle("DİĞER")
                    addSquadHeader()
                    others.forEach { addSquadRow(it) }
                }
            }
        }
    }

    // Sütunlar: Yaş, M (maç), G (gol), A (asist)
    private fun addSquadHeader() {
        val row = squadRowContainer()
        row.addView(cell("", weight = true, secondary = true, bold = true))
        listOf("Yaş", "M", "G", "A").forEach { row.addView(cell(it, secondary = true, bold = true)) }
        llContent.addView(row)
    }

    private fun addSquadRow(player: TeamPlayer) {
        val row = squadRowContainer().apply { setBackgroundColor(color(R.color.bg_surface)) }

        val left = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        left.addView(ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(8) }
            player.photo?.let { load(it) { transformations(CircleCropTransformation()) } }
        })
        left.addView(TextView(this).apply {
            text = player.number
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(color(R.color.text_secondary))
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(26), LinearLayout.LayoutParams.WRAP_CONTENT)
        })
        left.addView(ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(18), dp(13)).apply { marginEnd = dp(6) }
            scaleType = ImageView.ScaleType.CENTER_CROP
            player.flag?.let { load(it) }
        })
        left.addView(TextView(this).apply {
            text = player.name
            textSize = 14f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(color(R.color.text_primary))
        })
        row.addView(left)

        listOf(player.age, player.appearances, player.goals, player.assists).forEach {
            row.addView(cell(it))
        }

        player.profileUrl?.let { url ->
            row.setOnClickListener { PlayerProfileActivity.start(this, url, player.name) }
            addRipple(row)
        }
        llContent.addView(row)
        addDivider()
    }

    private fun squadRowContainer() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), dp(8), dp(12), dp(8))
    }

    // ---------------- YARDIMCILAR ----------------

    private fun addSectionTitle(text: String) {
        llContent.addView(TextView(this).apply {
            this.text = text
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(color(R.color.accent))
            setPadding(dp(16), dp(18), dp(16), dp(6))
        })
    }

    private fun addDivider() {
        llContent.addView(View(this).apply {
            setBackgroundColor(color(R.color.bg_page))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
        })
    }

    private fun cell(text: String, weight: Boolean = false, bold: Boolean = false, secondary: Boolean = false) =
        TextView(this).apply {
            this.text = text
            textSize = 13f
            gravity = Gravity.CENTER
            setTypeface(null, if (bold) Typeface.BOLD else Typeface.NORMAL)
            setTextColor(color(if (secondary) R.color.text_secondary else R.color.text_primary))
            layoutParams = if (weight) LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            else LinearLayout.LayoutParams(dp(34), LinearLayout.LayoutParams.WRAP_CONTENT)
        }

    private fun resultBadge(result: TeamResult) = TextView(this).apply {
        text = result.letter
        textSize = 11f
        gravity = Gravity.CENTER
        setTypeface(null, Typeface.BOLD)
        setTextColor(Color.WHITE)
        background = roundedBackground(resultColor(result))
    }

    private fun resultColor(result: TeamResult): Int = when (result) {
        TeamResult.WIN -> Color.parseColor("#43A047")
        TeamResult.DRAW -> Color.parseColor("#9E9E9E")
        TeamResult.LOSS -> Color.parseColor("#E53935")
    }

    private fun roundedBackground(fill: Int) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(4).toFloat()
    }

    // Dokunma efekti (dalga) — arka plan rengini bozmadan üstüne ekler
    private fun addRipple(view: View) {
        val outValue = TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)
        view.foreground = ContextCompat.getDrawable(this, outValue.resourceId)
    }

    private fun color(id: Int) = ContextCompat.getColor(this, id)

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val EXTRA_TEAM_ID = "TEAM_ID"
        private const val EXTRA_TEAM_NAME = "TEAM_NAME"

        fun start(context: Context, teamId: String, teamName: String) {
            if (teamId.isEmpty()) return
            val intent = Intent(context, TeamActivity::class.java).apply {
                putExtra(EXTRA_TEAM_ID, teamId)
                putExtra(EXTRA_TEAM_NAME, teamName)
            }
            context.startActivity(intent)
        }
    }
}