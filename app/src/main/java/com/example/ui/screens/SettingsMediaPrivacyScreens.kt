package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.model.AppPreferences
import com.example.domain.model.ReadingFontFamily
import com.example.domain.model.SearchFieldScope
import com.example.domain.model.VideoAspectMode
import com.example.domain.model.ViewMode
import com.example.ui.viewmodel.SettingsViewModel
import java.util.Locale
import kotlin.math.abs

@Composable
internal fun VideoPlayerSettingsContent(
  prefs: AppPreferences,
  viewModel: SettingsViewModel
) {
  val skipOptions = listOf(5, 10, 15, 30)
  val boostOptions = listOf(1.5f, 2.0f, 2.5f, 3.0f)

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    item {
      SettingsSectionCard(title = "Playback Defaults") {
        Text("Default Seek Skip Duration: ${prefs.videoSeekSkipSeconds}s", style = MaterialTheme.typography.labelLarge)
        Text(
          text = "Used by double-tap seek and center rewind/forward buttons",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(skipOptions, key = { it }, contentType = { "video_skip_chip" }) { sec ->
            FilterChip(
              selected = prefs.videoSeekSkipSeconds == sec,
              onClick = { viewModel.setVideoSeekSkipSeconds(sec) },
              shape = CircleShape,
              label = { Text("${sec}s", maxLines = 1, softWrap = false) },
              modifier = Modifier.testTag("video_skip_chip_$sec")
            )
          }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        Text("Default Aspect Ratio", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(VideoAspectMode.entries, key = { it.id }, contentType = { "video_aspect_chip" }) { mode ->
            FilterChip(
              selected = prefs.videoDefaultAspectMode == mode,
              onClick = { viewModel.setVideoDefaultAspectMode(mode) },
              shape = CircleShape,
              label = { Text(mode.label, maxLines = 1, softWrap = false) },
              modifier = Modifier.testTag("video_aspect_chip_${mode.id}")
            )
          }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        Text(
          text = "Long-Press Speed Boost: ${String.format(Locale.US, "%.1f", prefs.holdSpeedBoost)}×",
          style = MaterialTheme.typography.labelLarge
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(boostOptions, key = { it }, contentType = { "video_boost_chip" }) { speed ->
            FilterChip(
              selected = abs(prefs.holdSpeedBoost - speed) < 0.05f,
              onClick = { viewModel.setHoldSpeedBoost(speed) },
              shape = CircleShape,
              label = { Text("${String.format(Locale.US, "%.1f", speed)}×", maxLines = 1, softWrap = false) },
              modifier = Modifier.testTag("video_boost_chip_${String.format(Locale.US, "%.1f", speed)}")
            )
          }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        SettingSwitchRow(
          title = "Auto-Rotate to Landscape on Open",
          subtitle = "Start videos in sensor landscape orientation",
          checked = prefs.videoAutoRotateLandscape,
          onCheckedChange = { viewModel.setVideoAutoRotateLandscape(it) },
          switchTestTag = "video_auto_rotate_switch"
        )
        SettingSwitchRow(
          title = "Auto-Enable Subtitles",
          subtitle = "Turn captions on automatically when subtitle files exist",
          checked = prefs.videoAutoEnableSubtitles,
          onCheckedChange = { viewModel.setVideoAutoEnableSubtitles(it) },
          switchTestTag = "video_auto_subtitles_switch"
        )
      }
    }

    item {
      SettingsSectionCard(title = "Touch Gestures") {
        SettingSwitchRow(
          title = "Swipe Brightness & Volume",
          subtitle = "Vertical swipe on left/right side to adjust levels",
          checked = prefs.videoSwipeBrightnessVolume,
          onCheckedChange = { viewModel.setVideoSwipeBrightnessVolume(it) },
          switchTestTag = "video_swipe_bv_switch"
        )
        SettingSwitchRow(
          title = "Horizontal Swipe to Seek",
          subtitle = "Drag left or right anywhere on video to scrub time",
          checked = prefs.videoHorizontalSwipeSeek,
          onCheckedChange = { viewModel.setVideoHorizontalSwipeSeek(it) },
          switchTestTag = "video_swipe_seek_switch"
        )
        SettingSwitchRow(
          title = "Pinch-to-Zoom",
          subtitle = "Two-finger pinch to zoom and pan inside video frame",
          checked = prefs.videoPinchToZoom,
          onCheckedChange = { viewModel.setVideoPinchToZoom(it) },
          switchTestTag = "video_pinch_zoom_switch"
        )
        SettingSwitchRow(
          title = "Swipe Down to Close",
          subtitle = "Pull down from center/top in portrait mode to exit",
          checked = prefs.videoSwipeDownToClose,
          onCheckedChange = { viewModel.setVideoSwipeDownToClose(it) },
          switchTestTag = "video_swipe_close_switch"
        )
      }
    }

    item {
      SettingsSectionCard(title = "Display & Screen") {
        SettingSwitchRow(
          title = "Remember Last Brightness",
          subtitle = "Reuse your last video player brightness next time",
          checked = prefs.videoRememberLastBrightness,
          onCheckedChange = { viewModel.setVideoRememberLastBrightness(it) },
          switchTestTag = "video_remember_brightness_switch"
        )
        SettingSwitchRow(
          title = "Keep Screen Awake While Playing",
          subtitle = "Prevent display timeout during video playback",
          checked = prefs.videoKeepScreenAwake,
          onCheckedChange = { viewModel.setVideoKeepScreenAwake(it) },
          switchTestTag = "video_keep_awake_switch"
        )
      }
    }

    item { Spacer(Modifier.height(10.dp)) }
  }
}

@Composable
internal fun AudioPlayerSettingsContent(
  prefs: AppPreferences,
  viewModel: SettingsViewModel
) {
  val skipOptions = listOf(10, 15, 30)
  val sleepOptions = listOf(15, 30, 45, 60)

  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    item {
      SettingsSectionCard(title = "Playback & Timing") {
        Text(
          text = "Default Playback Speed: ${String.format(Locale.US, "%.2f", prefs.defaultPlaybackSpeed)}×",
          style = MaterialTheme.typography.labelLarge
        )
        Slider(
          value = prefs.defaultPlaybackSpeed.coerceIn(0.5f, 2.0f),
          onValueChange = { viewModel.setDefaultPlaybackSpeed(it) },
          valueRange = 0.5f..2.0f,
          modifier = Modifier.testTag("audio_default_speed_slider")
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        Text("Default Skip Duration: ${prefs.audioSkipSeconds}s", style = MaterialTheme.typography.labelLarge)
        Text(
          text = "Used by quick backward/forward buttons inside Audio Tools",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(skipOptions, key = { it }, contentType = { "audio_skip_chip" }) { sec ->
            FilterChip(
              selected = prefs.audioSkipSeconds == sec,
              onClick = { viewModel.setAudioSkipSeconds(sec) },
              shape = CircleShape,
              label = { Text("${sec}s", maxLines = 1, softWrap = false) },
              modifier = Modifier.testTag("audio_skip_chip_$sec")
            )
          }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        SettingSwitchRow(
          title = "Skip Silence by Default",
          subtitle = "Automatically trim quiet pauses on new audio sessions",
          checked = prefs.audioSkipSilenceDefault,
          onCheckedChange = { viewModel.setAudioSkipSilenceDefault(it) },
          switchTestTag = "audio_skip_silence_default_switch"
        )
        SettingSwitchRow(
          title = "Auto Resume Media",
          subtitle = "Continue audio and video from saved playback position",
          checked = prefs.autoResumeMedia,
          onCheckedChange = { viewModel.setAutoResumeMedia(it) },
          switchTestTag = "audio_auto_resume_switch"
        )
      }
    }

    item {
      SettingsSectionCard(title = "Artwork & Sleep Timer") {
        SettingSwitchRow(
          title = "Dynamic Artwork Colors",
          subtitle = "Match player accent & gradient to album artwork",
          checked = prefs.dynamicArtworkColors,
          onCheckedChange = { viewModel.setDynamicArtworkColors(it) },
          switchTestTag = "dynamic_artwork_colors_switch"
        )
        SettingSwitchRow(
          title = "Swipe Artwork to Skip Track",
          subtitle = "Swipe left or right on cover art to switch tracks",
          checked = prefs.audioSwipeArtworkToSkip,
          onCheckedChange = { viewModel.setAudioSwipeArtworkToSkip(it) },
          switchTestTag = "audio_swipe_artwork_switch"
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        Text("Default Sleep Timer: ${prefs.defaultSleepTimerMinutes} min", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(sleepOptions, key = { it }, contentType = { "sleep_timer_chip" }) { min ->
            FilterChip(
              selected = prefs.defaultSleepTimerMinutes == min,
              onClick = { viewModel.setDefaultSleepTimer(min) },
              shape = CircleShape,
              label = { Text("${min}m", maxLines = 1, softWrap = false) },
              modifier = Modifier.testTag("audio_sleep_default_chip_$min")
            )
          }
        }
      }
    }

    item { Spacer(Modifier.height(10.dp)) }
  }
}

@Composable
internal fun ReaderTypographySettingsContent(
  prefs: AppPreferences,
  viewModel: SettingsViewModel
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    item {
      SettingsSectionCard(title = "Typography & Reading") {
        Text(
          text = "Interface Text Scale: ${String.format(Locale.US, "%.2f", prefs.uiTextScale)}×",
          style = MaterialTheme.typography.labelLarge
        )
        Slider(
          value = prefs.uiTextScale,
          onValueChange = { viewModel.setUiTextScale(it) },
          valueRange = 0.85f..1.25f
        )
        Text("Reader Font Size: ${prefs.readerFontSizeSp} sp", style = MaterialTheme.typography.labelLarge)
        Slider(
          value = prefs.readerFontSizeSp.toFloat(),
          onValueChange = { viewModel.setReaderFontSize(it.toInt()) },
          valueRange = 13f..30f
        )
        Text("Reading Font", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(ReadingFontFamily.entries, key = { it.id }, contentType = { "font_family_chip" }) { ff ->
            FilterChip(
              selected = prefs.readerFontFamily == ff,
              onClick = { viewModel.setReaderFontFamily(ff) },
              shape = CircleShape,
              label = { Text(ff.label, maxLines = 1, softWrap = false) }
            )
          }
        }
        Text(
          text = "Reader Line Spacing: ${String.format(Locale.US, "%.2f", prefs.readerLineSpacing)}×",
          style = MaterialTheme.typography.labelLarge
        )
        Slider(
          value = prefs.readerLineSpacing,
          onValueChange = { viewModel.setReaderLineSpacing(it) },
          valueRange = 1.2f..2.1f
        )
      }
    }

    item { Spacer(Modifier.height(10.dp)) }
  }
}

@Composable
internal fun SearchPrivacySettingsContent(
  prefs: AppPreferences,
  viewModel: SettingsViewModel
) {
  LazyColumn(
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp)
  ) {
    item {
      SettingsSectionCard(title = "Search Defaults") {
        Text("Default Search View Mode", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          ViewMode.displayEntries.forEach { mode ->
            val selected = if (mode == ViewMode.GRID) prefs.searchViewMode.isGrid else !prefs.searchViewMode.isGrid
            FilterChip(
              selected = selected,
              onClick = { viewModel.setSearchViewMode(mode) },
              shape = CircleShape,
              label = { Text(mode.label, maxLines = 1, softWrap = false) },
              modifier = Modifier.testTag("search_default_view_${mode.id}")
            )
          }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        Text("Default Search Scope", style = MaterialTheme.typography.labelLarge)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(SearchFieldScope.entries, key = { it.id }, contentType = { "search_scope_chip" }) { scope ->
            FilterChip(
              selected = prefs.searchDefaultScope == scope,
              onClick = { viewModel.setSearchDefaultScope(scope) },
              shape = CircleShape,
              label = { Text(scope.label, maxLines = 1, softWrap = false) },
              modifier = Modifier.testTag("search_default_scope_${scope.id}")
            )
          }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        SettingSwitchRow(
          title = "Publicly Accessible Only by Default",
          subtitle = "Exclude restricted borrow-only items on new searches",
          checked = prefs.searchDefaultPublicOnly,
          onCheckedChange = { viewModel.setSearchDefaultPublicOnly(it) },
          switchTestTag = "search_default_public_switch"
        )
      }
    }

    item {
      SettingsSectionCard(title = "History & Privacy") {
        SettingSwitchRow(
          title = "Save Search History",
          subtitle = "Record queries locally for quick recall",
          checked = prefs.saveSearchHistory,
          onCheckedChange = { viewModel.setSaveSearchHistory(it) },
          switchTestTag = "privacy_save_search_history_switch"
        )
        SettingSwitchRow(
          title = "Save Viewing History",
          subtitle = "Track opened Archive items in Recently Viewed",
          checked = prefs.saveViewingHistory,
          onCheckedChange = { viewModel.setSaveViewingHistory(it) },
          switchTestTag = "privacy_save_viewing_history_switch"
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          OutlinedButton(
            onClick = { viewModel.clearSearchHistory() },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
            modifier = Modifier
              .weight(1f)
              .testTag("privacy_clear_search_history_btn")
          ) {
            Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Clear Searches", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          OutlinedButton(
            onClick = { viewModel.clearViewingHistory() },
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
            modifier = Modifier
              .weight(1f)
              .testTag("privacy_clear_viewing_history_btn")
          ) {
            Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Clear Viewed", maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
        }
      }
    }

    item { Spacer(Modifier.height(10.dp)) }
  }
}
