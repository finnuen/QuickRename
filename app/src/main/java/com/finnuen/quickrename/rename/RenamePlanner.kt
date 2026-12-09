package com.finnuen.quickrename.rename

import java.util.Locale

/** One file or folder as the list sees it; `id` is the provider's document id, stable across a rename. */
data class PlanFile(
  val id: String,
  val parentId: String,
  val fullName: String,
  val size: Long = 0,
  val lastModified: Long = 0,
  /** Folders can be renamed too; the engine treats the whole name as the base. */
  val isDirectory: Boolean = false,
)

/**
 * A file and what the recipe would call it. `problem` is set for a name that cannot be used
 * or that collides with something already in the folder; `unchanged` means the recipe
 * leaves the name alone, so the row is shown but never renamed.
 */
data class PlanRow(
  val file: PlanFile,
  val selected: Boolean,
  val number: Int?,
  val target: String,
  val problem: String?,
  val unchanged: Boolean,
) {
  val active: Boolean get() = selected && problem == null && !unchanged
}

object RenamePlanner {

  /**
   * Numbers only the selected files, in list order, so renumbering a subset does not leave
   * gaps. A conflicting row keeps its number so the remaining preview does not jump around
   * when the user unselects it.
   */
  fun plan(recipe: RenameRecipe, files: List<PlanFile>, selected: Set<String>): List<PlanRow> {
    val indexById = HashMap<String, Int>()
    var counter = 0
    for (file in files) {
      if (file.id in selected) indexById[file.id] = counter++
    }

    val rows = files.map { file ->
      val index = indexById[file.id]
      val built = RenameEngine.buildName(
        recipe,
        NameSource(file.fullName, file.lastModified, file.isDirectory),
        index,
      )
      PlanRow(
        file = file,
        selected = file.id in selected,
        number = if (recipe.numbering.enabled) index else null,
        target = built.name,
        problem = built.problem,
        unchanged = built.name == file.fullName,
      )
    }

    val problems = rows.map { it.problem }.toMutableList()

    // A name that already exists can still be free: the file holding it may itself be
    // renamed away in this same batch. Anything else is a conflict the user must resolve.
    val currentKey = { parent: String, name: String -> parent + '\u0000' + name.lowercase(Locale.ROOT) }
    val current = HashMap<String, PlanFile>()
    for (row in rows) current[currentKey(row.file.parentId, row.file.fullName)] = row.file

    for ((i, row) in rows.withIndex()) {
      if (!row.selected || row.unchanged || problems[i] != null) continue
      val holder = current[currentKey(row.file.parentId, row.target)] ?: continue
      if (holder.id == row.file.id) continue // case-only rename of itself
      val holderRow = rows.firstOrNull { it.file.id == holder.id }
      val holderMoves = holderRow != null &&
        holderRow.selected && holderRow.problem == null && !holderRow.unchanged
      if (!holderMoves) problems[i] = "Already in this folder: ${holder.fullName}"
    }

    val groups = HashMap<String, MutableList<Int>>()
    for ((i, row) in rows.withIndex()) {
      if (!row.selected || row.unchanged || problems[i] != null) continue
      groups.getOrPut(currentKey(row.file.parentId, row.target)) { mutableListOf() }.add(i)
    }
    for (group in groups.values) {
      if (group.size < 2) continue
      for (i in group) problems[i] = "Another file is renamed to the same name"
    }

    return rows.mapIndexed { i, row -> row.copy(problem = problems[i]) }
  }
}
