package com.example.scoretrack.notify

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.scoretrack.MainActivity
import com.example.scoretrack.R
import com.example.scoretrack.model.EventKind
import com.example.scoretrack.model.Match
import com.example.scoretrack.model.MatchEvent

// Bildirimlerle ilgili her şey burada: kanallar, izin, gol/kart bildirimleri.
object MatchNotifier {

    private const val CHANNEL_EVENTS = "match_events"   // gol, penaltı, kırmızı kart (sesli)
    private const val CHANNEL_TRACKING = "live_tracking" // "favori maçlar takip ediliyor" (sessiz)
    private const val PERMISSION_REQUEST = 1001

    // Android 8+ bildirim kanalı ister; tekrar tekrar çağırmak sorun değil
    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_EVENTS, "Maç olayları", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Favori maçlarda gol, penaltı ve kırmızı kart"
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_TRACKING, "Canlı takip", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Favori maçlar takip edilirken görünen sessiz bildirim"
            }
        )
    }

    // Android 13+ bildirim için kullanıcıdan izin istemek gerekiyor
    fun askPermissionIfNeeded(activity: Activity) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        if (!granted) {
            ActivityCompat.requestPermissions(activity, arrayOf(Manifest.permission.POST_NOTIFICATIONS), PERMISSION_REQUEST)
        }
    }

    fun canNotify(context: Context): Boolean = NotificationManagerCompat.from(context).areNotificationsEnabled()

    // Bildirime dokununca uygulama açılsın
    private fun openAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    // Takip sürerken bildirim çubuğunda duran sessiz bildirim
    fun trackingNotification(context: Context, text: String, stopIntent: PendingIntent): Notification =
        NotificationCompat.Builder(context, CHANNEL_TRACKING)
            .setSmallIcon(R.drawable.ic_stat_ball)
            .setContentTitle("★ Favori maçlar takip ediliyor")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openAppIntent(context))
            .addAction(0, "Takibi durdur", stopIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .build()

    // Gol / penaltı / kırmızı kart bildirimi
    fun showEvent(context: Context, match: Match, event: MatchEvent) {
        val team = if (event.isHome) match.homeTeam else match.awayTeam
        val title = when (event.kind) {
            EventKind.GOAL -> "⚽ GOL! $team"
            EventKind.PENALTY_GOAL -> "⚽ PENALTI GOLÜ! $team"
            EventKind.OWN_GOAL -> "⚽ KENDİ KALESİNE GOL"
            EventKind.PENALTY_MISSED -> "❌ Penaltı kaçtı · $team"
            EventKind.RED -> "🟥 Kırmızı kart · $team"
            EventKind.SECOND_YELLOW -> "🟨🟥 İkinci sarıdan kırmızı · $team"
            else -> return
        }
        // Gollerde olayın kendi skorunu kullanıyoruz (liste skoru bir dakika geride olabilir)
        val score = event.score ?: if (match.hasScore) "${match.homeScore} - ${match.awayScore}" else "-"
        val text = "${match.homeTeam} $score ${match.awayTeam} · ${event.player} ${event.minute}"
        show(context, (match.id + title + event.player + event.minute).hashCode(), title, text)
    }

    // Maç başladı / bitti bildirimi
    fun showMatchState(context: Context, match: Match, started: Boolean) {
        val title = if (started) "▶ Maç başladı" else "🏁 Maç sona erdi"
        val score = if (match.hasScore) "${match.homeScore} - ${match.awayScore}" else "-"
        val text = "${match.homeTeam} $score ${match.awayTeam}"
        show(context, (match.id + title).hashCode(), title, text)
    }

    private fun show(context: Context, id: Int, title: String, text: String) {
        if (!canNotify(context)) return
        val notification = NotificationCompat.Builder(context, CHANNEL_EVENTS)
            .setSmallIcon(R.drawable.ic_stat_ball)
            .setContentTitle(title)
            .setContentText(text)
            .setColor(ContextCompat.getColor(context, R.color.accent))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setContentIntent(openAppIntent(context))
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
            // İzin yoksa sessizce geç
        }
    }
}