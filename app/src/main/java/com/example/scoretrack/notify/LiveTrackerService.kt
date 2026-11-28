package com.example.scoretrack.notify

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.scoretrack.data.FavoritesStore
import com.example.scoretrack.data.MackolikRepository
import com.example.scoretrack.model.EventKind
import com.example.scoretrack.model.Match
import com.example.scoretrack.model.MatchEvent
import com.example.scoretrack.model.MatchState
import com.example.scoretrack.util.MatchStatusFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

// Favori maçlar oynanırken arka planda dakikada bir Mackolik'e bakar,
// yeni gol / penaltı / kırmızı kart görünce bildirim gönderir.
// Uygulama kapatılsa da maç bitene kadar çalışır, takip edilecek maç kalmayınca kendini kapatır.
class LiveTrackerService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var loop: Job? = null

    // Maçların bir önceki turdaki durumu (başladı / bitti bildirimi için)
    private val lastState = HashMap<String, MatchState>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopTracking()
            return START_NOT_STICKY
        }
        MatchNotifier.createChannels(this)
        showTracking("Maçlar kontrol ediliyor…")
        if (loop?.isActive != true) {
            loop = scope.launch { runLoop() }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun runLoop() {
        while (scope.isActive) {
            val keepGoing = try {
                checkOnce()
            } catch (e: Exception) {
                true // internet gidip geldiyse bir sonraki turda tekrar dene
            }
            if (!keepGoing) break
            delay(POLL_MS)
        }
        stopTracking()
    }

    // Bir tur kontrol. Takip edilecek maç kaldıysa true döner.
    private suspend fun checkOnce(): Boolean {
        val teamIds = FavoritesStore.ids(this)
        val matchIds = FavoritesStore.matchIds(this)
        val now = System.currentTimeMillis()

        val favorites = fetchRecentMatches().filter { isFavorite(it, teamIds, matchIds) }
        val live = favorites.filter { it.isLive }
        val soon = favorites.filter { isAboutToStart(it, now) }

        for (match in favorites) {
            val before = lastState[match.id]
            when {
                match.isLive -> {
                    if (before == MatchState.SCHEDULED) MatchNotifier.showMatchState(this, match, started = true)
                    checkEvents(match)
                }
                // Az önce bitti: son dakika olaylarını kaçırmamak için bir kez daha bak
                match.state == MatchState.FINISHED && before == MatchState.LIVE -> {
                    checkEvents(match)
                    MatchNotifier.showMatchState(this, match, started = false)
                    forgetSeen(match.id)
                }
            }
            lastState[match.id] = match.state
        }

        showTracking(trackingText(live, soon))
        return live.isNotEmpty() || soon.isNotEmpty()
    }

    // Gece yarısını geçen maçlar dünün listesinde kalıyor, o yüzden gece dünü de çekiyoruz
    private suspend fun fetchRecentMatches(): List<Match> {
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val calendar = Calendar.getInstance()
        val dates = mutableListOf(format.format(calendar.time))
        if (calendar.get(Calendar.HOUR_OF_DAY) < 4) {
            calendar.add(Calendar.DAY_OF_MONTH, -1)
            dates += format.format(calendar.time)
        }
        return dates.flatMap { MackolikRepository.fetchMatches(it) }
    }

    private suspend fun checkEvents(match: Match) {
        val events = MackolikRepository.fetchMatchEvents(match.id).filter { it.kind in IMPORTANT }
        val keys = events.map { eventKey(it) }.toSet()
        val seen = loadSeen(match.id)

        if (seen == null) {
            // Bu maça ilk kez bakıyoruz: önceden olmuş olayları bildirme, sadece kaydet
            saveSeen(match.id, keys)
            return
        }
        events.filter { eventKey(it) !in seen }.forEach { MatchNotifier.showEvent(this, match, it) }
        saveSeen(match.id, seen + keys)
    }

    // Aynı olayı iki kez bildirmemek için olayın "kimliği".
    // Gollerde skoru da katıyoruz ki aynı oyuncunun ikinci golü de bildirilsin.
    private fun eventKey(e: MatchEvent): String = when (e.kind) {
        EventKind.GOAL, EventKind.PENALTY_GOAL, EventKind.OWN_GOAL -> "${e.kind}|${e.isHome}|${e.player}|${e.score}"
        EventKind.PENALTY_MISSED -> "${e.kind}|${e.isHome}|${e.player}|${e.minute}"
        else -> "${e.kind}|${e.isHome}|${e.player}"
    }

    // ---------------- GÖRÜLEN OLAYLAR (telefonda saklanır) ----------------

    private fun prefs() = getSharedPreferences("live_tracker", Context.MODE_PRIVATE)

    private fun loadSeen(matchId: String): Set<String>? =
        prefs().getStringSet("seen_$matchId", null)?.toSet()

    private fun saveSeen(matchId: String, keys: Set<String>) {
        prefs().edit().putStringSet("seen_$matchId", keys).apply()
    }

    private fun forgetSeen(matchId: String) {
        prefs().edit().remove("seen_$matchId").apply()
    }

    // ---------------- TAKİP BİLDİRİMİ ----------------

    private fun trackingText(live: List<Match>, soon: List<Match>): String {
        val lines = live.map {
            "${it.homeTeam} ${it.homeScore} - ${it.awayScore} ${it.awayTeam} (${MatchStatusFormatter.statusText(it)})"
        } + soon.map { "${it.homeTeam} - ${it.awayTeam} birazdan başlıyor" }
        return if (lines.isEmpty()) "Takip edilecek maç kalmadı" else lines.joinToString("\n")
    }

    private fun showTracking(text: String) {
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, LiveTrackerService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(
            this, TRACKING_ID, MatchNotifier.trackingNotification(this, text, stopIntent), type
        )
    }

    private fun stopTracking() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        private const val ACTION_STOP = "com.example.scoretrack.STOP_TRACKING"
        private const val TRACKING_ID = 42
        private const val POLL_MS = 60_000L                  // dakikada bir kontrol
        private const val START_WINDOW_MS = 30 * 60_000L     // başlamasına 30 dk kalan maçlar da takipte

        private val IMPORTANT = setOf(
            EventKind.GOAL, EventKind.PENALTY_GOAL, EventKind.OWN_GOAL,
            EventKind.PENALTY_MISSED, EventKind.RED, EventKind.SECOND_YELLOW
        )

        private fun isFavorite(m: Match, teamIds: Set<String>, matchIds: Set<String>) =
            m.id in matchIds || m.homeTeamId in teamIds || m.awayTeamId in teamIds

        // Başlamasına 30 dk kalmış (ya da saati gelmiş ama henüz başlamamış) maç
        private fun isAboutToStart(m: Match, now: Long) =
            m.state == MatchState.SCHEDULED &&
                    m.kickoffMillis - now < START_WINDOW_MS &&
                    now - m.kickoffMillis < START_WINDOW_MS

        // Ana ekran her güncellendiğinde çağrılır: favori maç canlıysa ya da birazdan başlıyorsa takibi başlatır
        fun startIfNeeded(context: Context, matches: List<Match>) {
            val teamIds = FavoritesStore.ids(context)
            val matchIds = FavoritesStore.matchIds(context)
            val now = System.currentTimeMillis()
            val needed = matches.any {
                isFavorite(it, teamIds, matchIds) && (it.isLive || isAboutToStart(it, now))
            }
            if (!needed || !NotificationManagerCompat.from(context).areNotificationsEnabled()) return
            try {
                ContextCompat.startForegroundService(context, Intent(context, LiveTrackerService::class.java))
            } catch (e: Exception) {
                // Uygulama arka plandayken Android izin vermeyebilir, sorun değil
            }
        }
    }
}