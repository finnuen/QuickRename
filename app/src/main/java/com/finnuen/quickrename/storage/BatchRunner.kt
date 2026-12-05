package com.finnuen.quickrename.storage

import android.net.Uri
import com.finnuen.quickrename.data.BatchItem
import com.finnuen.quickrename.rename.Move
import com.finnuen.quickrename.rename.TempPlanner

data class ApplyTarget(
  val docUri: Uri,
  val parentId: String,
  val fromName: String,
  val toName: String,
)

data class ItemFailure(val name: String, val reason: String)

data class BatchResult(
  val items: List<BatchItem>,
  val failures: List<ItemFailure>,
)

/**
 * Runs a batch of renames, and the reverse batch that Undo needs.
 *
 * Two-phase: a rename whose target is still held by another file in the same batch (a
 * swap, a chain, or a case-only rename) first moves to a temporary name, so no step ever
 * overwrites a file that has not moved yet. The temporary name starts with `~qrtmp`, which
 * no real file uses; one left behind by a crash is visible in the list rather than hidden.
 *
 * A failure does not abort the batch: the rest still rename, the result lists what failed,
 * and Undo reverses whatever succeeded. That is kinder than a rollback that can fail too.
 */
class BatchRunner(private val folder: FolderAccess) {

  suspend fun apply(
    targets: List<ApplyTarget>,
    onProgress: suspend (done: Int, total: Int) -> Unit = { _, _ -> },
  ): BatchResult {
    val work = targets.map {
      Work(it.docUri, it.parentId, it.fromName, it.toName)
    }
    return execute(work, onProgress)
  }

  suspend fun undo(
    treeUri: Uri,
    items: List<BatchItem>,
    onProgress: suspend (done: Int, total: Int) -> Unit = { _, _ -> },
  ): BatchResult {
    val failures = mutableListOf<ItemFailure>()
    val work = mutableListOf<Work>()
    val listings = HashMap<String, Map<String, Renamed>>()
    fun namesIn(parentId: String): Map<String, Renamed> =
      listings.getOrPut(parentId) { folder.children(treeUri, parentId) }

    // Newest first: the reverse of how they were applied, so a chain unwinds in order.
    for (item in items.asReversed()) {
      val names = namesIn(item.parentId)
      val renamed = names[item.toName]
      when {
        renamed != null -> work += Work(renamed.uri, item.parentId, item.toName, item.fromName)
        names.containsKey(item.fromName) -> Unit // never moved, or already back
        else -> failures += ItemFailure(item.toName, "File is gone")
      }
    }
    val result = execute(work, onProgress)
    return BatchResult(result.items, failures + result.failures)
  }

  private data class Work(
    val uri: Uri,
    val parentId: String,
    val from: String,
    val to: String,
  )

  private suspend fun execute(
    work: List<Work>,
    onProgress: suspend (done: Int, total: Int) -> Unit,
  ): BatchResult {
    val moves = work.map { Move(it.uri.toString(), it.parentId, it.from, it.to) }
    val needsTemp = TempPlanner.needsTemp(moves)
    val items = mutableListOf<BatchItem>()
    val failures = mutableListOf<ItemFailure>()

    for ((index, item) in work.withIndex()) {
      var uri = item.uri
      var temporary: Uri? = null
      try {
        if (needsTemp[index]) {
          val held = folder.rename(uri, tempName(index, item.to))
          uri = held.uri
          temporary = held.uri
        }
        val done = folder.rename(uri, item.to)
        items += BatchItem(item.parentId, item.from, done.name)
      } catch (e: Exception) {
        if (temporary != null) {
          runCatching { folder.rename(temporary, item.from) }
            .onFailure { folder.log("Could not put ${item.from} back after a failed rename", it) }
        }
        folder.log("Rename failed: ${item.from} -> ${item.to}", e)
        failures += ItemFailure(item.from, e.message ?: "Rename failed")
      }
      onProgress(index + 1, work.size)
    }
    return BatchResult(items, failures)
  }

  private fun tempName(index: Int, target: String): String {
    val ext = com.finnuen.quickrename.rename.FileName.split(target).ext
    return "~qrtmp${System.currentTimeMillis().toString(36)}_$index$ext"
  }
}
