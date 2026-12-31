package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.authentication.ArchiveAuthManager
import com.example.core.FormatUtils
import com.example.network.ArchiveUploadManager
import com.example.network.ArchiveUploadRequest
import kotlinx.coroutines.launch

private val UPLOAD_MEDIA_TYPES = listOf(
  "texts" to "Book / Text",
  "audio" to "Audio",
  "movies" to "Video",
  "image" to "Image",
  "software" to "Software",
  "data" to "Data / File"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UploadItemScreen(
  authManager: ArchiveAuthManager,
  onBack: () -> Unit,
  onOpenAccount: () -> Unit,
  onOpenBrowserUrl: (String) -> Unit,
  onOpenUploadedItem: (String) -> Unit
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val account by authManager.account.collectAsStateWithLifecycle()

  var selectedUri by remember { mutableStateOf<Uri?>(null) }
  var selectedFileName by remember { mutableStateOf("") }
  var selectedFileSize by remember { mutableLongStateOf(-1L) }

  var title by remember { mutableStateOf("") }
  var identifier by remember { mutableStateOf("") }
  var mediaType by remember { mutableStateOf("data") }
  var description by remember { mutableStateOf("") }
  var subjects by remember { mutableStateOf("") }
  var creator by remember { mutableStateOf(account.screenName.ifBlank { account.username }) }

  val initialKeys = remember(account.isSignedIn) { authManager.getS3Keys() }
  var accessKey by remember { mutableStateOf(initialKeys?.first.orEmpty()) }
  var secretKey by remember { mutableStateOf(initialKeys?.second.orEmpty()) }
  var showSecret by remember { mutableStateOf(false) }
  var showKeyEditor by remember { mutableStateOf(initialKeys == null) }
  var isFetchingKeys by remember { mutableStateOf(false) }
  var keyMessage by remember { mutableStateOf<String?>(null) }
  var keyMessageIsError by remember { mutableStateOf(false) }
  var showBrowserImport by remember { mutableStateOf(false) }

  var isUploading by remember { mutableStateOf(false) }
  var uploadedBytes by remember { mutableLongStateOf(0L) }
  var totalBytes by remember { mutableLongStateOf(-1L) }
  var errorMsg by remember { mutableStateOf<String?>(null) }
  var uploadedIdentifier by remember { mutableStateOf<String?>(null) }

  val filePicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null) {
      selectedUri = uri
      val name = ArchiveUploadManager.resolveDisplayName(context, uri)
      selectedFileName = name
      selectedFileSize = ArchiveUploadManager.resolveFileSize(context, uri)
      if (title.isBlank()) {
        title = name.substringBeforeLast('.').replace(Regex("[_-]+"), " ").trim()
      }
      if (identifier.isBlank()) {
        identifier = ArchiveUploadManager.slugifyIdentifier(
          "${name.substringBeforeLast('.')}-${System.currentTimeMillis() / 1000}"
        )
      }
      val lower = name.lowercase()
      mediaType = when {
        lower.endsWith(".pdf") || lower.endsWith(".epub") || lower.endsWith(".txt") || lower.endsWith(".djvu") -> "texts"
        lower.endsWith(".mp3") || lower.endsWith(".flac") || lower.endsWith(".ogg") || lower.endsWith(".m4a") || lower.endsWith(".wav") -> "audio"
        com.example.core.FormatUtils.isVideoFileName(name) -> "movies"
        lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp") || lower.endsWith(".gif") -> "image"
        lower.endsWith(".apk") || lower.endsWith(".iso") || lower.endsWith(".zip") || lower.endsWith(".tar") -> "software"
        else -> "data"
      }
      errorMsg = null
      uploadedIdentifier = null
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = { Text("Upload to Archive.org") },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
          }
        }
      )
    }
  ) { innerPadding ->
    if (!account.isSignedIn) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
      ) {
        Surface(
          shape = CircleShape,
          color = MaterialTheme.colorScheme.primaryContainer,
          modifier = Modifier.size(64.dp)
        ) {
          androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
            Icon(
              Icons.Default.CloudUpload,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.size(30.dp)
            )
          }
        }
        Spacer(Modifier.height(16.dp))
        Text(
          "Sign in to upload files",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
          "Uploading items to Internet Archive requires a signed-in Archive.org account and your S3 keys.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(18.dp))
        Button(
          onClick = onOpenAccount,
          modifier = Modifier.testTag("upload_signin_button")
        ) {
          Text("Go to Account Sign-In")
        }
      }
      return@Scaffold
    }

    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      // S3 Keys card
      Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(
                Icons.Default.Key,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
              )
              Column {
                Text("Archive.org S3 Keys", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                  if (accessKey.isNotBlank() && secretKey.isNotBlank()) "Saved & encrypted on device"
                  else "Required once for direct IAS3 uploads",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            }
            TextButton(onClick = { showKeyEditor = !showKeyEditor }) {
              Text(if (showKeyEditor) "Hide" else "Edit")
            }
          }

          AnimatedVisibility(visible = showKeyEditor) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                  onClick = {
                    isFetchingKeys = true
                    keyMessage = null
                    keyMessageIsError = false
                    scope.launch {
                      authManager.tryFetchS3KeysFromSession(allowGenerateIfMissing = true).fold(
                        onSuccess = { (a, s) ->
                          accessKey = a
                          secretKey = s
                          keyMessageIsError = false
                          keyMessage = "S3 keys loaded and encrypted automatically."
                          showKeyEditor = false
                        },
                        onFailure = { err ->
                          keyMessageIsError = true
                          keyMessage = err.message ?: "Could not auto-fetch keys."
                        }
                      )
                      isFetchingKeys = false
                    }
                  },
                  enabled = !isFetchingKeys,
                  modifier = Modifier
                    .weight(1f)
                    .testTag("s3_auto_fetch_button")
                ) {
                  if (isFetchingKeys) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                  } else {
                    Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                  }
                  Spacer(Modifier.width(6.dp))
                  Text("Auto-Fetch", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                  onClick = { showBrowserImport = true },
                  modifier = Modifier
                    .weight(1f)
                    .testTag("s3_browser_import_button")
                ) {
                  Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Browser Import", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
              }

              OutlinedTextField(
                value = accessKey,
                onValueChange = { accessKey = it },
                label = { Text("S3 Access Key") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
              )
              OutlinedTextField(
                value = secretKey,
                onValueChange = { secretKey = it },
                label = { Text("S3 Secret Key") },
                singleLine = true,
                visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                  IconButton(onClick = { showSecret = !showSecret }) {
                    Icon(
                      if (showSecret) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                      contentDescription = if (showSecret) "Hide secret key" else "Show secret key"
                    )
                  }
                },
                modifier = Modifier.fillMaxWidth()
              )
              Button(
                onClick = {
                  authManager.saveS3Keys(accessKey, secretKey)
                  keyMessageIsError = false
                  keyMessage = "S3 keys saved securely."
                  showKeyEditor = false
                },
                enabled = accessKey.isNotBlank() && secretKey.isNotBlank(),
                modifier = Modifier.align(Alignment.End)
              ) {
                Text("Save Keys")
              }
            }
          }

          keyMessage?.let {
            Text(
              text = it,
              style = MaterialTheme.typography.bodySmall,
              color = if (keyMessageIsError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
          }
        }
      }

      // File Picker card
      Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.size(44.dp)
          ) {
            androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
              Icon(
                Icons.Default.AttachFile,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer
              )
            }
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = selectedFileName.ifBlank { "No file selected" },
              style = MaterialTheme.typography.titleSmall,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
            )
            Text(
              text = if (selectedFileSize > 0L) FormatUtils.formatBytes(selectedFileSize)
              else "Pick any document, audio, video, image, or archive",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
          OutlinedButton(
            onClick = { filePicker.launch(arrayOf("*/*")) },
            enabled = !isUploading,
            modifier = Modifier.testTag("pick_upload_file_button")
          ) {
            Text(if (selectedUri == null) "Choose" else "Change")
          }
        }
      }

      // Item metadata fields
      Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text("Item Details", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)

          OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Title") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedTextField(
            value = identifier,
            onValueChange = { identifier = it.lowercase().replace(" ", "-") },
            label = { Text("Archive Identifier (URL slug)") },
            supportingText = { Text("https://archive.org/details/${ArchiveUploadManager.slugifyIdentifier(identifier)}") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )

          Text("Media Type", style = MaterialTheme.typography.labelLarge)
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            UPLOAD_MEDIA_TYPES.forEach { (id, label) ->
              FilterChip(
                selected = mediaType == id,
                onClick = { mediaType = id },
                label = { Text(label) }
              )
            }
          }

          OutlinedTextField(
            value = creator,
            onValueChange = { creator = it },
            label = { Text("Creator / Author (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedTextField(
            value = subjects,
            onValueChange = { subjects = it },
            label = { Text("Subjects / Tags (comma-separated)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
          )
          OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Description (optional)") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth()
          )
        }
      }

      if (isUploading) {
        val frac = if (totalBytes > 0L) (uploadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Text("Uploading to Internet Archive…", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
              if (frac != null) Text("${(frac * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
            }
            if (frac != null) {
              LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth())
            } else {
              LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            Text(
              if (totalBytes > 0L) "${FormatUtils.formatBytes(uploadedBytes)} / ${FormatUtils.formatBytes(totalBytes)}"
              else FormatUtils.formatBytes(uploadedBytes),
              style = MaterialTheme.typography.labelSmall
            )
          }
        }
      }

      errorMsg?.let { err ->
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
        ) {
          Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(10.dp))
            Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
          }
        }
      }

      uploadedIdentifier?.let { newId ->
        Card(
          shape = RoundedCornerShape(16.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
              Spacer(Modifier.width(8.dp))
              Text(
                "Upload Complete!",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
              )
            }
            Text(
              "Your item ($newId) was sent to Internet Archive. Processing may take a minute before all details appear.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Button(onClick = { onOpenUploadedItem(newId) }) {
                Text("Open Item")
              }
              OutlinedButton(onClick = { onOpenBrowserUrl("https://archive.org/details/$newId") }) {
                Text("View on Web")
              }
            }
          }
        }
      }

      Button(
        onClick = {
          val uri = selectedUri ?: return@Button
          if (accessKey.isBlank() || secretKey.isBlank()) {
            errorMsg = "Please add your S3 Access and Secret keys first."
            showKeyEditor = true
            return@Button
          }
          authManager.saveS3Keys(accessKey, secretKey)
          isUploading = true
          uploadedBytes = 0L
          totalBytes = selectedFileSize
          errorMsg = null
          uploadedIdentifier = null
          scope.launch {
            val req = ArchiveUploadRequest(
              fileUri = uri,
              identifier = identifier,
              title = title,
              mediaType = mediaType,
              description = description,
              subjects = subjects,
              creator = creator,
              accessKey = accessKey,
              secretKey = secretKey
            )
            ArchiveUploadManager.uploadFile(context, req) { done, total ->
              uploadedBytes = done
              totalBytes = total
            }.fold(
              onSuccess = { newId ->
                isUploading = false
                uploadedIdentifier = newId
              },
              onFailure = { err ->
                isUploading = false
                errorMsg = err.message ?: "Upload failed."
              }
            )
          }
        },
        enabled = !isUploading && selectedUri != null && accessKey.isNotBlank() && secretKey.isNotBlank(),
        modifier = Modifier
          .fillMaxWidth()
          .height(52.dp)
          .testTag("start_upload_button")
      ) {
        Icon(Icons.Default.CloudUpload, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("Upload to Internet Archive")
      }

      Spacer(Modifier.height(24.dp))
    }
  }

  if (showBrowserImport) {
    S3KeyBrowserImportDialog(
      authManager = authManager,
      onKeysImported = { a, s ->
        accessKey = a
        secretKey = s
        keyMessageIsError = false
        keyMessage = "S3 keys imported and encrypted automatically."
        showBrowserImport = false
        showKeyEditor = false
      },
      onDismiss = { showBrowserImport = false }
    )
  }
}
