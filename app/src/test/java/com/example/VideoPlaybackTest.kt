package com.example

import com.example.core.FormatUtils
import com.example.domain.model.ArchiveFile
import com.example.domain.model.DownloadCategory
import com.example.player.FallbackDecision
import com.example.player.LoopbackMediaProxy
import com.example.player.VideoEngineSelector
import com.example.player.VideoEngineType
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoPlaybackTest {

  private val requiredVideoExtensions = listOf(
    "mp4", "m4v", "mkv", "webm", "ogv", "avi", "mov",
    "mpg", "mpeg", "wmv", "flv", "3gp", "ts", "m2ts", "vob"
  )

  private val requiredVlcPreferredExtensions = setOf(
    "ogv", "avi", "mpg", "mpeg", "wmv", "flv", "vob"
  )

  @Test
  fun sharedVideoExtensionListMatchesSpecExactly() {
    assertEquals(requiredVideoExtensions.toSet(), FormatUtils.VIDEO_EXTENSIONS)
    assertEquals(requiredVlcPreferredExtensions, FormatUtils.VLC_PREFERRED_EXTENSIONS)
  }

  @Test
  fun allSharedExtensionsRecognizedByModelsAndHelpers() {
    requiredVideoExtensions.forEach { ext ->
      val fileName = "archive_movie.$ext"
      assertTrue("FormatUtils.isVideoFileName failed for .$ext", FormatUtils.isVideoFileName(fileName))
      assertTrue("Upper-case extension failed for .$ext", FormatUtils.isVideoFileName("MOVIE.${ext.uppercase()}"))
      assertTrue(
        "Query string URL failed for .$ext",
        FormatUtils.isVideoFileName("https://archive.org/download/id/movie.$ext?foo=bar#t=10")
      )
      val archiveFile = ArchiveFile(
        name = fileName,
        format = "Unknown",
        sizeBytes = 1024L,
        source = "original",
        title = null,
        track = null,
        lengthSeconds = null,
        md5 = null
      )
      assertTrue("ArchiveFile.isVideo failed for .$ext", archiveFile.isVideo)
      assertEquals(
        "DownloadCategory.classify failed for .$ext",
        DownloadCategory.VIDEOS,
        DownloadCategory.classify(fileName)
      )
    }

    assertFalse(FormatUtils.isVideoFileName("book.pdf"))
    assertFalse(FormatUtils.isVideoFileName("book.epub"))
    assertFalse(FormatUtils.isVideoFileName("track.mp3"))
    assertFalse(FormatUtils.isVideoFileName("cover.jpg"))
    assertFalse(FormatUtils.isVideoFileName("video_no_extension"))
  }

  @Test
  fun engineSelectionPrefersVlcOnlyForConfiguredFormats() {
    requiredVideoExtensions.forEach { ext ->
      val expected = if (ext in requiredVlcPreferredExtensions) {
        VideoEngineType.LIBVLC
      } else {
        VideoEngineType.EXOPLAYER
      }
      assertEquals(
        "Initial engine mismatch for .$ext",
        expected,
        VideoEngineSelector.initialEngineFor("sample.$ext")
      )
    }
  }

  @Test
  fun fallbackPolicySwitchesOnceFromExoToVlcThenShowsError() {
    val firstErr = VideoEngineSelector.decideOnError(
      currentEngine = VideoEngineType.EXOPLAYER,
      alreadyTriedFallback = false,
      errorMessage = "Decoder init failed"
    )
    assertTrue(firstErr is FallbackDecision.FallbackToVlc)

    val secondErrAfterFallback = VideoEngineSelector.decideOnError(
      currentEngine = VideoEngineType.LIBVLC,
      alreadyTriedFallback = true,
      errorMessage = "VLC could not decode stream"
    )
    assertEquals(
      FallbackDecision.ShowError("VLC could not decode stream"),
      secondErrAfterFallback
    )

    val directVlcErr = VideoEngineSelector.decideOnError(
      currentEngine = VideoEngineType.LIBVLC,
      alreadyTriedFallback = false,
      errorMessage = "Stream offline"
    )
    assertEquals(FallbackDecision.ShowError("Stream offline"), directVlcErr)

    val exoAlreadyTried = VideoEngineSelector.decideOnError(
      currentEngine = VideoEngineType.EXOPLAYER,
      alreadyTriedFallback = true,
      errorMessage = "Error"
    )
    assertTrue(exoAlreadyTried is FallbackDecision.ShowError)
  }

  @Test
  fun audioWithoutVideoTriggersVlcFallbackUnlessAudioOnlyMode() {
    val fallback = VideoEngineSelector.decideOnNoVideoDecoded(
      currentEngine = VideoEngineType.EXOPLAYER,
      alreadyTriedFallback = false,
      audioOnlyMode = false
    )
    assertTrue(fallback is FallbackDecision.FallbackToVlc)

    assertNull(
      VideoEngineSelector.decideOnNoVideoDecoded(
        currentEngine = VideoEngineType.EXOPLAYER,
        alreadyTriedFallback = false,
        audioOnlyMode = true
      )
    )
    assertNull(
      VideoEngineSelector.decideOnNoVideoDecoded(
        currentEngine = VideoEngineType.LIBVLC,
        alreadyTriedFallback = true,
        audioOnlyMode = false
      )
    )
  }

  @Test
  fun loopbackMediaProxyPinsUrlsAndValidatesToken() {
    LoopbackMediaProxy { OkHttpClient() }.use { proxy ->
      val registered = proxy.register("https://archive.org/download/demo/movie.ogv", "ogv")
      assertNotNull(registered)
      val path = java.net.URI(registered!!).path
      assertEquals("https://archive.org/download/demo/movie.ogv", proxy.resolveRegisteredUrl(path))

      // Tampered token must be rejected
      val parts = path.split('/').filter { it.isNotEmpty() }
      val tamperedPath = "/${"0".repeat(parts[0].length)}/${parts[1]}/${parts[2]}"
      assertNull(proxy.resolveRegisteredUrl(tamperedPath))

      // Unknown slot must be rejected
      val badSlotPath = "/${parts[0]}/deadbeef0000/${parts[2]}"
      assertNull(proxy.resolveRegisteredUrl(badSlotPath))

      // Non-http(s) schemes must be rejected
      assertNull(proxy.register("file:///etc/passwd", "txt"))
      assertNull(proxy.register("javascript:alert(1)", "txt"))
    }
  }
}
