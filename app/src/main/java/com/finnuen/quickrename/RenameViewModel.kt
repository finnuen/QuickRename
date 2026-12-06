package com.finnuen.quickrename

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.finnuen.quickrename.data.BatchItem
import com.finnuen.quickrename.data.FolderRef
import com.finnuen.quickrename.data.Prefs
import com.finnuen.quickrename.data.RenameBatch
import com.finnuen.quickrename.rename.FileName
import com.finnuen.quickrename.rename.PlanFile
import com.finnuen.quickrename.rename.PlanRow
import com.finnuen.quickrename.rename.RenamePlanner
import com.finnuen.quickrename.rename.RenameRecipe
import com.finnuen.quickrename.rename.SortMode
import com.finnuen.quickrename.storage.ApplyTarget
import com.finnuen.quickrename.storage.BatchResult
import com.finnuen.quickrename.storage.BatchRunner
import com.finnuen.quickrename.storage.FolderAccess
import com.finnuen.quickrename.storage.ItemFailure
import com.finnuen.quickrename.ui.ThemeMode
import com.finnuen.quickrename.update.UpdateCheck
import com.finnuen.quickrename.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class BatchOutcome(val renamed: Int, val failures: List<ItemFailure>, val undone: Boolean = false)

/**
 * All screen state, in one place. The screen composes from these fields; the rename rules
 * themselves live in `rename/` and are pure, so this class only connects storage, settings
 * and the engine.
 */
class RenameViewModel(app: Application) : AndroidViewModel(app) {

  private val prefs = Prefs(app)
  private val folders = FolderAccess(app)
  private val runner = BatchRunner(folders)

  var themeMode by mutableStateOf(prefs.themeMode)
    private set

  var recipe by mutableStateOf(prefs.recipe)
    private set

  var savedWords by mutableStateOf(prefs.savedWords)
    private set

  var recentFolders by mutableStateOf(prefs.recentFolders)
    private set

  var folder by mutableStateOf<FolderRef?>(prefs.lastFolder)
    private set

  var files by mutableStateOf<List<PlanFile>>(emptyList())
    private set

  /** Display order of [files]; numbering follows it, so a drag changes the numbers. */
  var order by mutableStateOf<List<String>>(emptyList())
    private set

  var selected by mutableStateOf<Set<String>>(emptySet())
    private set

  var sortMode by mutableStateOf(SortMode.NAME_ASC)
    private set

  var includeSubfolders by mutableStateOf(false)
    private set

  var showHidden by mutableStateOf(false)
    private set

  var loading by mutableStateOf(false)
    private set

  var applying by mutableStateOf(false)
    private set

  var progress by mutableStateOf(0f)
    private set

  var splitRatio by mutableStateOf(prefs.splitRatio)
    private set

  var toolsCollapsed by mutableStateOf(prefs.toolsCollapsed)
    private set

  var message by mutableStateOf<String?>(null)
  var outcome by mutableStateOf<BatchOutcome?>(null)

  var updateVersion by mutableStateOf<String?>(null)
    private set
  var checkingUpdate by mutableStateOf(false)
    private set

  /** The batch that was interrupted, or the last finished one, whichever Undo would use. */
  var pendingBatch by mutableStateOf(prefs.pendingBatch)
    private set
  var lastBatch by mutableStateOf(prefs.lastBatch)
    private set

  val version: String = BuildConfig.VERSION_NAME

  val rows: List<PlanRow> by derivedStateOf {
    val byId = files.associateBy { it.id }
    RenamePlanner.plan(recipe, order.mapNotNull { byId[it] }, selected)
  }

  val activeCount: Int by derivedStateOf { rows.count { it.active } }

  val blockedCount: Int by derivedStateOf {
    rows.count { it.selected && it.problem != null && !it.unchanged }
  }

  init {
    folder?.let { refresh(selectAll = true) }
    maybeCheckUpdates()
  }

  // --- folder -------------------------------------------------------------------------

  fun chooseFolder(uri: Uri) {
    folders.takePermission(uri)
    val name = runCatching { folders.folderName(uri) }.getOrDefault("Folder")
    openFolder(FolderRef(uri.toString(), name))
  }

  fun openRecent(ref: FolderRef) = openFolder(ref)

  private fun openFolder(ref: FolderRef) {
    folder = ref
    prefs.lastFolder = ref
    prefs.addRecent(ref)
    recentFolders = prefs.recentFolders
    sortMode = SortMode.NAME_ASC
    refresh(selectAll = true)
  }

  fun refreshFolder() = refresh(selectAll = false)

  fun clearList() {
    folder = null
    files = emptyList()
    order = emptyList()
    selected = emptySet()
    prefs.lastFolder = null
  }

  fun forgetRecent(uri: String) {
    prefs.removeRecent(uri)
    recentFolders = prefs.recentFolders
  }

  private fun refresh(selectAll: Boolean) {
    val ref = folder ?: return
    viewModelScope.launch {
      loading = true
      val result = runCatching {
        withContext(Dispatchers.IO) {
          folders.list(Uri.parse(ref.uri), includeSubfolders, showHidden)
        }
      }
      loading = false
      result.onSuccess { list ->
        files = list
        val ids = list.map { it.id }.toSet()
        order = when (sortMode) {
          SortMode.MANUAL -> {
            val kept = order.filter { it in ids }
            kept + list.map { it.id }.filter { it !in kept }
          }
          else -> sortedIds(list, sortMode)
        }
        selected = if (selectAll) ids else selected intersect ids
        if (list.isEmpty()) message = "That folder has no files to rename"
      }.onFailure { error ->
        AppLog.record(getApplication(), "Could not read ${ref.uri}", error)
        message = error.message ?: "Could not read that folder"
        if (error is SecurityException) {
          folder = null
          prefs.lastFolder = null
          prefs.removeRecent(ref.uri)
          recentFolders = prefs.recentFolders
        }
      }
    }
  }

  fun updateIncludeSubfolders(value: Boolean) {
    if (includeSubfolders == value) return
    includeSubfolders = value
    refresh(selectAll = true)
  }

  fun updateShowHidden(value: Boolean) {
    if (showHidden == value) return
    showHidden = value
    refresh(selectAll = false)
  }

  // --- order and selection ------------------------------------------------------------

  fun applySort(mode: SortMode) {
    if (mode == SortMode.MANUAL) return
    sortMode = mode
    order = sortedIds(files, mode)
  }

  fun moveRow(from: Int, to: Int) {
    if (from == to) return
    val mutable = order.toMutableList()
    if (from !in mutable.indices || to !in mutable.indices) return
    mutable.add(to, mutable.removeAt(from))
    order = mutable
    sortMode = SortMode.MANUAL
  }

  fun reorderTo(ids: List<String>) {
    if (ids.isEmpty()) return
    order = ids
    sortMode = SortMode.MANUAL
  }

  fun toggleSelected(id: String) {
    selected = if (id in selected) selected - id else selected + id
  }

  fun selectAll() {
    selected = files.map { it.id }.toSet()
  }

  fun clearSelection() {
    selected = emptySet()
  }

  /** Replaces the selection outright; the drag-select gesture commits each range this way. */
  fun setSelection(ids: Set<String>) {
    selected = ids
  }

  /**
   * Adds the 1-based positions in [positions] (the order shown in the list) to the selection.
   * Only ever adds, so a hand-made selection survives a range, exactly like the Select dialog.
   */
  fun addSelectionAt(positions: Set<Int>) {
    if (positions.isEmpty()) return
    val ids = positions.mapNotNull { rows.getOrNull(it - 1)?.file?.id }
    selected = selected + ids
  }

  private fun sortedIds(list: List<PlanFile>, mode: SortMode): List<String> = when (mode) {
    SortMode.NAME_ASC -> list.sortedWith { a, b -> FileName.naturalCompare(a.fullName, b.fullName) }
    SortMode.NAME_DESC -> list.sortedWith { a, b -> FileName.naturalCompare(b.fullName, a.fullName) }
    SortMode.DATE_ASC -> list.sortedWith(compareBy({ it.lastModified }, { it.fullName }))
    SortMode.DATE_DESC -> list.sortedWith(compareByDescending<PlanFile> { it.lastModified }.thenBy { it.fullName })
    SortMode.SIZE_ASC -> list.sortedWith(compareBy({ it.size }, { it.fullName }))
    SortMode.SIZE_DESC -> list.sortedWith(compareByDescending<PlanFile> { it.size }.thenBy { it.fullName })
    SortMode.MANUAL -> list
  }.map { it.id }

  // --- recipe -------------------------------------------------------------------------

  fun updateRecipe(change: (RenameRecipe) -> RenameRecipe) {
    recipe = change(recipe)
    prefs.recipe = recipe
  }

  fun resetRecipe() {
    recipe = RenameRecipe()
    prefs.recipe = recipe
  }

  // --- saved words --------------------------------------------------------------------

  fun addSavedWord(word: String) {
    val trimmed = word.trim()
    if (trimmed.isEmpty()) return
    savedWords = (savedWords + trimmed).distinct()
    prefs.savedWords = savedWords
  }

  fun replaceSavedWord(old: String, new: String) {
    val trimmed = new.trim()
    if (trimmed.isEmpty()) return
    savedWords = savedWords.map { if (it == old) trimmed else it }.distinct()
    prefs.savedWords = savedWords
  }

  fun removeSavedWord(word: String) {
    savedWords = savedWords - word
    prefs.savedWords = savedWords
  }

  // --- appearance and split -----------------------------------------------------------

  fun setTheme(mode: ThemeMode) {
    themeMode = mode
    prefs.themeMode = mode
  }

  fun setSplit(ratio: Float) {
    splitRatio = ratio.coerceIn(MIN_SPLIT, MAX_SPLIT)
  }

  fun commitSplit() {
    prefs.splitRatio = splitRatio
  }

  fun toggleToolsCollapsed() {
    toolsCollapsed = !toolsCollapsed
    prefs.toolsCollapsed = toolsCollapsed
  }

  // --- rename and undo ----------------------------------------------------------------

  fun renameSelected() {
    if (applying) return
    val ref = folder ?: return
    val active = rows.filter { it.active }
    if (active.isEmpty()) return

    val targets = active.map {
      ApplyTarget(Uri.parse(it.file.id), it.file.parentId, it.file.fullName, it.target)
    }
    val planned = RenameBatch(
      folderUri = ref.uri,
      startedAt = System.currentTimeMillis(),
      finished = false,
      items = targets.map { BatchItem(it.parentId, it.fromName, it.toName) },
    )
    // Recorded before the first rename: if the app dies mid-batch, the next launch can
    // still put the folder back.
    prefs.pendingBatch = planned
    pendingBatch = planned

    viewModelScope.launch {
      applying = true
      progress = 0f
      val result = runCatching {
        withContext(Dispatchers.IO) {
          runner.apply(targets) { done, total ->
            withContext(Dispatchers.Main) {
              progress = if (total == 0) 0f else done.toFloat() / total
            }
          }
        }
      }.getOrElse { error ->
        AppLog.record(getApplication(), "The rename batch failed", error)
        BatchResult(emptyList(), listOf(ItemFailure("batch", error.message ?: "The batch failed")))
      }
      applying = false

      prefs.pendingBatch = null
      pendingBatch = null
      if (result.items.isNotEmpty()) {
        val finished = RenameBatch(ref.uri, planned.startedAt, true, result.items)
        prefs.lastBatch = finished
        lastBatch = finished
      }
      outcome = BatchOutcome(result.items.size, result.failures)
      refresh(selectAll = true)
    }
  }

  fun undoBatch(batch: RenameBatch) {
    if (applying) return
    viewModelScope.launch {
      applying = true
      progress = 0f
      val result = runCatching {
        withContext(Dispatchers.IO) {
          runner.undo(Uri.parse(batch.folderUri), batch.items) { done, total ->
            withContext(Dispatchers.Main) {
              progress = if (total == 0) 0f else done.toFloat() / total
            }
          }
        }
      }.getOrElse { error ->
        AppLog.record(getApplication(), "Undo failed", error)
        BatchResult(emptyList(), listOf(ItemFailure("undo", error.message ?: "Undo failed")))
      }
      applying = false

      if (batch.finished) {
        prefs.lastBatch = null
        lastBatch = null
      } else {
        prefs.pendingBatch = null
        pendingBatch = null
      }
      outcome = BatchOutcome(result.items.size, result.failures, undone = true)
      refresh(selectAll = false)
    }
  }

  fun undoLast() {
    (pendingBatch ?: lastBatch)?.let { undoBatch(it) }
  }

  fun dismissPending() {
    prefs.pendingBatch = null
    pendingBatch = null
  }

  // --- update check -------------------------------------------------------------------

  fun checkForUpdates(manual: Boolean) {
    if (checkingUpdate) return
    viewModelScope.launch {
      checkingUpdate = true
      val latest = withContext(Dispatchers.IO) { UpdateCheck.latestVersion() }
      checkingUpdate = false
      if (latest == null) {
        if (manual) message = "Could not reach GitHub"
        return@launch
      }
      if (UpdateCheck.isNewer(latest, version)) {
        updateVersion = latest
        if (manual) message = "Version $latest is available"
      } else if (manual) {
        message = "You are on the newest version"
      }
    }
  }

  fun dismissUpdate() {
    updateVersion = null
  }

  private fun maybeCheckUpdates() {
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      if (now - prefs.lastUpdateCheck < DAY) return@launch
      prefs.lastUpdateCheck = now
      val latest = withContext(Dispatchers.IO) { UpdateCheck.latestVersion() } ?: return@launch
      if (UpdateCheck.isNewer(latest, version)) updateVersion = latest
    }
  }

  fun consumeMessage() {
    message = null
  }

  fun consumeOutcome() {
    outcome = null
  }

  private companion object {
    const val DAY = 24L * 60L * 60L * 1000L
    const val MIN_SPLIT = 0.28f
    const val MAX_SPLIT = 0.80f
  }
}
