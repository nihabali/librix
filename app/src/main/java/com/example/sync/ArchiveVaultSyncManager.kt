package com.example.sync

import android.content.Context
import com.example.authentication.ArchiveAuthManager
import com.example.core.AppResult
import com.example.core.FormatUtils
import com.example.database.CollectionDao
import com.example.database.CollectionEntity
import com.example.database.CollectionFileEntity
import com.example.database.CollectionItemEntity
import com.example.database.FavoriteDao
import com.example.database.FavoriteEntity
import com.example.settings.SettingsDataStore
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class VaultSyncSummary(
  val collectionsPulled: Int = 0,
  val itemsPulled: Int = 0,
  val filesPulled: Int = 0,
  val favoritesPulled: Int = 0,
  val deletionsApplied: Int = 0,
  val uploadedVault: Boolean = false,
  val publicFavoritesPulled: Int = 0,
  val publicFavoritesPushed: Int = 0,
  val totalCollections: Int = 0,
  val totalFavorites: Int = 0
) {
  fun toShortLabel(): String {
    val parts = mutableListOf<String>()
    if (collectionsPulled > 0) parts += "+$collectionsPulled collection${if (collectionsPulled == 1) "" else "s"}"
    if (itemsPulled + filesPulled > 0) {
      val n = itemsPulled + filesPulled
      parts += "+$n saved item${if (n == 1) "" else "s"}"
    }
    if (favoritesPulled + publicFavoritesPulled > 0) {
      val n = favoritesPulled + publicFavoritesPulled
      parts += "+$n fav${if (n == 1) "" else "s"}"
    }
    if (deletionsApplied > 0) parts += "-$deletionsApplied removed"
    if (uploadedVault) parts += "vault backed up"
    if (publicFavoritesPushed > 0) parts += "$publicFavoritesPushed fav pushed"
    return if (parts.isEmpty()) {
      "Up to date ($totalCollections collections, $totalFavorites favorites)"
    } else {
      parts.joinToString(" • ")
    }
  }
}

/**
 * Syncs local collections (folders, items, saved individual files) and favorites privately
 * inside the signed-in user's Internet Archive account as an AES-256-GCM encrypted vault file.
 *
 * Uses timestamped tombstones so deletions propagate safely without accidental resurrection,
 * and never overwrites the remote vault if decryption fails (e.g. missing custom passphrase).
 */
class ArchiveVaultSyncManager(
  context: Context,
  private val okHttpClient: OkHttpClient,
  private val authManager: ArchiveAuthManager,
  private val collectionDao: CollectionDao,
  private val favoriteDao: FavoriteDao,
  private val settingsDataStore: SettingsDataStore
) {
  private val tombstonePrefs = context.getSharedPreferences("librix_sync_tombstones", Context.MODE_PRIVATE)
  private val syncMutex = Mutex()

  // ---- Tombstone tracking helpers ----

  fun collectionKey(name: String): String = name.trim().lowercase()
  fun itemKey(colName: String, identifier: String): String = "${collectionKey(colName)}::${identifier.trim()}"
  fun fileKey(colName: String, identifier: String, fileName: String): String =
    "${collectionKey(colName)}::${identifier.trim()}::${fileName.trim()}"

  fun markCollectionDeleted(name: String, atMs: Long = System.currentTimeMillis()) =
    putTombstone(KEY_DEL_COLS, collectionKey(name), atMs)

  fun clearCollectionDeleted(name: String) =
    removeTombstone(KEY_DEL_COLS, collectionKey(name))

  fun markCollectionItemDeleted(colName: String, identifier: String, atMs: Long = System.currentTimeMillis()) =
    putTombstone(KEY_DEL_ITEMS, itemKey(colName, identifier), atMs)

  fun clearCollectionItemDeleted(colName: String, identifier: String) =
    removeTombstone(KEY_DEL_ITEMS, itemKey(colName, identifier))

  fun markCollectionFileDeleted(
    colName: String,
    identifier: String,
    fileName: String,
    atMs: Long = System.currentTimeMillis()
  ) = putTombstone(KEY_DEL_FILES, fileKey(colName, identifier, fileName), atMs)

  fun clearCollectionFileDeleted(colName: String, identifier: String, fileName: String) =
    removeTombstone(KEY_DEL_FILES, fileKey(colName, identifier, fileName))

  fun markFavoriteDeleted(identifier: String, atMs: Long = System.currentTimeMillis()) =
    putTombstone(KEY_DEL_FAVS, identifier.trim(), atMs)

  fun clearFavoriteDeleted(identifier: String) =
    removeTombstone(KEY_DEL_FAVS, identifier.trim())

  private fun readTombstones(prefKey: String): MutableMap<String, Long> {
    val raw = tombstonePrefs.getString(prefKey, null).orEmpty()
    val map = mutableMapOf<String, Long>()
    if (raw.isBlank()) return map
    runCatching {
      val obj = JSONObject(raw)
      val keys = obj.keys()
      while (keys.hasNext()) {
        val k = keys.next()
        map[k] = obj.optLong(k, 0L)
      }
    }
    return map
  }

  private fun writeTombstones(prefKey: String, map: Map<String, Long>) {
    // Keep only the most recent 500 tombstones per table so metadata stays compact
    val pruned = if (map.size > MAX_TOMBSTONES) {
      map.entries.sortedByDescending { it.value }.take(MAX_TOMBSTONES).associate { it.key to it.value }
    } else map
    val obj = JSONObject()
    pruned.forEach { (k, v) -> obj.put(k, v) }
    tombstonePrefs.edit().putString(prefKey, obj.toString()).apply()
  }

  private fun putTombstone(prefKey: String, entryKey: String, atMs: Long) {
    if (entryKey.isBlank()) return
    val map = readTombstones(prefKey)
    map[entryKey] = atMs
    writeTombstones(prefKey, map)
  }

  private fun removeTombstone(prefKey: String, entryKey: String) {
    val map = readTombstones(prefKey)
    if (map.remove(entryKey) != null) {
      writeTombstones(prefKey, map)
    }
  }

  // ---- Main Two-Way Encrypted Vault Sync ----

  suspend fun syncEncryptedVault(
    publicFavSyncAction: (suspend () -> AppResult<Pair<Int, Int>>)? = null,
    forceUpload: Boolean = false
  ): Result<VaultSyncSummary> = syncMutex.withLock {
    withContext(Dispatchers.IO) {
      runCatching {
        val account = authManager.account.value
        if (!account.isSignedIn) {
          throw IllegalStateException("Sign in to your Internet Archive account first.")
        }
        val accountId = account.email.ifBlank { account.username }.trim().lowercase()
        if (accountId.isBlank()) {
          throw IllegalStateException("Unable to determine your Internet Archive account ID.")
        }

        // Ensure S3 keys are available (auto-fetch via fixed parser if missing!)
        val s3Keys = authManager.getS3Keys()
          ?: authManager.tryFetchS3KeysFromSession(allowGenerateIfMissing = true).getOrElse { err ->
            throw IllegalStateException(
              err.message ?: "S3 keys are required for encrypted vault sync. Open Upload → Browser Import once."
            )
          }
        val (accessKey, secretKey) = s3Keys
        val prefs = settingsDataStore.getCurrent()
        val passphrase = prefs.syncCustomPassphrase
        val bucketId = CloudVaultCrypto.computeVaultBucketId(accountId)

        // 1) Download remote encrypted vault (if it exists)
        val remoteEnvelope = fetchRemoteVaultEnvelope(bucketId)
        val remotePayload: JSONObject? = if (remoteEnvelope != null) {
          when (
            val dec = CloudVaultCrypto.decrypt(
              envelopeText = remoteEnvelope,
              accountId = accountId,
              s3AccessKey = accessKey,
              s3SecretKey = secretKey,
              customPassphrase = passphrase
            )
          ) {
            is CloudVaultCrypto.DecryptResult.Success -> {
              runCatching { JSONObject(dec.plaintextJson) }.getOrNull()
                ?: throw IllegalStateException("Remote encrypted vault format is unreadable.")
            }
            is CloudVaultCrypto.DecryptResult.WrongKeyOrPassphrase -> {
              val msg = if (dec.requiresPassphrase) {
                "Your encrypted vault requires the custom Sync Passphrase you set earlier."
              } else {
                "Could not decrypt your cloud vault. Verify your S3 keys and optional Sync Passphrase."
              }
              throw IllegalStateException(msg)
            }
            CloudVaultCrypto.DecryptResult.CorruptedVault -> {
              throw IllegalStateException("Remote encrypted vault could not be verified.")
            }
          }
        } else null

        // 2) Load local DB snapshot + tombstones
        val localCols = collectionDao.getCollectionsSnapshot()
        val localColItems = collectionDao.getAllCollectionItemsSnapshot()
        val localColFiles = collectionDao.getAllCollectionFilesSnapshot()
        val localFavs = favoriteDao.getAllSnapshot()

        val delCols = readTombstones(KEY_DEL_COLS)
        val delItems = readTombstones(KEY_DEL_ITEMS)
        val delFiles = readTombstones(KEY_DEL_FILES)
        val delFavs = readTombstones(KEY_DEL_FAVS)

        // Merge tombstones with remote tombstones (latest timestamp wins)
        var tombstonesChangedFromRemote = false
        if (remotePayload != null) {
          tombstonesChangedFromRemote = mergeTombstoneMap(delCols, remotePayload.optJSONObject("delCols")) || tombstonesChangedFromRemote
          tombstonesChangedFromRemote = mergeTombstoneMap(delItems, remotePayload.optJSONObject("delItems")) || tombstonesChangedFromRemote
          tombstonesChangedFromRemote = mergeTombstoneMap(delFiles, remotePayload.optJSONObject("delFiles")) || tombstonesChangedFromRemote
          tombstonesChangedFromRemote = mergeTombstoneMap(delFavs, remotePayload.optJSONObject("delFavs")) || tombstonesChangedFromRemote
        }

        // 3) Apply remote favorites & remote deletions to local DB
        var favsPulled = 0
        var deletionsApplied = 0
        var localDiffersFromRemote = remotePayload == null || forceUpload || tombstonesChangedFromRemote

        val localFavById = localFavs.associateBy { it.identifier }.toMutableMap()
        // First apply remote deletions to local favorites
        localFavs.forEach { fav ->
          val delAt = delFavs[fav.identifier] ?: 0L
          if (delAt > fav.addedAt) {
            favoriteDao.deleteByIdentifier(fav.identifier)
            localFavById.remove(fav.identifier)
            deletionsApplied++
          }
        }

        val remoteFavIds = mutableSetOf<String>()
        remotePayload?.optJSONArray("favorites")?.let { arr ->
          for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("identifier").trim()
            if (id.isBlank()) continue
            remoteFavIds.add(id)
            val addedAt = o.optLong("addedAt", 0L)
            val delAt = delFavs[id] ?: 0L
            if (delAt >= addedAt && delAt > 0L) continue
            val existing = localFavById[id]
            if (existing == null || addedAt > existing.addedAt) {
              val entity = FavoriteEntity(
                identifier = id,
                title = o.optString("title", id),
                creator = o.optString("creator", ""),
                mediaType = o.optString("mediaType", "texts"),
                date = o.optString("date", ""),
                primaryFormat = o.optString("primaryFormat", ""),
                thumbnailUrl = o.optString("thumbnailUrl", FormatUtils.thumbnailUrlFor(id)),
                addedAt = if (addedAt > 0L) addedAt else System.currentTimeMillis()
              )
              favoriteDao.upsert(entity)
              localFavById[id] = entity
              if (existing == null) favsPulled++
            }
          }
        }
        if (localFavById.keys.any { it !in remoteFavIds }) {
          localDiffersFromRemote = true
        }

        // 4) Merge collections, items, and saved individual files (matched by normalized name)
        var colsPulled = 0
        var itemsPulled = 0
        var filesPulled = 0

        val localColByKey = localCols.associateBy { collectionKey(it.name) }.toMutableMap()
        val localItemsByColId = localColItems.groupBy { it.collectionId }.mapValues { it.value.toMutableList() }.toMutableMap()
        val localFilesByColId = localColFiles.groupBy { it.collectionId }.mapValues { it.value.toMutableList() }.toMutableMap()

        // Apply remote collection deletions
        localCols.forEach { col ->
          val key = collectionKey(col.name)
          val delAt = delCols[key] ?: 0L
          if (delAt > col.createdAt) {
            collectionDao.deleteCollection(col.id)
            localColByKey.remove(key)
            localItemsByColId.remove(col.id)
            localFilesByColId.remove(col.id)
            deletionsApplied++
          } else {
            // Apply item deletions inside surviving collection
            localItemsByColId[col.id]?.toList()?.forEach { item ->
              val iDel = delItems[itemKey(col.name, item.identifier)] ?: 0L
              if (iDel > item.addedAt) {
                collectionDao.removeItemFromCollection(col.id, item.identifier)
                localItemsByColId[col.id]?.remove(item)
                deletionsApplied++
              }
            }
            // Apply file deletions inside surviving collection
            localFilesByColId[col.id]?.toList()?.forEach { file ->
              val fDel = delFiles[fileKey(col.name, file.identifier, file.fileName)] ?: 0L
              if (fDel > file.addedAt) {
                collectionDao.removeFileFromCollection(col.id, file.identifier, file.fileName)
                localFilesByColId[col.id]?.remove(file)
                deletionsApplied++
              }
            }
          }
        }

        val remoteColSignature = mutableSetOf<String>()
        val remoteItemSignature = mutableSetOf<String>()
        val remoteFileSignature = mutableSetOf<String>()

        remotePayload?.optJSONArray("collections")?.let { arr ->
          for (i in 0 until arr.length()) {
            val co = arr.optJSONObject(i) ?: continue
            val name = co.optString("name").trim()
            if (name.isBlank()) continue
            val key = collectionKey(name)
            remoteColSignature.add(key)
            val createdAt = co.optLong("createdAt", 0L)
            val delAt = delCols[key] ?: 0L
            if (delAt >= createdAt && delAt > 0L) continue

            val desc = co.optString("description", "")
            val coverUrl = co.optString("coverUrl", "").takeIf { it.isNotBlank() }

            var targetCol = localColByKey[key]
            if (targetCol == null) {
              val newId = collectionDao.insertCollection(
                CollectionEntity(
                  name = name,
                  description = desc,
                  coverUrl = coverUrl,
                  createdAt = if (createdAt > 0L) createdAt else System.currentTimeMillis()
                )
              )
              targetCol = CollectionEntity(
                id = newId,
                name = name,
                description = desc,
                coverUrl = coverUrl,
                createdAt = if (createdAt > 0L) createdAt else System.currentTimeMillis()
              )
              localColByKey[key] = targetCol
              localItemsByColId[newId] = mutableListOf()
              localFilesByColId[newId] = mutableListOf()
              colsPulled++
            } else if (targetCol.description != desc && desc.isNotBlank() && targetCol.description.isBlank()) {
              val updated = targetCol.copy(description = desc, coverUrl = targetCol.coverUrl ?: coverUrl)
              collectionDao.updateCollection(updated)
              localColByKey[key] = updated
              targetCol = updated
            }

            val existingItems = localItemsByColId.getOrPut(targetCol.id) { mutableListOf() }
            val existingItemIds = existingItems.map { it.identifier }.toMutableSet()
            co.optJSONArray("items")?.let { itemsArr ->
              for (j in 0 until itemsArr.length()) {
                val io = itemsArr.optJSONObject(j) ?: continue
                val id = io.optString("identifier").trim()
                if (id.isBlank()) continue
                val ik = itemKey(name, id)
                remoteItemSignature.add(ik)
                val addedAt = io.optLong("addedAt", 0L)
                val iDel = delItems[ik] ?: 0L
                if (iDel >= addedAt && iDel > 0L) continue
                if (id !in existingItemIds) {
                  val entity = CollectionItemEntity(
                    collectionId = targetCol.id,
                    identifier = id,
                    title = io.optString("title", id),
                    creator = io.optString("creator", ""),
                    mediaType = io.optString("mediaType", "texts"),
                    date = io.optString("date", ""),
                    primaryFormat = io.optString("primaryFormat", ""),
                    thumbnailUrl = io.optString("thumbnailUrl", FormatUtils.thumbnailUrlFor(id)),
                    sortOrder = io.optInt("sortOrder", existingItems.size),
                    addedAt = if (addedAt > 0L) addedAt else System.currentTimeMillis()
                  )
                  collectionDao.upsertCollectionItem(entity)
                  existingItems.add(entity)
                  existingItemIds.add(id)
                  itemsPulled++
                }
              }
            }

            val existingFiles = localFilesByColId.getOrPut(targetCol.id) { mutableListOf() }
            val existingFileKeys = existingFiles.map { "${it.identifier}::${it.fileName}" }.toMutableSet()
            co.optJSONArray("files")?.let { filesArr ->
              for (j in 0 until filesArr.length()) {
                val fo = filesArr.optJSONObject(j) ?: continue
                val id = fo.optString("identifier").trim()
                val fileName = fo.optString("fileName").trim()
                if (id.isBlank() || fileName.isBlank()) continue
                val fk = fileKey(name, id, fileName)
                remoteFileSignature.add(fk)
                val addedAt = fo.optLong("addedAt", 0L)
                val fDel = delFiles[fk] ?: 0L
                if (fDel >= addedAt && fDel > 0L) continue
                val pairKey = "$id::$fileName"
                if (pairKey !in existingFileKeys) {
                  val entity = CollectionFileEntity(
                    collectionId = targetCol.id,
                    identifier = id,
                    itemTitle = fo.optString("itemTitle", id),
                    fileName = fileName,
                    displayTitle = fo.optString("displayTitle", fileName.substringAfterLast('/')),
                    format = fo.optString("format", ""),
                    sizeBytes = fo.optLong("sizeBytes", 0L),
                    lengthSeconds = if (fo.has("lengthSeconds") && !fo.isNull("lengthSeconds")) fo.optDouble("lengthSeconds") else null,
                    thumbnailUrl = fo.optString("thumbnailUrl", FormatUtils.thumbnailUrlFor(id)),
                    addedAt = if (addedAt > 0L) addedAt else System.currentTimeMillis()
                  )
                  collectionDao.upsertCollectionFile(entity)
                  existingFiles.add(entity)
                  existingFileKeys.add(pairKey)
                  filesPulled++
                }
              }
            }
          }
        }

        // Persist updated tombstones
        writeTombstones(KEY_DEL_COLS, delCols)
        writeTombstones(KEY_DEL_ITEMS, delItems)
        writeTombstones(KEY_DEL_FILES, delFiles)
        writeTombstones(KEY_DEL_FAVS, delFavs)

        // Check whether merged local state contains additions not yet in remote vault
        val finalCols = collectionDao.getCollectionsSnapshot()
        val finalItems = collectionDao.getAllCollectionItemsSnapshot()
        val finalFiles = collectionDao.getAllCollectionFilesSnapshot()
        val finalFavs = favoriteDao.getAllSnapshot()

        val colNameById = finalCols.associate { it.id to it.name }
        if (finalCols.any { collectionKey(it.name) !in remoteColSignature }) localDiffersFromRemote = true
        if (finalItems.any { itemKey(colNameById[it.collectionId].orEmpty(), it.identifier) !in remoteItemSignature }) localDiffersFromRemote = true
        if (finalFiles.any { fileKey(colNameById[it.collectionId].orEmpty(), it.identifier, it.fileName) !in remoteFileSignature }) localDiffersFromRemote = true
        if (deletionsApplied > 0 && remotePayload != null) localDiffersFromRemote = true

        // 5) Re-encrypt and upload merged vault only if changes exist (or forced)
        var uploaded = false
        if (localDiffersFromRemote) {
          val payload = buildVaultPayloadJson(
            cols = finalCols,
            items = finalItems,
            files = finalFiles,
            favs = finalFavs,
            delCols = delCols,
            delItems = delItems,
            delFiles = delFiles,
            delFavs = delFavs
          )
          val encryptedEnvelope = CloudVaultCrypto.encrypt(
            plaintextJson = payload.toString(),
            accountId = accountId,
            s3AccessKey = accessKey,
            s3SecretKey = secretKey,
            customPassphrase = passphrase
          )
          uploadRemoteVaultEnvelope(
            bucketId = bucketId,
            envelopeJson = encryptedEnvelope,
            accessKey = accessKey,
            secretKey = secretKey
          )
          uploaded = true
        }

        // 6) Optionally sync public Archive.org Favorites too
        var pubPulled = 0
        var pubPushed = 0
        if (prefs.syncPublicFavorites && publicFavSyncAction != null) {
          when (val pubRes = publicFavSyncAction.invoke()) {
            is AppResult.Success -> {
              pubPulled = pubRes.data.first
              pubPushed = pubRes.data.second
            }
            else -> Unit
          }
        }

        val summary = VaultSyncSummary(
          collectionsPulled = colsPulled,
          itemsPulled = itemsPulled,
          filesPulled = filesPulled,
          favoritesPulled = favsPulled,
          deletionsApplied = deletionsApplied,
          uploadedVault = uploaded,
          publicFavoritesPulled = pubPulled,
          publicFavoritesPushed = pubPushed,
          totalCollections = finalCols.size,
          totalFavorites = finalFavs.size
        )
        settingsDataStore.setLastSyncStatus(
          ts = System.currentTimeMillis(),
          summary = summary.toShortLabel(),
          error = ""
        )
        summary
      }.onFailure { err ->
        val cleanMsg = err.message?.take(180)?.ifBlank { "Sync failed." } ?: "Sync failed."
        settingsDataStore.setLastSyncStatus(
          ts = 0L,
          summary = "",
          error = cleanMsg
        )
      }
    }
  }

  private fun mergeTombstoneMap(target: MutableMap<String, Long>, remoteObj: JSONObject?): Boolean {
    if (remoteObj == null) return false
    var changed = false
    val keys = remoteObj.keys()
    while (keys.hasNext()) {
      val k = keys.next()
      val rVal = remoteObj.optLong(k, 0L)
      val lVal = target[k] ?: 0L
      if (rVal > lVal) {
        target[k] = rVal
        changed = true
      }
    }
    return changed
  }

  private fun buildVaultPayloadJson(
    cols: List<CollectionEntity>,
    items: List<CollectionItemEntity>,
    files: List<CollectionFileEntity>,
    favs: List<FavoriteEntity>,
    delCols: Map<String, Long>,
    delItems: Map<String, Long>,
    delFiles: Map<String, Long>,
    delFavs: Map<String, Long>
  ): JSONObject {
    val itemsByCol = items.groupBy { it.collectionId }
    val filesByCol = files.groupBy { it.collectionId }

    val colsArr = JSONArray()
    cols.forEach { c ->
      val colObj = JSONObject()
        .put("name", c.name)
        .put("description", c.description)
        .put("coverUrl", c.coverUrl ?: "")
        .put("createdAt", c.createdAt)

      val iArr = JSONArray()
      itemsByCol[c.id].orEmpty().forEach { item ->
        iArr.put(
          JSONObject()
            .put("identifier", item.identifier)
            .put("title", item.title)
            .put("creator", item.creator)
            .put("mediaType", item.mediaType)
            .put("date", item.date)
            .put("primaryFormat", item.primaryFormat)
            .put("thumbnailUrl", item.thumbnailUrl)
            .put("sortOrder", item.sortOrder)
            .put("addedAt", item.addedAt)
        )
      }
      colObj.put("items", iArr)

      val fArr = JSONArray()
      filesByCol[c.id].orEmpty().forEach { f ->
        val fObj = JSONObject()
          .put("identifier", f.identifier)
          .put("itemTitle", f.itemTitle)
          .put("fileName", f.fileName)
          .put("displayTitle", f.displayTitle)
          .put("format", f.format)
          .put("sizeBytes", f.sizeBytes)
          .put("thumbnailUrl", f.thumbnailUrl)
          .put("addedAt", f.addedAt)
        if (f.lengthSeconds != null) fObj.put("lengthSeconds", f.lengthSeconds)
        fArr.put(fObj)
      }
      colObj.put("files", fArr)
      colsArr.put(colObj)
    }

    val favsArr = JSONArray()
    favs.forEach { f ->
      favsArr.put(
        JSONObject()
          .put("identifier", f.identifier)
          .put("title", f.title)
          .put("creator", f.creator)
          .put("mediaType", f.mediaType)
          .put("date", f.date)
          .put("primaryFormat", f.primaryFormat)
          .put("thumbnailUrl", f.thumbnailUrl)
          .put("addedAt", f.addedAt)
      )
    }

    fun mapToJson(map: Map<String, Long>): JSONObject = JSONObject().apply {
      map.forEach { (k, v) -> put(k, v) }
    }

    return JSONObject()
      .put("schemaVersion", 1)
      .put("updatedAt", System.currentTimeMillis())
      .put("collections", colsArr)
      .put("favorites", favsArr)
      .put("delCols", mapToJson(delCols))
      .put("delItems", mapToJson(delItems))
      .put("delFiles", mapToJson(delFiles))
      .put("delFavs", mapToJson(delFavs))
  }

  private fun fetchRemoteVaultEnvelope(bucketId: String): String? {
    val url = "https://archive.org/download/$bucketId/${CloudVaultCrypto.VAULT_FILE_NAME}"
    val cookie = authManager.getEncryptedCookieHeader()
    val req = Request.Builder()
      .url(url)
      .cacheControl(CacheControl.FORCE_NETWORK)
      .apply { if (!cookie.isNullOrBlank()) header("Cookie", cookie) }
      .build()
    okHttpClient.newCall(req).execute().use { response ->
      if (response.code == 404) return null
      if (!response.isSuccessful) {
        throw IOException("Failed to reach cloud vault (HTTP ${response.code}).")
      }
      val body = response.body?.string().orEmpty().trim()
      return body.takeIf { it.isNotBlank() && it.startsWith("{") }
    }
  }

  private fun uploadRemoteVaultEnvelope(
    bucketId: String,
    envelopeJson: String,
    accessKey: String,
    secretKey: String
  ) {
    val url = "https://s3.us.archive.org/$bucketId/${CloudVaultCrypto.VAULT_FILE_NAME}"
    val body = envelopeJson.toRequestBody("application/octet-stream".toMediaType())
    val req = Request.Builder()
      .url(url)
      .header("Authorization", "LOW ${accessKey.trim()}:${secretKey.trim()}")
      .header("x-archive-auto-make-bucket", "1")
      .header("x-archive-ignore-preexisting-bucket", "1")
      .header("x-archive-meta-mediatype", "data")
      .header("x-archive-meta-noindex", "true")
      .header("x-archive-queue-derive", "0")
      .header("x-archive-meta-title", "Librix Sync Vault")
      .put(body)
      .build()
    okHttpClient.newCall(req).execute().use { response ->
      if (!response.isSuccessful) {
        if (response.code == 401 || response.code == 403) {
          throw IOException("S3 credentials were rejected (HTTP ${response.code}). Re-import your S3 keys in Upload.")
        }
        throw IOException("Failed to save encrypted vault (HTTP ${response.code}).")
      }
    }
  }

  companion object {
    private const val KEY_DEL_COLS = "del_cols"
    private const val KEY_DEL_ITEMS = "del_items"
    private const val KEY_DEL_FILES = "del_files"
    private const val KEY_DEL_FAVS = "del_favs"
    private const val MAX_TOMBSTONES = 500
  }
}
