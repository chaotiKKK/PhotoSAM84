package com.photosam84.app.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.photosam84.app.R
import com.photosam84.app.data.DocumentRepository
import com.photosam84.app.data.RecentsStore
import com.photosam84.app.data.SettingsStore
import com.photosam84.app.domain.model.Document
import com.photosam84.app.domain.model.RecentItem
import com.photosam84.app.editor.EditorSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

data class HomeUiState(
    val themeId: Int = 1,
    val darkMode: Int = 0,
    val dynamicColor: Boolean = false,
    val largeText: Boolean = false,
    val haptics: Boolean = true,
    val stylusOnly: Boolean = false,
    val invertGestures: Boolean = false,
    val oneHand: Boolean = false,
    val onboardingDone: Boolean = false,
    val recents: List<RecentItem> = emptyList(),
    val thumbs: Map<String, Bitmap> = emptyMap(),
    val hasAutosave: Boolean = false,
    val loading: Boolean = false
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    application: Application,
    private val repository: DocumentRepository,
    private val recents: RecentsStore,
    private val settings: SettingsStore,
    private val session: EditorSession
) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    init {
        loadFromPrefs()
        refreshRecents()
    }

    private fun loadFromPrefs() {
        _state.value = _state.value.copy(
            themeId = settings.themeId,
            darkMode = settings.darkMode,
            dynamicColor = settings.dynamicColor,
            largeText = settings.largeText,
            haptics = settings.haptics,
            stylusOnly = settings.stylusOnly,
            invertGestures = settings.invertGestures,
            oneHand = settings.oneHand,
            onboardingDone = settings.onboardingDone,
            hasAutosave = repository.hasAutosave()
        )
        session.haptics = settings.haptics
        session.stylusOnly = settings.stylusOnly
        session.invertGestures = settings.invertGestures
        session.snapRotation = settings.snapRotation
    }

    fun refreshRecents() {
        viewModelScope.launch {
            val items = withContext(Dispatchers.IO) { recents.load() }
            _state.value = _state.value.copy(recents = items, hasAutosave = repository.hasAutosave())
            val thumbs = withContext(Dispatchers.IO) {
                items.mapNotNull { item -> recents.loadThumb(item.thumbPath)?.let { item.path to it } }.toMap()
            }
            _state.value = _state.value.copy(thumbs = thumbs)
        }
    }

    fun setTheme(id: Int) { settings.themeId = id; _state.value = _state.value.copy(themeId = id) }
    fun setDarkMode(mode: Int) { settings.darkMode = mode; _state.value = _state.value.copy(darkMode = mode) }
    fun setDynamic(on: Boolean) { settings.dynamicColor = on; _state.value = _state.value.copy(dynamicColor = on) }
    fun setLargeText(on: Boolean) { settings.largeText = on; _state.value = _state.value.copy(largeText = on) }
    fun setHaptics(on: Boolean) { settings.haptics = on; session.haptics = on; _state.value = _state.value.copy(haptics = on) }
    fun setStylusOnly(on: Boolean) { settings.stylusOnly = on; session.stylusOnly = on; _state.value = _state.value.copy(stylusOnly = on) }
    fun setInvertGestures(on: Boolean) { settings.invertGestures = on; session.invertGestures = on; _state.value = _state.value.copy(invertGestures = on) }
    fun setOneHand(on: Boolean) { settings.oneHand = on; _state.value = _state.value.copy(oneHand = on) }
    fun completeOnboarding() { settings.onboardingDone = true; _state.value = _state.value.copy(onboardingDone = true) }
    fun resetOnboarding() { settings.onboardingDone = false; _state.value = _state.value.copy(onboardingDone = false) }

    fun createDocument(name: String, width: Int, height: Int, dpi: Int, bgArgb: Int?): Document? {
        return runCatching { repository.newDocument(name, width, height, dpi, bgArgb) }.getOrElse { null }
    }

    fun openUri(uri: Uri): Document? {
        return runCatching { repository.openUri(uri) }.getOrElse {
            _messages.tryEmit(getApplication<Application>().getString(R.string.error_open_failed))
            null
        }
    }

    fun openTextDocument(name: String, text: String): Document = repository.createTextDocument(name, text)

    fun recoverAutosave(): Document? {
        val doc = repository.loadAutosave()
        if (doc == null) _messages.tryEmit(getApplication<Application>().getString(R.string.error_open_failed))
        return doc
    }

    fun openRecent(item: RecentItem): Document? {
        return runCatching {
            if (item.path.endsWith(".pforge")) repository.openProjectFile(File(item.path))
            else repository.openUri(Uri.parse(item.path))
        }.getOrNull()
    }

    fun deleteRecent(item: RecentItem) {
        recents.remove(item.path)
        refreshRecents()
    }

    fun discardAutosave() {
        repository.clearAutosave()
        _state.value = _state.value.copy(hasAutosave = false)
    }

    fun onDocumentReady(doc: Document) {
        repository.clearAutosave()
    }
}
