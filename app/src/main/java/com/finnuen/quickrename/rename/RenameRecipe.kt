package com.finnuen.quickrename.rename

/** What the recipe does to the editable part of a name, once the text edits have run. */
enum class CaseMode { KEEP, UPPER, LOWER, TITLE }

enum class SpaceMode { KEEP, TRIM, COLLAPSE, UNDERSCORE, REMOVE }

/**
 * How the list is ordered for numbering. MANUAL is the state after a drag and is never
 * saved: a sort is a one-time action, and the next sort (or drag) replaces it.
 */
enum class SortMode { NAME_ASC, NAME_DESC, DATE_ASC, DATE_DESC, SIZE_ASC, SIZE_DESC, MANUAL }

data class Numbering(
  val enabled: Boolean = false,
  /** Zero-padding width: 3 turns 1 into 001. */
  val digits: Int = 1,
  val start: Int = 1,
  val step: Int = 1,
  val atEnd: Boolean = false,
  val separator: String = "_",
) {
  fun format(index: Int): String =
    (start + index * step).toString().padStart(digits.coerceIn(1, 6), '0')
}

/**
 * The whole recipe. Defaults do nothing: every field is empty and numbering is off, so a
 * newly picked set previews its own names until the user asks for a change.
 *
 * `showFormat` is the "format is counted too" switch. Off, the extension is split off and
 * re-appended untouched. On, the whole name is editable, which is how a find/replace can
 * turn `.zip` into `.cbz` — but it also means the extension is no longer protected.
 */
data class RenameRecipe(
  val clearName: Boolean = false,
  val prefix: String = "",
  val suffix: String = "",
  val find: String = "",
  val replace: String = "",
  val regex: Boolean = false,
  val caseSensitive: Boolean = false,
  val deleteWords: List<String> = emptyList(),
  val numbering: Numbering = Numbering(),
  val showFormat: Boolean = false,
  val caseMode: CaseMode = CaseMode.KEEP,
  val spaceMode: SpaceMode = SpaceMode.KEEP,
) {
  val isEmpty: Boolean
    get() = !clearName && prefix.isEmpty() && suffix.isEmpty() && find.isEmpty() &&
      deleteWords.isEmpty() && !numbering.enabled && caseMode == CaseMode.KEEP &&
      spaceMode == SpaceMode.KEEP
}
