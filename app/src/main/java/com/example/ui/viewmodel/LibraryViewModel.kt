package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.backup.BackupPayload
import com.example.data.backup.BackupExportImportManager
import com.example.data.firebase.MovieLibraryRepository
import com.example.data.model.Movie
import com.example.data.model.SavedMovieEntry
import com.example.data.model.UserProfile
import com.example.data.model.WatchStatus
import com.example.data.settings.AppSettingsRepository
import com.example.data.settings.PlaybackProgressStore
import com.example.util.AppCrashLogStore
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface LibraryUiState {
  data object Loading : LibraryUiState

  data class Success(val entries: List<SavedMovieEntry>) : LibraryUiState

  data class Error(val message: String) : LibraryUiState
}

enum class LibraryFilter(val label: String) {
  ALL("All"),
  WATCHLIST("My Watchlist"),
  WATCHING("Watching"),
  WATCHED("Watched"),
  FAVORITES("Favorites"),
}

class LibraryViewModel(
  private val libraryRepository: MovieLibraryRepository,
  private val currentUserId: String,
) : ViewModel() {

  private val _isSyncPending = MutableStateFlow(false)
  val isSyncPending: StateFlow<Boolean> = _isSyncPending.asStateFlow()

  private val _isManualSyncing = MutableStateFlow(false)
  val isManualSyncing: StateFlow<Boolean> = _isManualSyncing.asStateFlow()

  val libraryState: StateFlow<LibraryUiState> =
    libraryRepository
      .observeMyWatchlist(currentUserId)
      .map<com.example.data.firebase.MyWatchlistSnapshot, LibraryUiState> { snap ->
        _isSyncPending.value = snap.hasPendingWrites
        val sorted = snap.entries.sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
        val snapErr = snap.errorMessage
        if (!snapErr.isNullOrBlank() && sorted.isEmpty()) {
          LibraryUiState.Error(snapErr)
        } else {
          if (!snapErr.isNullOrBlank()) {
            _actionMessage.value = snapErr
          }
          LibraryUiState.Success(sorted)
        }
      }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing My Watchlist", rootError)
        AppCrashLogStore.record("LibraryVM", "ERROR", rootError.message ?: "Watchlist stream error")
        emit(LibraryUiState.Error(rootError.message ?: "Failed to load My Watchlist"))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = LibraryUiState.Loading,
      )

  val userProfile: StateFlow<UserProfile?> =
    libraryRepository
      .observeUserProfile(currentUserId)
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        Log.w(TAG, "Error observing user profile", firestoreError ?: error)
        emit(null)
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = null,
      )

  private val _selectedFilter = MutableStateFlow(LibraryFilter.ALL)
  val selectedFilter: StateFlow<LibraryFilter> = _selectedFilter.asStateFlow()

  private val _actionMessage = MutableStateFlow<String?>(null)
  val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

  private val _isSaving = MutableStateFlow(false)
  val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

  init {
    viewModelScope.launch {
      libraryRepository.migrateLegacyLibraryIfNeeded(currentUserId)
    }
  }

  fun syncUserProfile(user: FirebaseUser) {
    viewModelScope.launch {
      libraryRepository.ensureUserProfile(user).onFailure { err ->
        _actionMessage.value = err.localizedMessage ?: "Could not sync cloud profile"
      }
    }
  }

  fun syncBackupNow() {
    if (_isManualSyncing.value) return
    viewModelScope.launch {
      _isManualSyncing.value = true
      libraryRepository
        .syncCloudBackup()
        .onSuccess { count ->
          _isSyncPending.value = false
          _actionMessage.value = "Backed up $count title(s) in My Watchlist to Cloud"
        }
        .onFailure { err ->
          _actionMessage.value =
            err.localizedMessage ?: "Saved locally on device — will sync when online"
        }
      _isManualSyncing.value = false
    }
  }

  fun importGuestEntries(guestEntries: List<SavedMovieEntry>, onImported: () -> Unit) {
    if (guestEntries.isEmpty()) return
    viewModelScope.launch {
      var syncedAny = false
      guestEntries.forEach { entry ->
        val res =
          libraryRepository.saveOrUpdateLibraryEntry(
            movie = entry.toMovie(),
            watchStatus = entry.watchStatusEnum(),
            favorite = entry.favorite,
            personalRating = entry.personalRating.toInt(),
            personalNote = entry.personalNote,
          )
        if (res.isSuccess) syncedAny = true
      }
      if (syncedAny) {
        onImported()
        _actionMessage.value = "Synced ${guestEntries.size} saved title(s) to My Watchlist"
      }
    }
  }

  fun restoreBackup(
    payload: BackupPayload,
    settingsRepo: AppSettingsRepository,
    progressStore: PlaybackProgressStore,
  ) {
    viewModelScope.launch {
      _isSaving.value = true
      val summary =
        BackupExportImportManager.restoreBackup(
          payload = payload,
          settingsRepo = settingsRepo,
          progressStore = progressStore,
          saveLibraryEntry = { entry ->
            libraryRepository.saveOrUpdateLibraryEntry(
              movie = entry.toMovie(),
              watchStatus = entry.watchStatusEnum(),
              favorite = entry.favorite,
              personalRating = entry.personalRating.toInt(),
              personalNote = entry.personalNote,
            )
          },
        )
      _isSaving.value = false
      _actionMessage.value =
        "Restored ${summary.restoredLibraryItems} watchlist item(s) & ${summary.restoredProgressItems} progress item(s)"
    }
  }

  fun selectFilter(filter: LibraryFilter) {
    _selectedFilter.update { filter }
  }

  fun updatePreferredGenre(genre: String) {
    viewModelScope.launch {
      libraryRepository.updatePreferredGenre(genre).onFailure { err ->
        _actionMessage.value = err.localizedMessage ?: "Could not update preference"
      }
    }
  }

  fun toggleQuickWatchlist(movie: Movie, existingEntry: SavedMovieEntry?) {
    viewModelScope.launch {
      _isSaving.value = true
      val result =
        if (existingEntry == null) {
          libraryRepository.saveOrUpdateLibraryEntry(
            movie = movie,
            watchStatus = WatchStatus.WANT_TO_WATCH,
            favorite = false,
            personalRating = 0,
            personalNote = null,
          )
        } else {
          libraryRepository.removeFromLibrary(movie.id)
        }
      _isSaving.value = false
      result
        .onSuccess {
          _actionMessage.value =
            if (existingEntry == null) "Added \"${movie.title}\" to My Watchlist"
            else "Removed \"${movie.title}\" from My Watchlist"
        }
        .onFailure { err ->
          _actionMessage.value = err.localizedMessage ?: "Failed to update My Watchlist"
        }
    }
  }

  fun toggleFavorite(movie: Movie, existingEntry: SavedMovieEntry?) {
    viewModelScope.launch {
      _isSaving.value = true
      val nextFav = !(existingEntry?.favorite ?: false)
      val status = existingEntry?.watchStatusEnum() ?: WatchStatus.WANT_TO_WATCH
      val rating = existingEntry?.personalRating?.toInt() ?: 0
      val note = existingEntry?.personalNote
      val result =
        libraryRepository.saveOrUpdateLibraryEntry(
          movie = movie,
          watchStatus = status,
          favorite = nextFav,
          personalRating = rating,
          personalNote = note,
        )
      _isSaving.value = false
      result
        .onSuccess {
          _actionMessage.value =
            if (nextFav) "Added \"${movie.title}\" to Favorites"
            else "Removed \"${movie.title}\" from Favorites"
        }
        .onFailure { err ->
          _actionMessage.value = err.localizedMessage ?: "Failed to update favorite"
        }
    }
  }

  fun saveEntryDetails(
    movie: Movie,
    watchStatus: WatchStatus,
    favorite: Boolean,
    personalRating: Int,
    personalNote: String,
  ) {
    viewModelScope.launch {
      _isSaving.value = true
      val result =
        libraryRepository.saveOrUpdateLibraryEntry(
          movie = movie,
          watchStatus = watchStatus,
          favorite = favorite,
          personalRating = personalRating,
          personalNote = personalNote,
        )
      _isSaving.value = false
      result
        .onSuccess { _actionMessage.value = "Saved \"${movie.title}\" to My Watchlist" }
        .onFailure { err ->
          _actionMessage.value = err.localizedMessage ?: "Failed to save movie details"
        }
    }
  }

  fun removeMovie(movieId: String, title: String) {
    viewModelScope.launch {
      _isSaving.value = true
      libraryRepository
        .removeFromLibrary(movieId)
        .onSuccess { _actionMessage.value = "Removed \"$title\" from My Watchlist" }
        .onFailure { err ->
          _actionMessage.value = err.localizedMessage ?: "Failed to remove movie"
        }
      _isSaving.value = false
    }
  }

  fun clearMessage() {
    _actionMessage.value = null
  }

  private companion object {
    const val TAG = "LibraryVM"
    const val STOP_TIMEOUT_MILLIS = 5000L
  }
}
