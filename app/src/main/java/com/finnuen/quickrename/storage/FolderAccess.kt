package com.finnuen.quickrename.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import com.finnuen.quickrename.rename.PlanFile
import com.finnuen.quickrename.util.AppLog

class FolderException(message: String, cause: Throwable? = null) : Exception(message, cause)

data class Renamed(val uri: Uri, val name: String)

/**
 * Everything that touches the folder the user picked, through the Storage Access Framework.
 * No storage permission is requested anywhere: the tree permission the picker returns is
 * the whole authority the app has, and it can only reach the folders the user chose.
 */
class FolderAccess(private val context: Context) {

  private val resolver get() = context.contentResolver

  fun pickerIntent(): Intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
    addFlags(
      Intent.FLAG_GRANT_READ_URI_PERMISSION or
        Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
        Intent.FLAG_GRANT_PREFIX_URI_PERMISSION,
    )
  }

  /** Keeps the grant across reboots; without it a recent folder is a dead entry. */
  fun takePermission(treeUri: Uri) {
    try {
      resolver.takePersistableUriPermission(
        treeUri,
        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
      )
    } catch (e: SecurityException) {
      AppLog.record(context, "The folder picker did not grant persistent access", e)
    }
  }

  fun folderName(treeUri: Uri): String {
    val docUri = DocumentsContract.buildDocumentUriUsingTree(
      treeUri,
      DocumentsContract.getTreeDocumentId(treeUri),
    )
    return nameOf(docUri) ?: "Folder"
  }

  fun rootId(treeUri: Uri): String? =
    runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()

  fun nameOf(uri: Uri): String? = runCatching {
    resolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
      ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
  }.getOrNull()

  /**
   * The children of [directoryId] keyed by display name, in one query. Undo works this way
   * because a document URI is not stable across a rename, and because a folder with a
   * thousand files must be read once rather than once per file.
   */
  fun children(treeUri: Uri, directoryId: String): Map<String, Renamed> {
    val out = LinkedHashMap<String, Renamed>()
    runCatching {
      val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, directoryId)
      resolver.query(
        children,
        arrayOf(
          DocumentsContract.Document.COLUMN_DOCUMENT_ID,
          DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        ),
        null,
        null,
        null,
      )?.use { cursor ->
        while (cursor.moveToNext()) {
          val id = cursor.getString(0) ?: continue
          val name = cursor.getString(1) ?: continue
          out[name] = Renamed(DocumentsContract.buildDocumentUriUsingTree(treeUri, id), name)
        }
      }
    }
    return out
  }

  /** The provider's document id for a document URI, used to list a folder the user opens. */
  fun documentId(uri: Uri): String? = runCatching { DocumentsContract.getDocumentId(uri) }.getOrNull()

  /**
   * One level of [directoryId]: its files and subfolders. Navigation replaces the old
   * "include subfolders" walk — a folder is opened, not recursed into.
   */
  fun list(treeUri: Uri, directoryId: String, showHidden: Boolean): List<PlanFile> {
    val out = mutableListOf<PlanFile>()
    val children = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, directoryId)
    val cursor = resolver.query(children, PROJECTION, null, null, null)
      ?: throw FolderException("That folder could not be read")
    cursor.use { c ->
      while (c.moveToNext()) {
        val id = c.getString(0) ?: continue
        val name = c.getString(1) ?: continue
        if (!showHidden && name.startsWith(".")) continue
        out += PlanFile(
          // A document id ("primary:Download/x/a.txt") is not a URI. Renaming needs the
          // document URI built through the tree that was granted, or the provider
          // rejects it with an authority error.
          id = DocumentsContract.buildDocumentUriUsingTree(treeUri, id).toString(),
          parentId = directoryId,
          fullName = name,
          size = c.getLong(3),
          lastModified = c.getLong(4),
          isDirectory = c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR,
        )
      }
    }
    return out
  }

  /** Throws [FolderException] with the provider's own words when it refuses. */
  fun rename(uri: Uri, newName: String): Renamed {
    val renamed = try {
      DocumentsContract.renameDocument(resolver, uri, newName)
    } catch (e: Exception) {
      throw FolderException(e.message ?: "The folder refused the rename", e)
    } ?: throw FolderException("The folder refused to rename to \"$newName\"")
    // Some providers quietly dedupe a colliding name ("photo (1).jpg"). The name the file
    // actually got is what Undo and the result report must use.
    return Renamed(renamed, nameOf(renamed) ?: newName)
  }

  fun log(message: String, error: Throwable? = null) = AppLog.record(context, message, error)

  private companion object {
    val PROJECTION = arrayOf(
      DocumentsContract.Document.COLUMN_DOCUMENT_ID,
      DocumentsContract.Document.COLUMN_DISPLAY_NAME,
      DocumentsContract.Document.COLUMN_MIME_TYPE,
      DocumentsContract.Document.COLUMN_SIZE,
      DocumentsContract.Document.COLUMN_LAST_MODIFIED,
    )
  }
}
