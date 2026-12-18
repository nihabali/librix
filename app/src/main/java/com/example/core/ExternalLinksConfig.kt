package com.example.core

/**
 * Central configuration for external URLs.
 * Unconfigured developer/social/donation URLs remain null until explicitly supplied.
 */
object ExternalLinksConfig {
  const val INTERNET_ARCHIVE_HOME = "https://archive.org"
  const val INTERNET_ARCHIVE_ABOUT = "https://archive.org/about/"
  const val INTERNET_ARCHIVE_TERMS = "https://archive.org/about/terms.php"
  const val INTERNET_ARCHIVE_API_DOCS = "https://archive.org/services/docs/api/"
  const val INTERNET_ARCHIVE_LOGIN = "https://archive.org/account/login"
  const val INTERNET_ARCHIVE_REGISTER = "https://archive.org/account/signup"
  const val INTERNET_ARCHIVE_DETAILS_BASE = "https://archive.org/details/"

  // Developer-configurable external links (null when not yet configured)
  val GITHUB_SOURCE_URL: String? = null
  val DEVELOPER_WEBSITE_URL: String? = null
  val PRIVACY_POLICY_URL: String? = null
  val TERMS_OF_USE_URL: String? = null
  val SUPPORT_DONATION_URL: String? = null
}
