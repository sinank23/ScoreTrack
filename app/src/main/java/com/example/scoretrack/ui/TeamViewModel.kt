package com.example.scoretrack.ui

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.scoretrack.data.MackolikRepository
import com.example.scoretrack.model.TeamPage
import com.example.scoretrack.model.TeamPlayer
import kotlinx.coroutines.launch
import java.io.IOException

sealed class TeamPageState {
    object Loading : TeamPageState()
    data class Ready(val page: TeamPage) : TeamPageState()
    data class Failed(val message: String) : TeamPageState()
}

sealed class SquadState {
    object Loading : SquadState()
    data class Ready(val players: List<TeamPlayer>) : SquadState()
    data class Failed(val message: String) : SquadState()
}

class TeamViewModel : ViewModel() {

    private val _page = MutableLiveData<TeamPageState>(TeamPageState.Loading)
    val page: LiveData<TeamPageState> get() = _page

    // null = henüz istenmedi (Kadro sekmesine ilk geçişte yüklenir)
    private val _squad = MutableLiveData<SquadState?>()
    val squad: LiveData<SquadState?> get() = _squad

    private var pageLoaded = false

    fun loadPage(teamId: String, force: Boolean = false) {
        if (pageLoaded && !force) return
        pageLoaded = true
        _page.value = TeamPageState.Loading
        viewModelScope.launch {
            _page.value = try {
                val page = MackolikRepository.fetchTeamPage(teamId)
                if (page == null) TeamPageState.Failed("Takım bilgisi bulunamadı.")
                else TeamPageState.Ready(page)
            } catch (e: IOException) {
                pageLoaded = false
                TeamPageState.Failed("İnternet bağlantısı kurulamadı.")
            } catch (e: Exception) {
                pageLoaded = false
                TeamPageState.Failed("Takım sayfası yüklenemedi: ${e.message}")
            }
        }
    }

    fun loadSquadIfNeeded(teamId: String) {
        val current = _squad.value
        if (current != null && current !is SquadState.Failed) return
        _squad.value = SquadState.Loading
        viewModelScope.launch {
            _squad.value = try {
                SquadState.Ready(MackolikRepository.fetchTeamSquad(teamId))
            } catch (e: IOException) {
                SquadState.Failed("İnternet bağlantısı kurulamadı.")
            } catch (e: Exception) {
                SquadState.Failed("Kadro yüklenemedi: ${e.message}")
            }
        }
    }
}