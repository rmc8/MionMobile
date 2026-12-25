package com.rmc8.mionmobile

import android.app.Application
import com.rmc8.mionmobile.shared.LibraryRepository
import com.rmc8.mionmobile.shared.MionAskAnswer
import com.rmc8.mionmobile.shared.MionSearchResult
import com.rmc8.mionmobile.shared.MionStatsOverview
import com.rmc8.mionmobile.shared.MionTranscript
import com.rmc8.mionmobile.ui.formatErrorMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal class MionInsightsController(
    private val application: Application,
    private val repository: LibraryRepository,
    private val scope: CoroutineScope,
    private val mionSync: MionSyncManager,
) {
    private val _transcriptLoading = MutableStateFlow(false)
    val transcriptLoading: StateFlow<Boolean> = _transcriptLoading.asStateFlow()

    private val _transcript = MutableStateFlow<MionTranscript?>(null)
    val transcript: StateFlow<MionTranscript?> = _transcript.asStateFlow()

    private val _transcriptError = MutableStateFlow<String?>(null)
    val transcriptError: StateFlow<String?> = _transcriptError.asStateFlow()

    private val _semanticResults = MutableStateFlow<List<MionSearchResult>>(emptyList())
    val semanticResults: StateFlow<List<MionSearchResult>> = _semanticResults.asStateFlow()

    private val _semanticAnswer = MutableStateFlow<MionAskAnswer?>(null)
    val semanticAnswer: StateFlow<MionAskAnswer?> = _semanticAnswer.asStateFlow()

    private val _semanticLoading = MutableStateFlow(false)
    val semanticLoading: StateFlow<Boolean> = _semanticLoading.asStateFlow()

    private val _semanticError = MutableStateFlow<String?>(null)
    val semanticError: StateFlow<String?> = _semanticError.asStateFlow()

    private val _mionStats = MutableStateFlow<MionStatsOverview?>(null)
    val mionStats: StateFlow<MionStatsOverview?> = _mionStats.asStateFlow()

    private val _mionStatsLoading = MutableStateFlow(false)
    val mionStatsLoading: StateFlow<Boolean> = _mionStatsLoading.asStateFlow()

    private val _mionStatsError = MutableStateFlow<String?>(null)
    val mionStatsError: StateFlow<String?> = _mionStatsError.asStateFlow()

    fun loadTranscript(episodeId: Long) {
        scope.launch {
            _transcriptLoading.value = true
            _transcriptError.value = null
            _transcript.value = null
            if (mionSync.serverUrl.value.isBlank() || mionSync.apiKey.value.isBlank()) {
                _transcriptError.value = application.getString(R.string.transcript_mion_required)
                _transcriptLoading.value = false
                return@launch
            }
            val remoteId = repository.episodeRemoteId(episodeId)
            if (remoteId == null) {
                _transcriptError.value = application.getString(R.string.transcript_empty)
                _transcriptLoading.value = false
                return@launch
            }
            mionSync.fetchTranscript(remoteId)
                .onSuccess { transcript ->
                    _transcript.value = transcript
                    if (transcript == null) {
                        _transcriptError.value = application.getString(R.string.transcript_empty)
                    }
                }
                .onFailure { err ->
                    _transcriptError.value = formatErrorMessage(application, err)
                }
            _transcriptLoading.value = false
        }
    }

    fun runSemanticSearch(query: String) {
        val term = query.trim()
        if (term.isEmpty()) return
        _semanticLoading.value = true
        _semanticError.value = null
        _semanticAnswer.value = null
        scope.launch {
            mionSync.semanticSearch(term)
                .onSuccess { _semanticResults.value = it }
                .onFailure { err ->
                    _semanticError.value = formatErrorMessage(application, err)
                    _semanticResults.value = emptyList()
                }
            _semanticLoading.value = false
        }
    }

    fun askLibrary(question: String) {
        val term = question.trim()
        if (term.isEmpty()) return
        _semanticLoading.value = true
        _semanticError.value = null
        _semanticResults.value = emptyList()
        scope.launch {
            mionSync.askLibrary(term)
                .onSuccess { _semanticAnswer.value = it }
                .onFailure { err ->
                    _semanticError.value = formatErrorMessage(application, err)
                    _semanticAnswer.value = null
                }
            _semanticLoading.value = false
        }
    }

    suspend fun resolveLocalEpisodeId(remoteId: Long): Long? = repository.findEpisodeIdByRemoteId(remoteId)

    fun refreshMionStats() {
        if (mionSync.serverUrl.value.isBlank() || mionSync.apiKey.value.isBlank()) {
            _mionStats.value = null
            _mionStatsError.value = null
            return
        }
        _mionStatsLoading.value = true
        _mionStatsError.value = null
        scope.launch {
            mionSync.fetchStatsOverview()
                .onSuccess { _mionStats.value = it }
                .onFailure { err ->
                    _mionStatsError.value = formatErrorMessage(application, err)
                }
            _mionStatsLoading.value = false
        }
    }
}
