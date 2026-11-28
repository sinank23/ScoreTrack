package com.example.scoretrack.data

import android.content.Context

data class FavoriteTeam(val id: String, val name: String)

// Favori takımları telefonun kendi hafızasında (SharedPreferences) saklar.
// Uygulama kapanıp açılsa da silinmez; her telefonun kendi favorileri olur.
object FavoritesStore {

    private const val PREFS = "favorites"
    private const val KEY_TEAMS = "teams"
    private const val KEY_MATCHES = "matches"

    // Her takım "kimlik|ad" biçiminde tek bir yazı olarak saklanıyor
    fun all(context: Context): List<FavoriteTeam> =
        prefs(context).getStringSet(KEY_TEAMS, emptySet()).orEmpty()
            .mapNotNull { entry ->
                val id = entry.substringBefore("|")
                val name = entry.substringAfter("|", "")
                if (id.isEmpty()) null else FavoriteTeam(id, name)
            }
            .sortedBy { it.name.lowercase() }

    fun ids(context: Context): Set<String> = all(context).map { it.id }.toSet()

    fun isFavorite(context: Context, teamId: String): Boolean = teamId in ids(context)

    // Favorideyse çıkarır, değilse ekler. Yeni durumu döndürür (true = artık favori).
    fun toggle(context: Context, teamId: String, teamName: String): Boolean {
        // getStringSet'ten gelen kümeyi doğrudan değiştirmek yasak, kopyasını alıyoruz
        val current = prefs(context).getStringSet(KEY_TEAMS, emptySet()).orEmpty().toMutableSet()
        val existing = current.firstOrNull { it.substringBefore("|") == teamId }

        val nowFavorite = if (existing != null) {
            current.remove(existing)
            false
        } else {
            current.add("$teamId|$teamName")
            true
        }
        prefs(context).edit().putStringSet(KEY_TEAMS, current).apply()
        return nowFavorite
    }

    // ---------------- FAVORİ MAÇLAR ----------------
    // Maçlar sadece kimlikleriyle saklanıyor; o günün listesinde varsa en üstte görünüyor.

    fun matchIds(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_MATCHES, emptySet()).orEmpty()

    // Favorideyse çıkarır, değilse ekler. Yeni durumu döndürür (true = artık favori).
    fun toggleMatch(context: Context, matchId: String): Boolean {
        val current = matchIds(context).toMutableSet()
        val nowFavorite = if (matchId in current) {
            current.remove(matchId)
            false
        } else {
            current.add(matchId)
            true
        }
        prefs(context).edit().putStringSet(KEY_MATCHES, current).apply()
        return nowFavorite
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}