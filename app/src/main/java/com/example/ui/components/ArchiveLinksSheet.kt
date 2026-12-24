package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.ExternalLinksConfig

private data class ArchiveCommunityLink(
  val title: String,
  val subtitle: String,
  val url: String,
  val icon: ImageVector
)

private val officialArchiveLinks = listOf(
  ArchiveCommunityLink("Projects", "Open Library, Wayback Machine & more", ExternalLinksConfig.IA_PROJECTS, Icons.Default.AccountBalance),
  ArchiveCommunityLink("Events", "Community gatherings & talks", ExternalLinksConfig.IA_EVENTS, Icons.Default.Event),
  ArchiveCommunityLink("Blog", "News & updates from archive.org", ExternalLinksConfig.IA_BLOG, Icons.Default.Article),
  ArchiveCommunityLink("Help Center", "Support guides & FAQs", ExternalLinksConfig.IA_HELP, Icons.AutoMirrored.Filled.HelpOutline),
  ArchiveCommunityLink("Volunteer", "Help preserve digital history", ExternalLinksConfig.IA_VOLUNTEER, Icons.Default.VolunteerActivism),
  ArchiveCommunityLink("Jobs", "Careers at Internet Archive", ExternalLinksConfig.IA_JOBS, Icons.Default.WorkOutline),
  ArchiveCommunityLink("Contact", "Reach the Archive.org team", ExternalLinksConfig.IA_CONTACT, Icons.Default.Email),
  ArchiveCommunityLink("About", "Mission & non-profit history", ExternalLinksConfig.INTERNET_ARCHIVE_ABOUT, Icons.Default.Info),
  ArchiveCommunityLink("Terms of Use", "Official policies & licensing", ExternalLinksConfig.INTERNET_ARCHIVE_TERMS, Icons.Default.Gavel),
  ArchiveCommunityLink("Community", "Visit archive.org homepage", ExternalLinksConfig.INTERNET_ARCHIVE_HOME, Icons.Default.Groups)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveLinksSheet(
  onDismiss: () -> Unit
) {
  val context = LocalContext.current
  val openUrl: (String) -> Unit = { url ->
    runCatching {
      context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("archive_links_sheet")
  ) {
    SheetScrollContainer { sheetScrollModifier ->
    Column(
      modifier = sheetScrollModifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(bottom = 28.dp)
    ) {
      Column(modifier = Modifier.padding(horizontal = 20.dp)) {
        Text(
          text = "Internet Archive",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(4.dp))
        Text(
          text = "Librix is an independent, unofficial client powered by Internet Archive's public API. Support the non-profit library directly below.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(14.dp))

        Surface(
          shape = RoundedCornerShape(16.dp),
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
          modifier = Modifier.fillMaxWidth()
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            Icon(
              imageVector = Icons.Default.Favorite,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(26.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Support archive.org",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
              )
              Text(
                text = "100% of donations go directly to Internet Archive",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
              )
            }
            Button(
              onClick = {
                openUrl(ExternalLinksConfig.IA_DONATE)
                onDismiss()
              },
              modifier = Modifier.testTag("ia_donate_btn")
            ) {
              Text("Donate")
            }
          }
        }
      }

      Spacer(Modifier.height(12.dp))
      HorizontalDivider()

      officialArchiveLinks.forEach { link ->
        ListItem(
          headlineContent = { Text(link.title) },
          supportingContent = { Text(link.subtitle) },
          leadingContent = {
            Icon(
              imageVector = link.icon,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary
            )
          },
          trailingContent = {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.OpenInNew,
              contentDescription = "Open ${link.title}",
              modifier = Modifier.size(18.dp),
              tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
          },
          modifier = Modifier.clickable {
            openUrl(link.url)
            onDismiss()
          }
        )
      }
    }
    }
  }
}
