package com.focuslock.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.focuslock.app.core.EventLog
import com.focuslock.app.core.Health
import com.focuslock.app.lock.LockManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class UiState(
    val lock: LockManager.LockState,
    val accessibility: Boolean,
    val battery: Boolean,
    val admin: Boolean,
    val notifications: Boolean,
    val instagram: Boolean,
    val youtube: Boolean,
    val adult: Boolean,
    val toast: Boolean,
    val onboarded: Boolean,
)

class MainViewModel(private val app: Application) : AndroidViewModel(app) {
    private val lm = LockManager.get(app)
    private val _ui = MutableStateFlow(snapshot())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    init {
        EventLog.init(app)
        viewModelScope.launch {
            while (isActive) {
                lm.syncIfPending()
                _ui.value = snapshot()
                delay(1000)
            }
        }
    }

    private fun snapshot() = UiState(
        lock = lm.refresh(),
        accessibility = Health.accessibilityEnabled(app),
        battery = Health.batteryIgnored(app),
        admin = Health.adminActive(app),
        notifications = Health.notificationsGranted(app),
        instagram = lm.instagramEnabled,
        youtube = lm.youtubeEnabled,
        adult = lm.adultEnabled,
        toast = lm.toastEnabled,
        onboarded = lm.onboarded,
    )

    fun setInstagram(v: Boolean) { lm.setInstagramEnabled(v); _ui.value = snapshot() }
    fun setYoutube(v: Boolean) { lm.setYoutubeEnabled(v); _ui.value = snapshot() }
    fun setAdult(v: Boolean) { lm.setAdultEnabled(v); _ui.value = snapshot() }
    fun setToast(v: Boolean) { lm.setToastEnabled(v); _ui.value = snapshot() }
    fun completeOnboarding() { lm.onboarded = true; _ui.value = snapshot() }
    fun startLock(ms: Long) {
        viewModelScope.launch { lm.start(ms); _ui.value = snapshot() }
    }
}
