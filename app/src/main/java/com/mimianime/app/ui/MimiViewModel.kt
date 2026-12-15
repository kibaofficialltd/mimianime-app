package com.mimianime.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mimianime.app.MimiAnimeApp
import com.mimianime.app.data.download.DownloadEngine
import com.mimianime.app.data.model.AniListUser
import com.mimianime.app.data.model.ChapterItem
import com.mimianime.app.data.model.DownloadRecord
import com.mimianime.app.data.model.EpisodeItem
import com.mimianime.app.data.model.EverythingMoeEntry
import com.mimianime.app.data.model.LibraryEntry
import com.mimianime.app.data.model.LibraryStatus
import com.mimianime.app.data.model.MediaCategory
import com.mimianime.app.data.model.MediaDetail
import com.mimianime.app.data.model.MediaItem
import com.mimianime.app.data.model.ScheduleItem
import com.mimianime.app.data.repository.MimiRepository
import com.mimianime.app.data.source.AniListApi
import com.mimianime.app.data.source.EverythingMoeApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val isLoading: Boolean = true,
    val selectedCategory: MediaCategory? = null,
    val featured: List<MediaItem> = emptyList(),
    val animeList: List<MediaItem> = emptyList(),
    val donghuaList: List<MediaItem> = emptyList(),
    val mangaList: List<MediaItem> = emptyList(),
    val manhwaList: List<MediaItem> = emptyList(),
    val manhuaList: List<MediaItem> = emptyList(),
    val novelList: List<MediaItem> = emptyList(),
    val dramaList: List<MediaItem> = emptyList(),
    val movieList: List<MediaItem> = emptyList(),
    val error: String? = null
)

data class ExploreUiState(
    val query: String = "",
    val selectedCategory: MediaCategory? = null,
    val selectedGenre: String? = null,
    val selectedSort: String = "TRENDING_DESC",
    val results: List<MediaItem> = emptyList(),
    val rankings: List<MediaItem> = emptyList(),
    val scheduleDayOffset: Int = 0,
    val schedule: List<ScheduleItem> = emptyList(),
    val isLoading: Boolean = false,
    val isScheduleLoading: Boolean = false,
    val error: String? = null
)

data class SourcesUiState(
    val isLoading: Boolean = false,
    val entries: List<EverythingMoeEntry> = emptyList(),
    val selectedType: String = "all",
    val query: String = "",
    val error: String? = null
)

class MimiViewModel(application: Application) : AndroidViewModel(application) {
    val store = MimiAnimeApp.instance.localStore

    val library: StateFlow<List<LibraryEntry>> = store.library
    val history: StateFlow<List<LibraryEntry>> = store.history
    val downloads: StateFlow<List<DownloadRecord>> = store.downloads

    val showAdult: StateFlow<Boolean> = store.showAdultFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val preferredAudio: StateFlow<String> = store.preferredAudioFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, "sub")
    val webtoonMode: StateFlow<Boolean> = store.webtoonModeFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val novelFontSize: StateFlow<Int> = store.novelFontSizeFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, 18)
    val novelTheme: StateFlow<String> = store.novelThemeFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, "VIOLET")
    val dataSaverMode: StateFlow<Boolean> = store.dataSaverModeFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val mimiPetEnabled: StateFlow<Boolean> = store.mimiPetEnabledFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val anilistToken: StateFlow<String> = store.anilistTokenFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    private val _showTutorial = MutableStateFlow(false)
    val showTutorial: StateFlow<Boolean> = _showTutorial.asStateFlow()

    private val _homeState = MutableStateFlow(HomeUiState())
    val homeState: StateFlow<HomeUiState> = _homeState.asStateFlow()

    private val _exploreState = MutableStateFlow(ExploreUiState())
    val exploreState: StateFlow<ExploreUiState> = _exploreState.asStateFlow()

    private val _sourcesState = MutableStateFlow(SourcesUiState())
    val sourcesState: StateFlow<SourcesUiState> = _sourcesState.asStateFlow()

    private val _anilistUser = MutableStateFlow<AniListUser?>(null)
    val anilistUser: StateFlow<AniListUser?> = _anilistUser.asStateFlow()

    private val _activeDetail = MutableStateFlow<MediaDetail?>(null)
    val activeDetail: StateFlow<MediaDetail?> = _activeDetail.asStateFlow()

    init {
        loadHome()
        viewModelScope.launch {
            val tutDone = store.tutorialCompletedFlow.first()
            if (!tutDone) {
                _showTutorial.value = true
            }
            val tok = store.anilistTokenFlow.first()
            if (tok.isNotBlank()) refreshAnilistProfile(tok)
        }
    }

    fun selectHomeCategory(cat: MediaCategory?) {
        _homeState.value = _homeState.value.copy(selectedCategory = cat)
        if (cat != null) {
            val alreadyLoaded = when (cat) {
                MediaCategory.ANIME -> _homeState.value.animeList.isNotEmpty()
                MediaCategory.DONGHUA -> _homeState.value.donghuaList.isNotEmpty()
                MediaCategory.MANGA -> _homeState.value.mangaList.isNotEmpty()
                MediaCategory.MANHWA -> _homeState.value.manhwaList.isNotEmpty()
                MediaCategory.MANHUA -> _homeState.value.manhuaList.isNotEmpty()
                MediaCategory.NOVEL -> _homeState.value.novelList.isNotEmpty()
                MediaCategory.ASIAN_DRAMA -> _homeState.value.dramaList.isNotEmpty()
                MediaCategory.MOVIES -> _homeState.value.movieList.isNotEmpty()
            }
            if (!alreadyLoaded) {
                viewModelScope.launch {
                    val list = runCatching {
                        MimiRepository.fetchCategoryFeed(cat, showAdult.value, perPage = 12)
                    }.getOrDefault(emptyList())
                    _homeState.value = when (cat) {
                        MediaCategory.ANIME -> _homeState.value.copy(animeList = list)
                        MediaCategory.DONGHUA -> _homeState.value.copy(donghuaList = list)
                        MediaCategory.MANGA -> _homeState.value.copy(mangaList = list)
                        MediaCategory.MANHWA -> _homeState.value.copy(manhwaList = list)
                        MediaCategory.MANHUA -> _homeState.value.copy(manhuaList = list)
                        MediaCategory.NOVEL -> _homeState.value.copy(novelList = list)
                        MediaCategory.ASIAN_DRAMA -> _homeState.value.copy(dramaList = list)
                        MediaCategory.MOVIES -> _homeState.value.copy(movieList = list)
                    }
                }
            }
        }
    }

    fun loadHome() {
        viewModelScope.launch {
            val adult = showAdult.value
            _homeState.value = _homeState.value.copy(isLoading = true, error = null)
            try {
                // Wave 1: primary rows paint fast with minimal bandwidth (perPage = 10)
                val animeD = async { runCatching { MimiRepository.fetchCategoryFeed(MediaCategory.ANIME, adult, perPage = 10) }.getOrDefault(emptyList()) }
                val donghuaD = async { runCatching { MimiRepository.fetchCategoryFeed(MediaCategory.DONGHUA, adult, perPage = 10) }.getOrDefault(emptyList()) }
                val manhwaD = async { runCatching { MimiRepository.fetchCategoryFeed(MediaCategory.MANHWA, adult, perPage = 10) }.getOrDefault(emptyList()) }
                val dramaD = async { runCatching { MimiRepository.fetchCategoryFeed(MediaCategory.ASIAN_DRAMA, adult, perPage = 10) }.getOrDefault(emptyList()) }

                val anime = animeD.await()
                val donghua = donghuaD.await()
                val manhwa = manhwaD.await()
                val drama = dramaD.await()

                val featured = (anime.take(2) + donghua.take(1) + manhwa.take(1) + drama.take(1))
                    .distinctBy { it.id }

                _homeState.value = _homeState.value.copy(
                    isLoading = false,
                    featured = featured,
                    animeList = anime,
                    donghuaList = donghua,
                    manhwaList = manhwa,
                    dramaList = drama,
                    error = if (featured.isEmpty() && anime.isEmpty()) {
                        "Unable to reach sources. Check your internet connection."
                    } else null
                )

                // Wave 2: remaining rows load quietly after UI is interactive
                val mangaD = async { runCatching { MimiRepository.fetchCategoryFeed(MediaCategory.MANGA, adult, perPage = 10) }.getOrDefault(emptyList()) }
                val manhuaD = async { runCatching { MimiRepository.fetchCategoryFeed(MediaCategory.MANHUA, adult, perPage = 10) }.getOrDefault(emptyList()) }
                val novelD = async { runCatching { MimiRepository.fetchCategoryFeed(MediaCategory.NOVEL, adult, perPage = 10) }.getOrDefault(emptyList()) }
                val movieD = async { runCatching { MimiRepository.fetchCategoryFeed(MediaCategory.MOVIES, adult, perPage = 10) }.getOrDefault(emptyList()) }

                _homeState.value = _homeState.value.copy(
                    mangaList = mangaD.await(),
                    manhuaList = manhuaD.await(),
                    novelList = novelD.await(),
                    movieList = movieD.await()
                )
            } catch (e: Exception) {
                _homeState.value = _homeState.value.copy(
                    isLoading = false,
                    error = e.message ?: "Failed to load home feed"
                )
            }
        }
    }

    fun updateExploreQuery(q: String) {
        _exploreState.value = _exploreState.value.copy(query = q)
    }

    fun selectExploreCategory(cat: MediaCategory?) {
        _exploreState.value = _exploreState.value.copy(selectedCategory = cat)
        runExploreSearch()
    }

    fun selectExploreGenre(genre: String?) {
        _exploreState.value = _exploreState.value.copy(selectedGenre = genre)
        runExploreSearch()
    }

    fun selectExploreSort(sort: String) {
        _exploreState.value = _exploreState.value.copy(selectedSort = sort)
        runExploreSearch()
    }

    fun runExploreSearch() {
        viewModelScope.launch {
            val st = _exploreState.value
            val adult = showAdult.value
            _exploreState.value = st.copy(isLoading = true, error = null)
            try {
                val list = MimiRepository.searchAll(
                    query = st.query,
                    category = st.selectedCategory,
                    includeAdult = adult,
                    genre = st.selectedGenre,
                    sort = st.selectedSort
                )
                val rank = if (st.query.isBlank() && st.selectedSort == "SCORE_DESC") {
                    list
                } else {
                    MimiRepository.fetchCategoryFeed(
                        st.selectedCategory ?: MediaCategory.ANIME,
                        adult,
                        sort = "SCORE_DESC"
                    )
                }
                _exploreState.value = _exploreState.value.copy(
                    isLoading = false,
                    results = list,
                    rankings = rank
                )
            } catch (e: Exception) {
                _exploreState.value = _exploreState.value.copy(
                    isLoading = false,
                    error = e.message ?: "Search failed"
                )
            }
        }
    }

    fun loadSchedule(dayOffset: Int) {
        viewModelScope.launch {
            _exploreState.value = _exploreState.value.copy(
                scheduleDayOffset = dayOffset,
                isScheduleLoading = true
            )
            val list = runCatching { MimiRepository.fetchAiringSchedule(dayOffset) }
                .getOrDefault(emptyList())
            _exploreState.value = _exploreState.value.copy(
                isScheduleLoading = false,
                schedule = list
            )
        }
    }

    fun loadEverythingMoe(force: Boolean = false) {
        viewModelScope.launch {
            _sourcesState.value = _sourcesState.value.copy(isLoading = true, error = null)
            try {
                val list = EverythingMoeApi.fetchDirectory(force)
                _sourcesState.value = _sourcesState.value.copy(isLoading = false, entries = list)
            } catch (e: Exception) {
                _sourcesState.value = _sourcesState.value.copy(
                    isLoading = false,
                    error = e.message ?: "Failed to load EverythingMoe index"
                )
            }
        }
    }

    fun selectEverythingMoeType(type: String) {
        _sourcesState.value = _sourcesState.value.copy(selectedType = type)
    }

    fun updateEverythingMoeQuery(q: String) {
        _sourcesState.value = _sourcesState.value.copy(query = q)
    }

    fun setActiveDetail(detail: MediaDetail) {
        _activeDetail.value = detail
    }

    fun toggleAdult(enabled: Boolean) {
        viewModelScope.launch {
            store.setShowAdult(enabled)
            loadHome()
        }
    }

    fun setPreferredAudio(track: String) {
        viewModelScope.launch { store.setPreferredAudio(track) }
    }

    fun setWebtoonMode(enabled: Boolean) {
        viewModelScope.launch { store.setWebtoonMode(enabled) }
    }

    fun setNovelFontSize(size: Int) {
        viewModelScope.launch { store.setNovelFontSize(size) }
    }

    fun setNovelTheme(theme: String) {
        viewModelScope.launch { store.setNovelTheme(theme) }
    }

    fun setDataSaverMode(enabled: Boolean) {
        viewModelScope.launch { store.setDataSaverMode(enabled) }
    }

    fun setMimiPetEnabled(enabled: Boolean) {
        viewModelScope.launch { store.setMimiPetEnabled(enabled) }
    }

    fun startTutorial() {
        _showTutorial.value = true
    }

    fun finishTutorial() {
        _showTutorial.value = false
        viewModelScope.launch { store.setTutorialCompleted(true) }
    }

    fun saveToLibrary(item: MediaItem, status: LibraryStatus, progress: String = "") {
        store.upsertLibrary(item, status, progress)
        val tok = anilistToken.value
        val alId = item.anilistId
        if (tok.isNotBlank() && alId != null) {
            viewModelScope.launch {
                AniListApi.syncMediaListEntry(tok, alId, status)
            }
        }
    }

    fun removeFromLibrary(item: MediaItem) {
        store.removeFromLibrary("${item.category.name}:${item.id}")
    }

    fun onAnilistTokenReceived(token: String) {
        viewModelScope.launch {
            store.setAnilistToken(token)
            refreshAnilistProfile(token)
        }
    }

    fun logoutAnilist() {
        viewModelScope.launch {
            store.setAnilistToken("")
            _anilistUser.value = null
        }
    }

    private suspend fun refreshAnilistProfile(token: String) {
        val user = runCatching { AniListApi.fetchViewer(token) }.getOrNull() ?: return
        _anilistUser.value = user
    }

    fun syncAnilistLists() {
        val tok = anilistToken.value
        val uid = _anilistUser.value?.id ?: return
        if (tok.isBlank()) return
        viewModelScope.launch {
            val animeEntries = runCatching { AniListApi.fetchUserList(tok, uid, "ANIME") }.getOrDefault(emptyList())
            val mangaEntries = runCatching { AniListApi.fetchUserList(tok, uid, "MANGA") }.getOrDefault(emptyList())
            (animeEntries + mangaEntries).forEach { e ->
                store.upsertLibrary(e.item, e.status, e.progress)
            }
        }
    }

    fun downloadEpisode(detail: MediaDetail, episode: EpisodeItem, track: String = preferredAudio.value) {
        viewModelScope.launch {
            val stream = runCatching {
                MimiRepository.resolveEpisodeStream(detail, episode, "", track)
            }.getOrNull()
            val url = stream?.downloadUrl?.ifBlank { stream.streamUrl }.orEmpty()
            if (url.isNotBlank()) {
                val subs = stream?.subtitles.orEmpty()
                val bestIdx = com.mimianime.app.data.model.VttParser.pickBestDefaultIndex(subs)
                val subUrl = subs.getOrNull(bestIdx)?.url.orEmpty()
                DownloadEngine.enqueueVideoDownload(
                    context = getApplication(),
                    item = detail.item,
                    episodeTitle = "Ep ${if (episode.number == episode.number.toLong().toDouble()) episode.number.toLong() else episode.number} - ${episode.title}",
                    streamUrl = url,
                    subtitleUrl = subUrl,
                    headers = stream?.headers ?: emptyMap()
                )
            } else {
                // Record failed attempt with helpful message if embed-only
                store.upsertDownload(
                    com.mimianime.app.data.model.DownloadRecord(
                        id = "err_${episode.id}_${System.currentTimeMillis()}",
                        kind = com.mimianime.app.data.model.DownloadKind.VIDEO,
                        mediaKey = "${detail.item.category.name}:${detail.item.id}",
                        mediaTitle = detail.item.title,
                        itemTitle = episode.title,
                        category = detail.item.category,
                        coverUrl = detail.item.coverUrl,
                        status = com.mimianime.app.data.model.DownloadStatus.FAILED,
                        errorMessage = "Server is embed-only. Open player to sniff MP4/HLS stream."
                    )
                )
            }
        }
    }

    fun downloadMangaChapter(item: MediaItem, chapter: ChapterItem) {
        DownloadEngine.enqueueMangaChapterDownload(getApplication(), item, chapter)
    }

    fun downloadNovelChapter(item: MediaItem, chapter: ChapterItem) {
        DownloadEngine.enqueueNovelChapterDownload(getApplication(), item, chapter)
    }

    fun cancelDownload(id: String) {
        DownloadEngine.cancelDownload(getApplication(), id)
    }

    fun deleteDownload(id: String) {
        store.removeDownload(id)
    }
}
