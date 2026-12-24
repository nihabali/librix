package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.example.core.FormatUtils
import com.example.database.DownloadTaskEntity
import com.example.domain.model.ArchiveFile
import com.example.domain.model.DownloadState
import java.io.File
import java.text.DateFormat
import java.util.Date
import java.util.Locale

internal fun openArchiveFileExternally(
  context: Context,
  identifier: String,
  file: ArchiveFile,
  localFile: File?
): Result<Unit> {
  return runCatching {
    val ext = FormatUtils.fileExtensionOf(file.name)
    val mime = if (ext.isNotEmpty()) {
      MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
    } else {
      null
    } ?: when {
      file.isPdf -> "application/pdf"
      file.isEpub -> "application/epub+zip"
      file.isVideo -> "video/*"
      file.isAudio -> "audio/*"
      file.isImage -> "image/*"
      else -> "*/*"
    }

    val intent = if (localFile != null && localFile.exists()) {
      val uri: Uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        localFile
      )
      Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mime)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    } else {
      val url = FormatUtils.downloadUrlFor(identifier, file.name)
      Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(Uri.parse(url), mime)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    }

    context.startActivity(
      Intent.createChooser(intent, "Open with…").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )
  }
}

internal fun copyTextWithFeedback(context: Context, label: String, text: String, toastMessage: String) {
  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
  clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
  Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
}

private fun fileBadgeIcon(file: ArchiveFile): ImageVector = when {
  file.isPdf || file.isEpub -> Icons.AutoMirrored.Filled.MenuBook
  file.isAudio -> Icons.Default.AudioFile
  file.isVideo -> Icons.Default.Movie
  file.isImage -> Icons.Default.Image
  file.isSubtitle -> Icons.Default.Subtitles
  FormatUtils.fileExtensionOf(file.name) in setOf("zip", "rar", "7z", "tar", "gz", "cbz", "cbr") ->
    Icons.Default.FolderZip
  else -> Icons.AutoMirrored.Filled.InsertDriveFile
}

@Composable
internal fun ArchiveFileThumbnail(
  identifier: String,
  file: ArchiveFile,
  itemThumbnailUrl: String,
  localFile: File?,
  isOpened: Boolean = false,
  isLastOpened: Boolean = false,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val extLabel = remember(file.name, file.format) {
    val ext = FormatUtils.fileExtensionOf(file.name)
    if (ext.isNotEmpty() && ext.length <= 4) {
      ext.uppercase(Locale.US)
    } else {
      file.format.trim().take(4).uppercase(Locale.US)
    }
  }
  val (containerColor, iconTint) = when {
    file.isVideo -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    file.isAudio -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
    file.isPdf || file.isEpub -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    file.isImage -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f) to MaterialTheme.colorScheme.onPrimaryContainer
    else -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
  }

  val thumbModel: Any? = remember(identifier, file.name, file.isImage, itemThumbnailUrl, localFile) {
    when {
      file.isImage && localFile != null && localFile.exists() -> localFile
      file.isImage && identifier.isNotBlank() -> FormatUtils.downloadUrlFor(identifier, file.name)
      (file.isVideo || file.isAudio || file.isPdf || file.isEpub) && itemThumbnailUrl.isNotBlank() -> itemThumbnailUrl
      else -> null
    }
  }

  val imageRequest = remember(thumbModel, context) {
    thumbModel?.let {
      ImageRequest.Builder(context)
        .data(it)
        .size(144)
        .precision(Precision.INEXACT)
        .crossfade(true)
        .build()
    }
  }

  Box(
    modifier = modifier
      .size(46.dp)
      .clip(RoundedCornerShape(10.dp))
      .background(containerColor)
      .alpha(if (isOpened && !isLastOpened) 0.56f else if (isLastOpened) 0.80f else 1f),
    contentAlignment = Alignment.Center
  ) {
    Icon(
      imageVector = fileBadgeIcon(file),
      contentDescription = null,
      tint = iconTint.copy(alpha = 0.85f),
      modifier = Modifier
        .size(22.dp)
        .padding(bottom = if (extLabel.isNotBlank() && imageRequest == null) 4.dp else 0.dp)
    )

    if (imageRequest != null) {
      AsyncImage(
        model = imageRequest,
        contentDescription = file.title ?: file.name.substringAfterLast('/'),
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize()
      )
      if (!file.isImage) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.34f)),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = fileBadgeIcon(file),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(18.dp)
          )
        }
      }
    } else if (extLabel.isNotBlank()) {
      Text(
        text = extLabel,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = iconTint,
        maxLines = 1,
        modifier = Modifier
          .align(Alignment.BottomCenter)
          .padding(bottom = 2.dp)
      )
    }

    if (isOpened) {
      Box(
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(3.dp)
          .size(15.dp)
          .clip(CircleShape)
          .background(
            if (isLastOpened) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.surface.copy(alpha = 0.90f)
          ),
        contentAlignment = Alignment.Center
      ) {
        Icon(
          imageVector = if (isLastOpened) Icons.Default.History else Icons.Default.Check,
          contentDescription = if (isLastOpened) "Recent" else "Opened",
          tint = if (isLastOpened) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(10.dp)
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FileActionsBottomSheet(
  identifier: String,
  file: ArchiveFile,
  itemThumbnailUrl: String,
  localFile: File?,
  downloadTask: DownloadTaskEntity? = null,
  isDownloaded: Boolean,
  canAccessRestricted: Boolean,
  isOpened: Boolean,
  isLastOpened: Boolean,
  onOpenOrPlay: () -> Unit,
  onDownload: () -> Unit,
  onPauseDownload: ((String) -> Unit)? = null,
  onResumeDownload: ((String) -> Unit)? = null,
  onRetryDownload: ((String) -> Unit)? = null,
  onCancelDownload: ((String) -> Unit)? = null,
  onOpenDownloads: () -> Unit,
  onSaveToCollection: () -> Unit,
  onShareLink: () -> Unit,
  onOpenInAnotherApp: () -> Unit,
  onShowInfo: () -> Unit,
  onToggleOpened: () -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val directUrl = remember(identifier, file.name) { FormatUtils.downloadUrlFor(identifier, file.name) }
  val canPreview = canAccessRestricted && file.isStreamableOrReadable

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    modifier = Modifier.testTag("file_actions_sheet")
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(bottom = 12.dp)
    ) {
      // Header showing thumbnail + FULL unwrapped filename
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top
      ) {
        ArchiveFileThumbnail(
          identifier = identifier,
          file = file,
          itemThumbnailUrl = itemThumbnailUrl,
          localFile = localFile,
          isOpened = isOpened,
          isLastOpened = isLastOpened
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = file.title?.takeIf { it.isNotBlank() } ?: file.name.substringAfterLast('/'),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis
          )
          Spacer(Modifier.height(3.dp))
          Text(
            text = buildString {
              append(file.format)
              if (file.sizeBytes > 0) append(" • ${FormatUtils.formatBytes(file.sizeBytes)}")
              file.lengthSeconds?.let { append(" • ${FormatUtils.formatDurationMs((it * 1000).toLong())}") }
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          if (isLastOpened || isOpened || isDownloaded) {
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              if (isLastOpened) {
                FileMiniBadge(
                  text = "Recent",
                  containerColor = MaterialTheme.colorScheme.primaryContainer,
                  contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  icon = Icons.Default.History
                )
              } else if (isOpened) {
                FileMiniBadge(
                  text = "Opened",
                  containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                  contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
              if (isDownloaded) {
                FileMiniBadge(
                  text = "Downloaded",
                  containerColor = MaterialTheme.colorScheme.secondaryContainer,
                  contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
              }
            }
          }
        }
      }

      HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
        modifier = Modifier.padding(vertical = 8.dp)
      )

      if (canPreview) {
        FileSheetActionRow(
          icon = when {
            file.isPdf || file.isEpub -> Icons.AutoMirrored.Filled.MenuBook
            file.isImage -> Icons.Default.Image
            else -> Icons.Default.PlayArrow
          },
          title = when {
            file.isPdf || file.isEpub -> "Read in Librix"
            file.isImage -> "Preview image"
            else -> "Play in Librix"
          },
          onClick = {
            onDismiss()
            onOpenOrPlay()
          },
          testTag = "file_action_open"
        )
      }

      if (canAccessRestricted) {
        val dlState = downloadTask?.let { DownloadState.fromId(it.state) }
        when {
          isDownloaded -> {
            FileSheetActionRow(
              icon = Icons.Default.CheckCircle,
              title = "Downloaded",
              subtitle = "View in Downloads manager",
              onClick = {
                onDismiss()
                onOpenDownloads()
              },
              testTag = "file_action_open_downloads"
            )
          }
          downloadTask != null && (dlState == DownloadState.DOWNLOADING || dlState == DownloadState.QUEUED) -> {
            if (onPauseDownload != null) {
              FileSheetActionRow(
                icon = Icons.Default.Pause,
                title = "Pause download",
                subtitle = if (dlState == DownloadState.QUEUED) "Queued…" else "Currently downloading",
                onClick = {
                  onPauseDownload(downloadTask.id)
                  onDismiss()
                },
                testTag = "file_action_pause_download"
              )
            }
            if (onCancelDownload != null) {
              FileSheetActionRow(
                icon = Icons.Default.Close,
                title = "Cancel download",
                onClick = {
                  onCancelDownload(downloadTask.id)
                  onDismiss()
                },
                testTag = "file_action_cancel_download"
              )
            }
          }
          downloadTask != null && dlState == DownloadState.PAUSED -> {
            if (onResumeDownload != null) {
              FileSheetActionRow(
                icon = Icons.Default.PlayArrow,
                title = "Resume download",
                onClick = {
                  onResumeDownload(downloadTask.id)
                  onDismiss()
                },
                testTag = "file_action_resume_download"
              )
            }
            if (onCancelDownload != null) {
              FileSheetActionRow(
                icon = Icons.Default.Close,
                title = "Cancel download",
                onClick = {
                  onCancelDownload(downloadTask.id)
                  onDismiss()
                },
                testTag = "file_action_cancel_download"
              )
            }
          }
          downloadTask != null && dlState == DownloadState.FAILED -> {
            if (onRetryDownload != null) {
              FileSheetActionRow(
                icon = Icons.Default.Refresh,
                title = "Retry download",
                onClick = {
                  onRetryDownload(downloadTask.id)
                  onDismiss()
                },
                testTag = "file_action_retry_download"
              )
            }
            if (onCancelDownload != null) {
              FileSheetActionRow(
                icon = Icons.Default.Close,
                title = "Cancel download",
                onClick = {
                  onCancelDownload(downloadTask.id)
                  onDismiss()
                },
                testTag = "file_action_cancel_download"
              )
            }
          }
          else -> {
            FileSheetActionRow(
              icon = Icons.Default.Download,
              title = "Download",
              subtitle = if (file.sizeBytes > 0) FormatUtils.formatBytes(file.sizeBytes) else null,
              onClick = {
                onDismiss()
                onDownload()
              },
              testTag = "file_action_download"
            )
          }
        }
      }

      FileSheetActionRow(
        icon = Icons.Default.BookmarkAdd,
        title = "Save to collection",
        subtitle = "Save just this file to a custom collection",
        onClick = {
          onDismiss()
          onSaveToCollection()
        },
        testTag = "file_action_collect"
      )

      FileSheetActionRow(
        icon = Icons.Default.Share,
        title = "Share file link",
        subtitle = "Send direct download link",
        onClick = {
          onDismiss()
          onShareLink()
        },
        testTag = "file_action_share"
      )

      FileSheetActionRow(
        icon = Icons.Default.Link,
        title = "Copy direct link",
        onClick = {
          copyTextWithFeedback(context, "File link", directUrl, "Direct link copied")
          onDismiss()
        },
        testTag = "file_action_copy_link"
      )

      if (canAccessRestricted) {
        FileSheetActionRow(
          icon = Icons.AutoMirrored.Filled.OpenInNew,
          title = "Open in another app",
          subtitle = if (localFile != null && localFile.exists()) "Using downloaded file" else "Using online link",
          onClick = {
            onDismiss()
            onOpenInAnotherApp()
          },
          testTag = "file_action_open_external"
        )
      }

      FileSheetActionRow(
        icon = if (isOpened) Icons.Default.VisibilityOff else Icons.Default.Visibility,
        title = if (isOpened) "Mark as unopened" else "Mark as opened",
        subtitle = if (isOpened) "Restore full highlight in the list" else "Dim this file as already checked",
        onClick = {
          onToggleOpened()
          onDismiss()
        },
        testTag = "file_action_toggle_opened"
      )

      FileSheetActionRow(
        icon = Icons.Default.Info,
        title = "File info",
        subtitle = "Full name, size, checksums & details",
        onClick = {
          onDismiss()
          onShowInfo()
        },
        testTag = "file_action_info"
      )
    }
  }
}

@Composable
private fun FileSheetActionRow(
  icon: ImageVector,
  title: String,
  subtitle: String? = null,
  onClick: () -> Unit,
  testTag: String
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onClick)
      .padding(horizontal = 20.dp, vertical = 12.dp)
      .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(22.dp)
    )
    Spacer(Modifier.width(16.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface
      )
      if (!subtitle.isNullOrBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
    }
  }
}

@Composable
internal fun FileMiniBadge(
  text: String,
  containerColor: Color,
  contentColor: Color,
  icon: ImageVector? = null
) {
  Surface(
    color = containerColor,
    shape = RoundedCornerShape(6.dp)
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = contentColor,
          modifier = Modifier.size(11.dp)
        )
      }
      Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = contentColor,
        maxLines = 1
      )
    }
  }
}

@Composable
internal fun FileInfoDialog(
  identifier: String,
  file: ArchiveFile,
  isDownloaded: Boolean,
  openedAtMs: Long?,
  onCopyLink: () -> Unit,
  onShareLink: () -> Unit,
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val directUrl = remember(identifier, file.name) { FormatUtils.downloadUrlFor(identifier, file.name) }
  val baseName = remember(file.name) { file.name.substringAfterLast('/') }
  val folderPath = remember(file.name) {
    if (file.name.contains('/')) file.name.substringBeforeLast('/') else ""
  }
  val ext = remember(file.name) { FormatUtils.fileExtensionOf(file.name).uppercase(Locale.US) }
  val formattedOpenedAt = remember(openedAtMs) {
    openedAtMs?.let {
      runCatching {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it))
      }.getOrNull()
    }
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("File Details") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
      ) {
        FileInfoField(
          label = "Full File Name",
          value = baseName,
          onCopy = {
            copyTextWithFeedback(context, "File name", baseName, "File name copied")
          }
        )
        if (!file.title.isNullOrBlank() && file.title != baseName) {
          FileInfoField(label = "Title", value = file.title)
        }
        if (folderPath.isNotBlank()) {
          FileInfoField(label = "Folder Path", value = folderPath, monospace = true)
        }
        FileInfoField(
          label = "Format",
          value = if (ext.isNotBlank()) "${file.format} (.$ext)" else file.format
        )
        FileInfoField(
          label = "Size",
          value = if (file.sizeBytes > 0) {
            "${FormatUtils.formatBytes(file.sizeBytes)} (${file.sizeBytes} bytes)"
          } else {
            "Unknown"
          }
        )
        file.lengthSeconds?.let { sec ->
          FileInfoField(label = "Duration", value = FormatUtils.formatDurationMs((sec * 1000).toLong()))
        }
        if (!file.track.isNullOrBlank()) {
          FileInfoField(label = "Track", value = file.track)
        }
        if (file.source.isNotBlank()) {
          FileInfoField(label = "Source", value = file.source.replaceFirstChar { it.uppercaseChar() })
        }
        FileInfoField(
          label = "Status",
          value = buildString {
            append(if (file.isPrivate) "Account / Restricted" else "Public")
            append(if (isDownloaded) " • Downloaded offline" else " • Online")
            if (formattedOpenedAt != null) append(" • Opened $formattedOpenedAt")
          }
        )
        if (!file.md5.isNullOrBlank()) {
          FileInfoField(label = "MD5", value = file.md5, monospace = true)
        }
        if (!file.sha1.isNullOrBlank()) {
          FileInfoField(label = "SHA-1", value = file.sha1, monospace = true)
        }
        FileInfoField(
          label = "Direct Link",
          value = directUrl,
          monospace = true,
          onCopy = onCopyLink
        )
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Close") }
    },
    dismissButton = {
      TextButton(onClick = {
        onDismiss()
        onShareLink()
      }) { Text("Share") }
    }
  )
}

@Composable
private fun FileInfoField(
  label: String,
  value: String,
  monospace: Boolean = false,
  onCopy: (() -> Unit)? = null
) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary
      )
      if (onCopy != null) {
        Row(
          modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onCopy)
            .padding(horizontal = 8.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
          Icon(
            imageVector = Icons.Default.ContentCopy,
            contentDescription = "Copy $label",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(13.dp)
          )
          Text(
            text = "Copy",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
          )
        }
      }
    }
    Spacer(Modifier.height(2.dp))
    SelectionContainer {
      Text(
        text = value,
        style = MaterialTheme.typography.bodySmall.copy(
          fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default
        ),
        color = MaterialTheme.colorScheme.onSurface
      )
    }
    Spacer(Modifier.height(6.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
  }
}
