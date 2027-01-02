package io.github.aedev.flow.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.aedev.flow.R
import io.github.aedev.flow.data.account.AccountList
import io.github.aedev.flow.data.model.Video
import io.github.aedev.flow.data.music.DownloadedTrack
import io.github.aedev.flow.data.music.model.MusicTrack
import io.github.aedev.flow.data.video.DownloadedVideo
import io.github.aedev.flow.ui.OnTabReselected
import io.github.aedev.flow.ui.components.layout.flowBottomContentPadding
import io.github.aedev.flow.ui.components.layout.navigation.FlowTab
import io.github.aedev.flow.ui.components.layout.topbar.FlowTopBar
import io.github.aedev.flow.ui.components.library.LibraryNavigationRow
import io.github.aedev.flow.ui.components.library.LibrarySection
import io.github.aedev.flow.ui.components.shared.AccountRefreshBox
import io.github.aedev.flow.ui.components.shared.FlowEmptyState
import io.github.aedev.flow.ui.components.shared.FlowMaxContentWidth
import io.github.aedev.flow.ui.components.shared.MediaKind
import io.github.aedev.flow.ui.components.stats.RecapEntryCard
import java.time.format.TextStyle

private val ListVerticalPadding = 12.dp
private val ShelfSpacing = 24.dp
private val RecapCardPadding = 16.dp

internal val ShelfAccountLists = AccountList.entries.toSet() - AccountList.MUSIC_HISTORY

@Composable
fun LibraryScreen(
    onNavigateToHistory: () -> Unit,
    onNavigateToPlaylists: (MediaKind?) -> Unit,
    onNavigateToLikedVideos: () -> Unit,
    onNavigateToLikedMusic: () -> Unit,
    onNavigateToWatchLater: () -> Unit,
    onNavigateToSavedShorts: () -> Unit,
    onNavigateToDownloads: () -> Unit,
    onNavigateToLocalMedia: () -> Unit,
    onManageData: () -> Unit,
    onVideoClick: (Video) -> Unit,
    onHistoryVideoClick: (Video) -> Unit,
    onMusicClick: (MusicTrack, List<MusicTrack>, String) -> Unit,
    onPlaylistClick: (String) -> Unit,
    onMusicPlaylistClick: (String) -> Unit,
    onDownloadedVideoClick: (List<DownloadedVideo>, Int) -> Unit,
    onDownloadedMusicClick: (List<DownloadedTrack>, Int) -> Unit,
    onSavedShortClick: (Video) -> Unit,
    onSearchClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val shortsEnabled by viewModel.shortsEnabled.collectAsStateWithLifecycle()
    val shelfPreviewsEnabled by viewModel.shelfPreviewsEnabled.collectAsStateWithLifecycle()
    val separatePlaylistKinds by viewModel.separatePlaylistKinds.collectAsStateWithLifecycle()
    val isLibraryEmpty by viewModel.isLibraryEmpty.collectAsStateWithLifecycle()
    val recapReady by viewModel.recapReady.collectAsStateWithLifecycle()
    val notesCount by viewModel.notesCount.collectAsStateWithLifecycle()
    val savedCommentsCount by viewModel.savedCommentsCount.collectAsStateWithLifecycle()
    val hiddenSections by viewModel.hiddenSections.collectAsStateWithLifecycle()
    val locale = LocalConfiguration.current.locales[0]
    val listState = rememberLazyListState()
    OnTabReselected(FlowTab.Library.route) { listState.animateScrollToItem(0) }
    val openSection: (LibrarySection) -> Unit = { section ->
        when (section) {
            LibrarySection.HISTORY -> onNavigateToHistory()
            LibrarySection.PLAYLISTS -> onNavigateToPlaylists(null)
            LibrarySection.VIDEO_PLAYLISTS -> onNavigateToPlaylists(MediaKind.Videos)
            LibrarySection.MUSIC_PLAYLISTS -> onNavigateToPlaylists(MediaKind.Music)
            LibrarySection.WATCH_LATER -> onNavigateToWatchLater()
            LibrarySection.LIKED_VIDEOS -> onNavigateToLikedVideos()
            LibrarySection.LIKED_MUSIC -> onNavigateToLikedMusic()
            LibrarySection.DOWNLOADS -> onNavigateToDownloads()
            LibrarySection.SAVED_SHORTS -> onNavigateToSavedShorts()
            LibrarySection.LOCAL_MEDIA -> onNavigateToLocalMedia()
            LibrarySection.NOTES -> Unit
            LibrarySection.SAVED_COMMENTS -> Unit
            LibrarySection.SETTINGS -> onManageData()
        }
    }

    val historyItems by viewModel.history.collectAsStateWithLifecycle()
    val videoPlaylists by viewModel.playlists.collectAsStateWithLifecycle()
    val likedVideos by viewModel.likedVideos.collectAsStateWithLifecycle()
    val watchLaterVideos by viewModel.watchLater.collectAsStateWithLifecycle()
    val activeDownloads by viewModel.activeDownloadCount.collectAsStateWithLifecycle()
    val privateSubtitle = stringResource(R.string.library_private_subtitle)
    val globalActions = io.github.aedev.flow.ui.components.layout.topbar.LocalFlowGlobalActions.current

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            LibraryYouTopBar(
                onSearchClick = onSearchClick,
            )
        },
    ) { padding ->
        AccountRefreshBox(ShelfAccountLists, Modifier.padding(padding), playlists = true) {
            LazyColumn(
                state = listState,
                modifier =
                    modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                contentPadding = PaddingValues(top = 4.dp, bottom = flowBottomContentPadding(ListVerticalPadding)),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "profile-header", contentType = "profile-header") {
                    LibraryProfileHeader()
                }

                item(key = "history-carousel", contentType = "history-carousel") {
                    LibraryHistoryCarouselSection(
                        items = historyItems.orEmpty(),
                        onHeaderClick = onNavigateToHistory,
                        onVideoClick = onHistoryVideoClick,
                    )
                }

                item(key = "library-heading", contentType = "section-heading") {
                    androidx.compose.material3.Text(
                        text = stringResource(R.string.library),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp),
                    )
                }

                val playlists = videoPlaylists.orEmpty()
                playlists.forEach { playlist ->
                    item(key = "playlist:${playlist.id}", contentType = "library-card") {
                        LibrarySectionCardRow(
                            title = playlist.name,
                            subtitle = if (playlist.isPrivate) privateSubtitle else "${playlist.videoCount} videos",
                            thumbnailUrl = playlist.thumbnailUrl,
                            badgeIcon = androidx.compose.material.icons.Icons.AutoMirrored.Filled.PlaylistPlay,
                            isStackedPlaylist = true,
                            onClick = { onPlaylistClick(playlist.id) },
                        )
                    }
                }

                item(key = "liked-videos", contentType = "library-card") {
                    LibrarySectionCardRow(
                        title = stringResource(R.string.liked_videos),
                        subtitle = privateSubtitle,
                        thumbnailUrl = likedVideos?.firstOrNull()?.thumbnailUrl,
                        badgeIcon = androidx.compose.material.icons.Icons.Outlined.ThumbUp,
                        onClick = onNavigateToLikedVideos,
                    )
                }

                item(key = "watch-later", contentType = "library-card") {
                    LibrarySectionCardRow(
                        title = stringResource(R.string.watch_later),
                        subtitle = privateSubtitle,
                        thumbnailUrl = watchLaterVideos?.firstOrNull()?.thumbnailUrl,
                        badgeIcon = androidx.compose.material.icons.Icons.Outlined.Schedule,
                        onClick = onNavigateToWatchLater,
                    )
                }

                item(key = "downloads", contentType = "library-card") {
                    val downloadsSubtitle =
                        if ((activeDownloads ?: 0) > 0) {
                            stringResource(R.string.downloads_section_in_progress)
                        } else {
                            stringResource(R.string.library_downloads_label)
                        }
                    LibrarySectionCardRow(
                        title = stringResource(R.string.library_downloads_label),
                        subtitle = downloadsSubtitle,
                        thumbnailUrl = null,
                        badgeIcon = androidx.compose.material.icons.Icons.Outlined.Download,
                        isDownloadsCard = true,
                        onClick = onNavigateToDownloads,
                    )
                }
            }
        }
    }
}

internal fun LazyListScope.libraryShelves(
    viewModel: LibraryViewModel,
    sections: List<LibrarySection>,
    onOpenSection: (LibrarySection) -> Unit,
    onVideoClick: (Video) -> Unit,
    onHistoryVideoClick: (Video) -> Unit,
    onMusicClick: (MusicTrack, List<MusicTrack>, String) -> Unit,
    onPlaylistClick: (String) -> Unit,
    onMusicPlaylistClick: (String) -> Unit,
    onDownloadedVideoClick: (List<DownloadedVideo>, Int) -> Unit,
    onDownloadedMusicClick: (List<DownloadedTrack>, Int) -> Unit,
    onSavedShortClick: (Video) -> Unit,
) {
    sections.forEach { section ->
        val onTitleClick = { onOpenSection(section) }
        when (section) {
            LibrarySection.HISTORY, LibrarySection.LIKED_MUSIC -> {
                item(key = section.name, contentType = "media-shelf") {
                    LibraryMediaShelfRoute(
                        section = section,
                        itemsFlow = if (section == LibrarySection.HISTORY) viewModel.history else viewModel.likedMusic,
                        onTitleClick = onTitleClick,
                        onVideoClick = if (section == LibrarySection.HISTORY) onHistoryVideoClick else onVideoClick,
                        onMusicClick = onMusicClick,
                        onDownloadedVideoClick = onDownloadedVideoClick,
                        onDownloadedMusicClick = onDownloadedMusicClick,
                    )
                }
            }

            LibrarySection.PLAYLISTS, LibrarySection.VIDEO_PLAYLISTS, LibrarySection.MUSIC_PLAYLISTS -> {
                item(key = section.name, contentType = "playlist-shelf") {
                    LibraryPlaylistsShelf(
                        section = section,
                        videoPlaylistsFlow = viewModel.playlists.takeIf { section != LibrarySection.MUSIC_PLAYLISTS },
                        musicPlaylistsFlow = viewModel.musicPlaylists.takeIf { section != LibrarySection.VIDEO_PLAYLISTS },
                        onTitleClick = onTitleClick,
                        onVideoPlaylistClick = onPlaylistClick,
                        onMusicPlaylistClick = onMusicPlaylistClick,
                    )
                }
            }

            LibrarySection.WATCH_LATER, LibrarySection.LIKED_VIDEOS -> {
                item(key = section.name, contentType = "video-shelf") {
                    LibraryVideoShelf(
                        section = section,
                        videosFlow = if (section == LibrarySection.WATCH_LATER) viewModel.watchLater else viewModel.likedVideos,
                        onTitleClick = onTitleClick,
                        onVideoClick = onVideoClick,
                    )
                }
            }

            LibrarySection.DOWNLOADS -> {
                item(key = section.name, contentType = "media-shelf") {
                    val activeDownloads by viewModel.activeDownloadCount.collectAsStateWithLifecycle()
                    LibraryMediaShelfRoute(
                        section = section,
                        itemsFlow = viewModel.downloads,
                        onTitleClick = onTitleClick,
                        onVideoClick = onVideoClick,
                        onMusicClick = onMusicClick,
                        onDownloadedVideoClick = onDownloadedVideoClick,
                        onDownloadedMusicClick = onDownloadedMusicClick,
                        emptyMessage =
                            stringResource(
                                if ((activeDownloads ?: 0) > 0) R.string.downloads_section_in_progress else R.string.empty_downloads,
                            ),
                    )
                }
            }

            LibrarySection.SAVED_SHORTS -> {
                item(key = section.name, contentType = "shorts-shelf") {
                    LibraryShortsShelfRoute(
                        section = section,
                        shortsFlow = viewModel.savedShorts,
                        onTitleClick = onTitleClick,
                        onShortClick = onSavedShortClick,
                    )
                }
            }

            LibrarySection.LOCAL_MEDIA, LibrarySection.NOTES, LibrarySection.SAVED_COMMENTS, LibrarySection.SETTINGS -> {
                Unit
            }
        }
    }
}
