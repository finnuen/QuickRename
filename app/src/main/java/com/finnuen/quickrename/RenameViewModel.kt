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

/** A selection is one kind only: files or folders, never a mix. */
enum class SelectionKind { NONE, FILES, FOLDERS }

private data class NavEntry(val directoryId: String, val name: String)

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

  /** The folder whose entries are listed; the picked folder starts as the workspace root. */
  var currentDirId by mutableStateOf<String?>(null)
    private set
  var currentDirName by mutableStateOf("")
    private set
  private var pathStack by mutableStateOf<List<NavEntry>>(emptyList())

  val canGoUp: Boolean get() = pathStack.isNotEmpty()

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

  /** What the ticked rows are: files, folders, or nothing yet. Never a mix. */
  val selectionKind: SelectionKind by derivedStateOf {
    val chosen = rows.filter { it.file.id in selected }
    when {
      chosen.isEmpty() -> SelectionKind.NONE
      chosen.any { it.file.isDirectory } -> SelectionKind.FOLDERS
      else -> SelectionKind.FILES
    }
  }

  /** The kind the Select dialog works on: folders once a folder is ticked, files otherwise. */
  val activeKind: SelectionKind
    get() = when {
      selectionKind == SelectionKind.FOLDERS -> SelectionKind.FOLDERS
      selectionKind == SelectionKind.FILES -> SelectionKind.FILES
      rows.isNotEmpty() && rows.none { !it.file.isDirectory } -> SelectionKind.FOLDERS
      else -> SelectionKind.FILES
    }

  /** Rows of one kind in the shown order; their 1-based index is the number beside the row. */
  fun kindRows(kind: SelectionKind): List<PlanRow> = rows.filter {
    (kind == SelectionKind.FOLDERS) == it.file.isDirectory
  }

  val activeTotal: Int by derivedStateOf { kindRows(activeKind).size }

  /**
   * Both kinds can be ticked while nothing is selected. The first tick locks the kind: the
   * other kind stays listed (folders still open when tapped) but its checkbox is disabled.
   */
  fun isSelectable(file: PlanFile): Boolean {
    val kind = selectionKind
    return kind == SelectionKind.NONE || (kind == SelectionKind.FOLDERS) == file.isDirectory
  }

  init {
    folder?.let { openFolder(it) }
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
    currentDirId = folders.rootId(Uri.parse(ref.uri))
    currentDirName = ref.name
    pathStack = emptyList()
    selected = emptySet()
    order = emptyList()
    refresh(selectAll = false)
  }

  /** Opens a subfolder: the list becomes its contents, and the selection starts empty. */
  fun enterFolder(row: PlanFile) {
    if (!row.isDirectory) return
    val parent = currentDirId ?: return
    val id = folders.documentId(Uri.parse(row.id)) ?: return
    pathStack = pathStack + NavEntry(parent, currentDirName)
    currentDirId = id
    currentDirName = row.fullName
    selected = emptySet()
    order = emptyList()
    refresh(selectAll = false)
  }

  fun goUp() {
    val previous = pathStack.lastOrNull() ?: return
    pathStack = pathStack.dropLast(1)
    currentDirId = previous.directoryId
    currentDirName = previous.name
    selected = emptySet()
    order = emptyList()
    refresh(selectAll = false)
  }

  fun refreshFolder() = refresh(selectAll = false)

  fun clearList() {
    folder = null
    currentDirId = null
    currentDirName = ""
    pathStack = emptyList()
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
    val directory = currentDirId ?: return
    viewModelScope.launch {
      loading = true
      val result = runCatching {
        withContext(Dispatchers.IO) {
          folders.list(Uri.parse(ref.uri), directory, showHidden)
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
      }.onFailure { error ->
        AppLog.record(getApplication(), "Could not read ${ref.uri}/$directory", error)
        message = error.message ?: "Could not read that folder"
        if (error is SecurityException) {
          folder = null
          currentDirId = null
          currentDirName = ""
          pathStack = emptyList()
          prefs.lastFolder = null
          prefs.removeRecent(ref.uri)
          recentFolders = prefs.recentFolders
        }
      }
    }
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
    val row = rows.firstOrNull { it.file.id == id } ?: return
    if (!isSelectable(row.file)) return
    selected = if (id in selected) selected - id else selected + id
  }

  /** Selects every row of the active kind: all files, or all folders once a folder is ticked. */
  fun selectAll() {
    selected = kindRows(activeKind).map { it.file.id }.toSet()
  }

  /** Selects the odd (1st, 3rd, …) or even (2nd, 4th, …) numbered rows of the active kind. */
  fun selectParity(odd: Boolean) {
    val entries = kindRows(activeKind)
    if (entries.isEmpty()) return
    selected = entries.filterIndexed { index, _ -> (index % 2 == 0) == odd }
      .map { it.file.id }
      .toSet()
  }

  fun clearSelection() {
    selected = emptySet()
  }

  /** Replaces the selection outright; the drag-select gesture commits each range this way. */
  fun setSelection(ids: Set<String>) {
    selected = ids
  }

  /**
   * Adds the 1-based positions in [positions] among the rows of the active kind — the same
   * numbers shown beside the checkboxes. Only ever adds, so a hand-made selection survives a
   * range, exactly like the Select dialog.
   */
  fun addSelectionAt(positions: Set<Int>) {
    if (positions.isEmpty()) return
    val entries = kindRows(activeKind)
    val ids = positions.mapNotNull { entries.getOrNull(it - 1)?.file?.id }
    selected = selected + ids
  }

  private fun sortedIds(list: List<PlanFile>, mode: SortMode): List<String> = when (mode) {
    SortMode.NAME_ASC -> list.sortedWith { a, b ->
      if (a.isDirectory != b.isDirectory) {
        if (a.isDirectory) -1 else 1
      } else {
        FileName.naturalCompare(a.fullName, b.fullName)
      }
    }
    SortMode.NAME_DESC -> list.sortedWith { a, b ->
      if (a.isDirectory != b.isDirectory) {
        if (a.isDirectory) -1 else 1
      } else {
        FileName.naturalCompare(b.fullName, a.fullName)
      }
    }
    SortMode.DATE_ASC -> list.sortedWith(
      compareByDescending<PlanFile> { it.isDirectory }.thenBy { it.lastModified }.thenBy { it.fullName },
    )
    SortMode.DATE_DESC -> list.sortedWith(
      compareByDescending<PlanFile> { it.isDirectory }.thenByDescending { it.lastModified }.thenBy { it.fullName },
    )
    SortMode.SIZE_ASC -> list.sortedWith(
      compareByDescending<PlanFile> { it.isDirectory }.thenBy { it.size }.thenBy { it.fullName },
    )
    SortMode.SIZE_DESC -> list.sortedWith(
      compareByDescending<PlanFile> { it.isDirectory }.thenByDescending { it.size }.thenBy { it.fullName },
    )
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
      refresh(selectAll = false)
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
