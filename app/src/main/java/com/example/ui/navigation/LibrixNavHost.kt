package com.example.ui.navigation

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.core.ArchiveDeepLink
import com.example.core.FormatUtils
import com.example.database.DownloadTaskEntity
import com.example.di.AppContainer
import com.example.domain.model.MediaTypeFilter
import com.example.ui.components.FloatingBottomNavBar
import com.example.ui.components.FloatingNavItem
import com.example.ui.components.ImagePreviewDialog
import com.example.ui.components.MiniAudioPlayerBar
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.AudioPlayerScreen
import com.example.ui.screens.BackupRestoreScreen
import com.example.ui.screens.CollectionDetailScreen
import com.example.ui.screens.DownloadManagerScreen
import com.example.ui.screens.EpubReaderScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ItemDetailsScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PdfReaderScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.UploadItemScreen
import com.example.ui.screens.VideoPlayerScreen
import com.example.ui.screens.WaybackScreen
import com.example.ui.screens.WaybackWebViewScreen
import com.example.ui.viewmodel.AccountViewModel
import com.example.ui.viewmodel.BackupViewModel
import com.example.ui.viewmodel.ExploreViewModel
import com.example.ui.viewmodel.HomeViewModel
import com.example.ui.viewmodel.ItemDetailsViewModel
import com.example.ui.viewmodel.LibraryViewModel
import com.example.ui.viewmodel.LibrixViewModelFactory
import com.example.ui.viewmodel.SearchViewModel
import com.example.ui.viewmodel.SettingsViewModel
import com.example.ui.viewmodel.WaybackViewModel

enum class BottomNavTab(
  val route: String,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector
) {
  HOME("home", "Home", Icons.Filled.Home, Icons.Outlined.Home),
  EXPLORE("explore", "Explore", Icons.Filled.Explore, Icons.Outlined.Explore),
  WAYBACK("wayback", "Wayback", Icons.Filled.History, Icons.Outlined.History),
  LIBRARY("library", "Library", Icons.Filled.Bookmarks, Icons.Outlined.Bookmarks)
}

object LibrixRoutes {
  const val SEARCH = "search"
  const val DETAILS = "details/{identifier}"
  const val DOWNLOADS = "downloads"
  const val PDF_READER = "pdf_reader?id={id}&title={title}&file={file}&local={local}&thumb={thumb}"
  const val EPUB_READER = "epub_reader?id={id}&title={title}&file={file}&local={local}&thumb={thumb}"
  const val AUDIO_PLAYER = "audio_player"
  const val VIDEO_PLAYER = "video_player?id={id}&title={title}&creator={creator}&file={file}&local={local}&thumb={thumb}&subs={subs}"
  const val WAYBACK_WEB = "wayback_web?url={url}&title={title}"
  const val COLLECTION_DETAIL = "collection/{collectionId}"
  const val ACCOUNT = "account"
  const val BACKUP = "backup"
  const val SETTINGS = "settings"
  const val UPLOAD = "upload"

  fun details(identifier: String) = "details/${Uri.encode(identifier)}"
  fun pdfReader(id: String, title: String, file: String, local: String?, thumb: String) =
    "pdf_reader?id=${Uri.encode(id)}&title=${Uri.encode(title)}&file=${Uri.encode(file)}&local=${Uri.encode(local.orEmpty())}&thumb=${Uri.encode(thumb)}"
  fun epubReader(id: String, title: String, file: String, local: String?, thumb: String) =
    "epub_reader?id=${Uri.encode(id)}&title=${Uri.encode(title)}&file=${Uri.encode(file)}&local=${Uri.encode(local.orEmpty())}&thumb=${Uri.encode(thumb)}"
  fun videoPlayer(id: String, title: String, creator: String, file: String, local: String?, thumb: String, subs: List<String>) =
    "video_player?id=${Uri.encode(id)}&title=${Uri.encode(title)}&creator=${Uri.encode(creator)}&file=${Uri.encode(file)}&local=${Uri.encode(local.orEmpty())}&thumb=${Uri.encode(thumb)}&subs=${Uri.encode(subs.joinToString("|"))}"
  fun waybackWeb(url: String, title: String) =
    "wayback_web?url=${Uri.encode(url)}&title=${Uri.encode(title)}"
  fun collection(id: Long) = "collection/$id"
}

@Composable
fun LibrixAppRoot(
  container: AppContainer,
  useNavigationRail: Boolean,
  incomingDeepLink: ArchiveDeepLink? = null,
  onDeepLinkConsumed: () -> Unit = {}
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val navController = rememberNavController()
  val factory = LibrixViewModelFactory(container)

  val settingsVm: SettingsViewModel = viewModel(factory = factory)
  val homeVm: HomeViewModel = viewModel(factory = factory)
  val exploreVm: ExploreViewModel = viewModel(factory = factory)
  val searchVm: SearchViewModel = viewModel(factory = factory)
  val waybackVm: WaybackViewModel = viewModel(factory = factory)
  val libraryVm: LibraryViewModel = viewModel(factory = factory)
  val accountVm: AccountViewModel = viewModel(factory = factory)
  val backupVm: BackupViewModel = viewModel(factory = factory)

  val preferences by settingsVm.preferences.collectAsStateWithLifecycle()
  val favoriteIds by homeVm.favoriteIds.collectAsStateWithLifecycle()
  val account by accountVm.account.collectAsStateWithLifecycle()
  val playbackState by container.mediaController.state.collectAsStateWithLifecycle()

  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = navBackStackEntry?.destination?.route
  val topLevelRoutes = remember { BottomNavTab.entries.map { it.route }.toSet() }
  val miniPlayerHiddenRoutes = remember {
    setOf(
      LibrixRoutes.AUDIO_PLAYER,
      LibrixRoutes.VIDEO_PLAYER,
      LibrixRoutes.ACCOUNT,
      LibrixRoutes.SETTINGS,
      LibrixRoutes.BACKUP,
      LibrixRoutes.UPLOAD,
      LibrixRoutes.PDF_READER,
      LibrixRoutes.EPUB_READER
    )
  }
  val showBottomNav = currentRoute in topLevelRoutes
  val showFloatingNav = !useNavigationRail && showBottomNav
  val showMiniPlayer = playbackState.hasActiveMedia && currentRoute !in miniPlayerHiddenRoutes
  val overlayVisible = showFloatingNav || showMiniPlayer

  val density = LocalDensity.current
  val navBarInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
  var bottomNavHeightPx by remember { mutableIntStateOf(0) }
  var miniPlayerHeightPx by remember { mutableIntStateOf(0) }

  val bottomOverlayMargin = 10.dp
  val overlayStackGap = 8.dp
  val measuredBottomNavHeight = when {
    !showFloatingNav -> 0.dp
    bottomNavHeightPx > 0 -> with(density) { bottomNavHeightPx.toDp() }
    preferences.showNavLabels -> 64.dp
    else -> 56.dp
  }
  val measuredMiniPlayerHeight = when {
    !showMiniPlayer -> 0.dp
    miniPlayerHeightPx > 0 -> with(density) { miniPlayerHeightPx.toDp() }
    else -> 68.dp
  }
  val overlayStackHeight = when {
    showFloatingNav && showMiniPlayer -> measuredBottomNavHeight + overlayStackGap + measuredMiniPlayerHeight + bottomOverlayMargin
    showFloatingNav -> measuredBottomNavHeight + bottomOverlayMargin
    showMiniPlayer -> measuredMiniPlayerHeight + bottomOverlayMargin
    else -> 0.dp
  }
  val effectiveOverlayHeight = navBarInset + overlayStackHeight
  // Full clearance for edge-to-edge screens (contentWindowInsets = WindowInsets(0, 0, 0, 0))
  val bottomContentPadding = if (overlayVisible) effectiveOverlayHeight + 16.dp else navBarInset + 24.dp
  // Incremental clearance for sub-screens whose Scaffold already consumes navigationBars insets
  val subScreenBottomPadding = if (overlayVisible) overlayStackHeight + 16.dp else 16.dp
  // FAB clearance for LibraryScreen (Scaffold already adds 16.dp default FAB bottom margin)
  val fabBottomPadding = if (overlayVisible) effectiveOverlayHeight else navBarInset

  LaunchedEffect(incomingDeepLink) {
    val link = incomingDeepLink ?: return@LaunchedEffect
    when (link) {
      is ArchiveDeepLink.ItemDetails -> {
        navController.navigate(LibrixRoutes.details(link.identifier)) {
          launchSingleTop = true
        }
      }
      is ArchiveDeepLink.SearchQuery -> {
        if (link.query.isNotBlank()) {
          searchVm.executeSearch(link.query)
        }
        navController.navigate(LibrixRoutes.SEARCH) {
          launchSingleTop = true
        }
      }
      is ArchiveDeepLink.WaybackUrl -> {
        navController.navigate(LibrixRoutes.waybackWeb(link.archivedUrl, link.title)) {
          launchSingleTop = true
        }
      }
    }
    onDeepLinkConsumed()
  }
  val floatingNavItems = remember {
    BottomNavTab.entries.map {
      FloatingNavItem(it.route, it.label, it.selectedIcon, it.unselectedIcon)
    }
  }
  var previewDownloadTask by remember { mutableStateOf<DownloadTaskEntity?>(null) }

  fun shareItem(title: String, url: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_SUBJECT, title)
      putExtra(Intent.EXTRA_TEXT, "$title\n$url")
    }
    context.startActivity(Intent.createChooser(intent, "Share via"))
  }

  fun openExternalUrl(url: String) {
    runCatching {
      context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
  }

  fun openDownloadedTask(task: DownloadTaskEntity) {
    val lower = task.fileName.lowercase()
    val localFile = java.io.File(task.localFilePath)
    val validLocal = localFile.takeIf { it.exists() }
    when {
      lower.endsWith(".pdf") -> navController.navigate(
        LibrixRoutes.pdfReader(task.identifier, task.itemTitle, task.fileName, validLocal?.absolutePath, task.thumbnailUrl)
      )
      lower.endsWith(".epub") -> navController.navigate(
        LibrixRoutes.epubReader(task.identifier, task.itemTitle, task.fileName, validLocal?.absolutePath, task.thumbnailUrl)
      )
      lower.endsWith(".mp3") || lower.endsWith(".ogg") || lower.endsWith(".flac") ||
        lower.endsWith(".m4a") || lower.endsWith(".wav") || lower.endsWith(".opus") -> {
        val fileObj = com.example.domain.model.ArchiveFile(
          name = task.fileName,
          format = task.format,
          sizeBytes = task.totalBytes,
          source = "local",
          title = task.fileName.substringAfterLast('/'),
          track = null,
          lengthSeconds = null,
          md5 = null
        )
        container.mediaController.playArchiveAudio(
          identifier = task.identifier,
          itemTitle = task.itemTitle,
          creator = "Offline Library",
          thumbnailUrl = task.thumbnailUrl,
          audioFiles = listOf(fileObj),
          startFileName = task.fileName,
          localFilesMap = if (validLocal != null) mapOf(task.fileName to validLocal) else emptyMap()
        )
        navController.navigate(LibrixRoutes.AUDIO_PLAYER)
      }
      com.example.core.FormatUtils.isVideoFileName(task.fileName) -> {
        navController.navigate(
          LibrixRoutes.videoPlayer(
            id = task.identifier,
            title = task.itemTitle,
            creator = "Offline Library",
            file = task.fileName,
            local = validLocal?.absolutePath,
            thumb = task.thumbnailUrl,
            subs = emptyList()
          )
        )
      }
      lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") ||
        lower.endsWith(".gif") || lower.endsWith(".webp") || lower.endsWith(".bmp") -> {
        previewDownloadTask = task
      }
      else -> libraryVm.openDownloadExternally(task)
    }
  }

  fun navigateTab(tab: BottomNavTab) {
    navController.navigate(tab.route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  Row(modifier = Modifier.fillMaxSize()) {
    if (useNavigationRail && showBottomNav) {
      NavigationRail {
        BottomNavTab.entries.forEach { tab ->
          val selected = navBackStackEntry?.destination?.hierarchy?.any { it.route == tab.route } == true
          NavigationRailItem(
            selected = selected,
            onClick = { navigateTab(tab) },
            icon = { Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, contentDescription = tab.label) },
            label = { Text(tab.label) },
            modifier = Modifier.testTag("nav_${tab.route}")
          )
        }
      }
    }

    Scaffold(
      modifier = Modifier.weight(1f),
      contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
      ) {
        NavHost(
          navController = navController,
          startDestination = BottomNavTab.HOME.route,
          enterTransition = { fadeIn(tween(240, easing = FastOutSlowInEasing)) + slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { it / 14 } },
          exitTransition = { fadeOut(tween(180)) },
          popEnterTransition = { fadeIn(tween(220, easing = FastOutSlowInEasing)) + slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { -it / 18 } },
          popExitTransition = { fadeOut(tween(200)) + slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 14 } }
        ) {
          composable(BottomNavTab.HOME.route) {
            HomeScreen(
              viewModel = homeVm,
              preferences = preferences,
              isSignedIn = account.isSignedIn,
              onOpenSearch = {
                navController.navigate(LibrixRoutes.SEARCH) {
                  launchSingleTop = true
                }
              },
              onOpenAccount = { navController.navigate(LibrixRoutes.ACCOUNT) },
              onOpenItem = { id -> navController.navigate(LibrixRoutes.details(id)) },
              onOpenCollectionBrowse = { colId, title ->
                exploreVm.openCollection(colId, title)
                navigateTab(BottomNavTab.EXPLORE)
              },
              onOpenViewAll = { title, query ->
                exploreVm.openCustomQuery(title, "Browse Internet Archive", query)
                navigateTab(BottomNavTab.EXPLORE)
              },
              onShareItem = { item -> shareItem(item.title, FormatUtils.detailsUrlFor(item.identifier)) },
              onOpenOnWeb = { item -> openExternalUrl(FormatUtils.detailsUrlFor(item.identifier)) },
              onOpenInAnotherApp = { item ->
                val url = FormatUtils.detailsUrlFor(item.identifier)
                val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                runCatching {
                  context.startActivity(
                    android.content.Intent.createChooser(intent, "Open with…")
                      .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                  )
                }
              },
              bottomContentPadding = bottomContentPadding
            )
          }

          composable(BottomNavTab.EXPLORE.route) {
            ExploreScreen(
              viewModel = exploreVm,
              preferences = preferences,
              favoriteIds = favoriteIds,
              onOpenItem = { id -> navController.navigate(LibrixRoutes.details(id)) },
              onOpenCollectionBrowse = { colId, title ->
                exploreVm.openCollection(colId, title)
              },
              onToggleFavorite = { item -> homeVm.toggleFavorite(item) },
              onShareItem = { item -> shareItem(item.title, FormatUtils.detailsUrlFor(item.identifier)) },
              onOpenOnWeb = { item -> openExternalUrl(FormatUtils.detailsUrlFor(item.identifier)) },
              onSetViewMode = { mode -> homeVm.setViewMode(mode) },
              bottomContentPadding = bottomContentPadding
            )
          }

          composable(LibrixRoutes.SEARCH) {
            SearchScreen(
              viewModel = searchVm,
              preferences = preferences,
              favoriteIds = favoriteIds,
              onBack = { navController.popBackStack() },
              onOpenItem = { id -> navController.navigate(LibrixRoutes.details(id)) },
              onToggleFavorite = { item -> homeVm.toggleFavorite(item) },
              onShareItem = { item -> shareItem(item.title, FormatUtils.detailsUrlFor(item.identifier)) },
              onOpenOnWeb = { item -> openExternalUrl(FormatUtils.detailsUrlFor(item.identifier)) },
              bottomContentPadding = subScreenBottomPadding
            )
          }

          composable(BottomNavTab.WAYBACK.route) {
            WaybackScreen(
              viewModel = waybackVm,
              onOpenArchivedUrl = { url, title ->
                navController.navigate(LibrixRoutes.waybackWeb(url, title))
              },
              bottomContentPadding = bottomContentPadding
            )
          }

          composable(BottomNavTab.LIBRARY.route) {
            LibraryScreen(
              viewModel = libraryVm,
              isSignedIn = account.isSignedIn,
              onOpenItem = { id -> navController.navigate(LibrixRoutes.details(id)) },
              onOpenCollection = { colId -> navController.navigate(LibrixRoutes.collection(colId)) },
              onOpenDownloads = { navController.navigate(LibrixRoutes.DOWNLOADS) },
              onOpenUpload = { navController.navigate(LibrixRoutes.UPLOAD) },
              onOpenAccount = { navController.navigate(LibrixRoutes.ACCOUNT) },
              onOpenSettings = { navController.navigate(LibrixRoutes.SETTINGS) },
              onOpenDownloadedTask = { task -> openDownloadedTask(task) },
              onResumeReading = { id, title, file, format, thumb ->
                if (format.equals("EPUB", ignoreCase = true) || file.endsWith(".epub", true)) {
                  navController.navigate(LibrixRoutes.epubReader(id, title, file, null, thumb))
                } else {
                  navController.navigate(LibrixRoutes.pdfReader(id, title, file, null, thumb))
                }
              },
              bottomContentPadding = bottomContentPadding,
              fabBottomPadding = fabBottomPadding
            )
          }

          composable(
            route = LibrixRoutes.DETAILS,
            arguments = listOf(navArgument("identifier") { type = NavType.StringType })
          ) { entry ->
            val identifier = entry.arguments?.getString("identifier").orEmpty()
            val detailsVm: ItemDetailsViewModel = viewModel(
              key = "details_$identifier",
              factory = LibrixViewModelFactory(container, identifierArg = identifier)
            )
            ItemDetailsScreen(
              viewModel = detailsVm,
              onBack = { navController.popBackStack() },
              onOpenPdf = { id, title, file, local, thumb ->
                navController.navigate(LibrixRoutes.pdfReader(id, title, file, local, thumb))
              },
              onOpenEpub = { id, title, file, local, thumb ->
                navController.navigate(LibrixRoutes.epubReader(id, title, file, local, thumb))
              },
              onPlayAudio = { meta, startFile, localMap ->
                val audioList = meta.files.filter { it.isAudio }
                container.mediaController.playArchiveAudio(
                  identifier = meta.identifier,
                  itemTitle = meta.title,
                  creator = meta.creator,
                  thumbnailUrl = meta.thumbnailUrl,
                  audioFiles = audioList,
                  startFileName = startFile.name,
                  localFilesMap = localMap
                )
                navController.navigate(LibrixRoutes.AUDIO_PLAYER)
              },
              onWatchVideo = { meta, videoFile, subs, localFile ->
                navController.navigate(
                  LibrixRoutes.videoPlayer(
                    id = meta.identifier,
                    title = meta.title,
                    creator = meta.creator,
                    file = videoFile.name,
                    local = localFile?.absolutePath,
                    thumb = meta.thumbnailUrl,
                    subs = subs.map { it.name }
                  )
                )
              },
              onShare = { title, url -> shareItem(title, url) },
              onOpenOnWeb = { url -> openExternalUrl(url) },
              onOpenDownloads = { navController.navigate(LibrixRoutes.DOWNLOADS) },
              bottomContentPadding = subScreenBottomPadding
            )
          }

          composable(LibrixRoutes.DOWNLOADS) {
            DownloadManagerScreen(
              viewModel = libraryVm,
              onBack = { navController.popBackStack() },
              onOpenDownloadedTask = { task -> openDownloadedTask(task) },
              bottomContentPadding = subScreenBottomPadding
            )
          }

          composable(
            route = LibrixRoutes.PDF_READER,
            arguments = listOf(
              navArgument("id") { type = NavType.StringType },
              navArgument("title") { type = NavType.StringType },
              navArgument("file") { type = NavType.StringType },
              navArgument("local") { type = NavType.StringType; defaultValue = "" },
              navArgument("thumb") { type = NavType.StringType; defaultValue = "" }
            )
          ) { entry ->
            val args = entry.arguments
            val id = args?.getString("id").orEmpty()
            val file = args?.getString("file").orEmpty()
            if (args == null || id.isBlank() || file.isBlank()) {
              LaunchedEffect(entry.id) { navController.popBackStack() }
              return@composable
            }
            PdfReaderScreen(
              identifier = id,
              itemTitle = args.getString("title").orEmpty(),
              fileName = file,
              localFilePath = args.getString("local")?.takeIf { it.isNotBlank() },
              thumbnailUrl = args.getString("thumb").orEmpty(),
              libraryRepository = container.libraryRepository,
              settingsDataStore = container.settingsDataStore,
              keepScreenAwake = preferences.keepScreenAwakeInReader,
              onBack = { navController.popBackStack() }
            )
          }

          composable(
            route = LibrixRoutes.EPUB_READER,
            arguments = listOf(
              navArgument("id") { type = NavType.StringType },
              navArgument("title") { type = NavType.StringType },
              navArgument("file") { type = NavType.StringType },
              navArgument("local") { type = NavType.StringType; defaultValue = "" },
              navArgument("thumb") { type = NavType.StringType; defaultValue = "" }
            )
          ) { entry ->
            val args = entry.arguments
            val id = args?.getString("id").orEmpty()
            val file = args?.getString("file").orEmpty()
            if (args == null || id.isBlank() || file.isBlank()) {
              LaunchedEffect(entry.id) { navController.popBackStack() }
              return@composable
            }
            EpubReaderScreen(
              identifier = id,
              itemTitle = args.getString("title").orEmpty(),
              fileName = file,
              localFilePath = args.getString("local")?.takeIf { it.isNotBlank() },
              thumbnailUrl = args.getString("thumb").orEmpty(),
              preferences = preferences,
              settingsDataStore = container.settingsDataStore,
              libraryRepository = container.libraryRepository,
              onBack = { navController.popBackStack() }
            )
          }

          composable(
            route = LibrixRoutes.AUDIO_PLAYER,
            enterTransition = {
              slideInVertically(
                animationSpec = tween(320, easing = FastOutSlowInEasing),
                initialOffsetY = { it }
              ) + fadeIn(tween(200))
            },
            exitTransition = {
              slideOutVertically(
                animationSpec = tween(280, easing = FastOutSlowInEasing),
                targetOffsetY = { it }
              ) + fadeOut(tween(200))
            },
            popEnterTransition = {
              slideInVertically(
                animationSpec = tween(300, easing = FastOutSlowInEasing),
                initialOffsetY = { it }
              )
            },
            popExitTransition = {
              slideOutVertically(
                animationSpec = tween(320, easing = FastOutSlowInEasing),
                targetOffsetY = { it }
              ) + fadeOut(tween(220))
            }
          ) {
            AudioPlayerScreen(
              mediaController = container.mediaController,
              libraryRepository = container.libraryRepository,
              downloadManager = container.downloadManager,
              settingsDataStore = container.settingsDataStore,
              holdSpeedBoost = preferences.holdSpeedBoost,
              dynamicArtworkColors = preferences.dynamicArtworkColors,
              audioSkipSeconds = preferences.audioSkipSeconds,
              swipeArtworkToSkip = preferences.audioSwipeArtworkToSkip,
              defaultSleepTimerMinutes = preferences.defaultSleepTimerMinutes,
              onBack = { navController.popBackStack() }
            )
          }

          composable(
            route = LibrixRoutes.VIDEO_PLAYER,
            arguments = listOf(
              navArgument("id") { type = NavType.StringType },
              navArgument("title") { type = NavType.StringType },
              navArgument("creator") { type = NavType.StringType; defaultValue = "" },
              navArgument("file") { type = NavType.StringType },
              navArgument("local") { type = NavType.StringType; defaultValue = "" },
              navArgument("thumb") { type = NavType.StringType; defaultValue = "" },
              navArgument("subs") { type = NavType.StringType; defaultValue = "" }
            )
          ) { entry ->
            val args = entry.arguments
            val id = args?.getString("id").orEmpty()
            val file = args?.getString("file").orEmpty()
            if (args == null || id.isBlank() || file.isBlank()) {
              LaunchedEffect(entry.id) { navController.popBackStack() }
              return@composable
            }
            val subs = args.getString("subs").orEmpty().split("|").filter { it.isNotBlank() }
            VideoPlayerScreen(
              identifier = id,
              itemTitle = args.getString("title").orEmpty(),
              creator = args.getString("creator").orEmpty(),
              fileName = file,
              localFilePath = args.getString("local")?.takeIf { it.isNotBlank() },
              thumbnailUrl = args.getString("thumb").orEmpty(),
              subtitleFileNames = subs,
              defaultSpeed = preferences.defaultPlaybackSpeed,
              holdSpeedBoost = preferences.holdSpeedBoost,
              autoResume = preferences.autoResumeMedia,
              videoSeekSkipSeconds = preferences.videoSeekSkipSeconds,
              defaultAspectMode = preferences.videoDefaultAspectMode,
              autoRotateLandscape = preferences.videoAutoRotateLandscape,
              swipeBrightnessVolume = preferences.videoSwipeBrightnessVolume,
              horizontalSwipeSeek = preferences.videoHorizontalSwipeSeek,
              pinchToZoom = preferences.videoPinchToZoom,
              swipeDownToClose = preferences.videoSwipeDownToClose,
              autoEnableSubtitles = preferences.videoAutoEnableSubtitles,
              rememberLastBrightness = preferences.videoRememberLastBrightness,
              lastBrightness = preferences.videoLastBrightness,
              keepScreenAwake = preferences.videoKeepScreenAwake,
              libraryRepository = container.libraryRepository,
              onHoldSpeedBoostChange = { boost ->
                scope.launch { container.settingsDataStore.setHoldSpeedBoost(boost) }
              },
              onBrightnessChanged = { brightness ->
                scope.launch { container.settingsDataStore.setVideoLastBrightness(brightness) }
              },
              onPauseBackgroundAudio = { container.mediaController.pause() },
              onBack = { navController.popBackStack() }
            )
          }

          composable(
            route = LibrixRoutes.WAYBACK_WEB,
            arguments = listOf(
              navArgument("url") { type = NavType.StringType },
              navArgument("title") { type = NavType.StringType }
            )
          ) { entry ->
            val args = entry.arguments
            val url = args?.getString("url").orEmpty()
            if (args == null || url.isBlank()) {
              LaunchedEffect(entry.id) { navController.popBackStack() }
              return@composable
            }
            WaybackWebViewScreen(
              archivedUrl = url,
              title = args.getString("title").orEmpty(),
              onBack = { navController.popBackStack() }
            )
          }

          composable(
            route = LibrixRoutes.COLLECTION_DETAIL,
            arguments = listOf(navArgument("collectionId") { type = NavType.LongType })
          ) { entry ->
            val colId = entry.arguments?.getLong("collectionId") ?: 0L
            CollectionDetailScreen(
              collectionId = colId,
              viewModel = libraryVm,
              onBack = { navController.popBackStack() },
              onOpenItem = { id -> navController.navigate(LibrixRoutes.details(id)) },
              onOpenSavedFile = { savedFile, localFile ->
                val archiveFile = com.example.domain.model.ArchiveFile(
                  name = savedFile.fileName,
                  format = savedFile.format,
                  sizeBytes = savedFile.sizeBytes,
                  source = "collection",
                  title = savedFile.displayTitle,
                  track = null,
                  lengthSeconds = savedFile.lengthSeconds,
                  md5 = null
                )
                when {
                  archiveFile.isPdf -> navController.navigate(
                    LibrixRoutes.pdfReader(savedFile.identifier, savedFile.itemTitle, savedFile.fileName, localFile?.absolutePath, savedFile.thumbnailUrl)
                  )
                  archiveFile.isEpub -> navController.navigate(
                    LibrixRoutes.epubReader(savedFile.identifier, savedFile.itemTitle, savedFile.fileName, localFile?.absolutePath, savedFile.thumbnailUrl)
                  )
                  archiveFile.isAudio -> {
                    container.mediaController.playArchiveAudio(
                      identifier = savedFile.identifier,
                      itemTitle = savedFile.itemTitle,
                      creator = savedFile.itemTitle,
                      thumbnailUrl = savedFile.thumbnailUrl,
                      audioFiles = listOf(archiveFile),
                      startFileName = savedFile.fileName,
                      localFilesMap = if (localFile != null) mapOf(savedFile.fileName to localFile) else emptyMap()
                    )
                    navController.navigate(LibrixRoutes.AUDIO_PLAYER)
                  }
                  archiveFile.isVideo -> navController.navigate(
                    LibrixRoutes.videoPlayer(
                      id = savedFile.identifier,
                      title = savedFile.itemTitle,
                      creator = savedFile.itemTitle,
                      file = savedFile.fileName,
                      local = localFile?.absolutePath,
                      thumb = savedFile.thumbnailUrl,
                      subs = emptyList()
                    )
                  )
                  archiveFile.isImage -> {
                    previewDownloadTask = DownloadTaskEntity(
                      id = "col_${savedFile.identifier}_${savedFile.fileName}",
                      identifier = savedFile.identifier,
                      itemTitle = savedFile.itemTitle,
                      fileName = savedFile.fileName,
                      format = savedFile.format,
                      downloadUrl = FormatUtils.downloadUrlFor(savedFile.identifier, savedFile.fileName),
                      localFilePath = localFile?.absolutePath.orEmpty(),
                      thumbnailUrl = savedFile.thumbnailUrl,
                      totalBytes = savedFile.sizeBytes,
                      state = if (localFile != null) com.example.domain.model.DownloadState.COMPLETED.id else ""
                    )
                  }
                  else -> navController.navigate(LibrixRoutes.details(savedFile.identifier))
                }
              },
              onShareFile = { title, url -> shareItem(title, url) },
              bottomContentPadding = subScreenBottomPadding
            )
          }

          composable(LibrixRoutes.ACCOUNT) {
            AccountScreen(
              viewModel = accountVm,
              preferences = preferences,
              onBack = { navController.popBackStack() },
              onOpenItem = { id -> navController.navigate(LibrixRoutes.details(id)) },
              onOpenBrowserUrl = { url -> openExternalUrl(url) },
              onOpenCollection = { colId -> navController.navigate(LibrixRoutes.collection(colId)) },
              onOpenUpload = { navController.navigate(LibrixRoutes.UPLOAD) },
              onOpenWayback = { navigateTab(BottomNavTab.WAYBACK) },
              onRunSearch = { query, mediaTypeId ->
                val mediaType = MediaTypeFilter.fromId(mediaTypeId)
                searchVm.updateFilter({ it.copy(mediaType = mediaType) })
                searchVm.executeSearch(query)
                navController.navigate(LibrixRoutes.SEARCH)
              }
            )
          }

          composable(LibrixRoutes.UPLOAD) {
            UploadItemScreen(
              authManager = container.authManager,
              onBack = { navController.popBackStack() },
              onOpenAccount = { navController.navigate(LibrixRoutes.ACCOUNT) },
              onOpenBrowserUrl = { url -> openExternalUrl(url) },
              onOpenUploadedItem = { id ->
                navController.navigate(LibrixRoutes.details(id)) {
                  popUpTo(LibrixRoutes.UPLOAD) { inclusive = true }
                }
              }
            )
          }

          composable(LibrixRoutes.BACKUP) {
            BackupRestoreScreen(
              viewModel = backupVm,
              onBack = { navController.popBackStack() }
            )
          }

          composable(LibrixRoutes.SETTINGS) {
            SettingsScreen(
              viewModel = settingsVm,
              onBack = { navController.popBackStack() },
              onOpenDownloads = { navController.navigate(LibrixRoutes.DOWNLOADS) },
              onOpenBackup = { navController.navigate(LibrixRoutes.BACKUP) },
              onOpenAccount = { navController.navigate(LibrixRoutes.ACCOUNT) },
              onOpenExternalUrl = { url -> openExternalUrl(url) }
            )
          }
        }

        // Floating Mini Audio Player + Floating Pill Bottom Navigation overlay
        if (overlayVisible) {
          Column(
            verticalArrangement = Arrangement.spacedBy(overlayStackGap),
            modifier = Modifier
              .align(Alignment.BottomCenter)
              .fillMaxWidth()
              .navigationBarsPadding()
              .padding(start = 14.dp, end = 14.dp, bottom = bottomOverlayMargin)
          ) {
            AnimatedVisibility(
              visible = showMiniPlayer,
              enter = slideInVertically(tween(220)) { it / 2 } + fadeIn(tween(180)),
              exit = slideOutVertically(tween(180)) { it / 2 } + fadeOut(tween(150))
            ) {
              MiniAudioPlayerBar(
                playbackState = playbackState,
                onOpenFullPlayer = { navController.navigate(LibrixRoutes.AUDIO_PLAYER) },
                onTogglePlayPause = { container.mediaController.togglePlayPause() },
                onSkipNext = { container.mediaController.skipNext() },
                onDismiss = { container.mediaController.stopAndClear() },
                modifier = Modifier.onSizeChanged { miniPlayerHeightPx = it.height }
              )
            }
            AnimatedVisibility(
              visible = showFloatingNav,
              enter = slideInVertically(tween(220)) { it / 2 } + fadeIn(tween(180)),
              exit = slideOutVertically(tween(180)) { it / 2 } + fadeOut(tween(150))
            ) {
              FloatingBottomNavBar(
                items = floatingNavItems,
                selectedRoute = currentRoute,
                showLabels = preferences.showNavLabels,
                onSelect = { item ->
                  BottomNavTab.entries.firstOrNull { it.route == item.route }?.let { navigateTab(it) }
                },
                modifier = Modifier.onSizeChanged { bottomNavHeightPx = it.height }
              )
            }
          }
        }
      }
    }

    previewDownloadTask?.let { task ->
      val f = java.io.File(task.localFilePath)
      val model: Any = if (f.exists()) f else task.downloadUrl
      ImagePreviewDialog(
        title = task.fileName.substringAfterLast('/'),
        subtitle = task.itemTitle,
        imageModel = model,
        onDismiss = { previewDownloadTask = null },
        onShare = { shareItem(task.fileName.substringAfterLast('/'), task.downloadUrl) }
      )
    }
  }
}
