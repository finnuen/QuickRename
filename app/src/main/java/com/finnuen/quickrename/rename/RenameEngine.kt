package com.finnuen.quickrename.rename

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class NameSource(
  val fullName: String,
  val lastModified: Long,
  /** A folder has no extension: the whole name is the body, and "Include the format" is moot. */
  val isDirectory: Boolean = false,
)

data class NameResult(val name: String, val problem: String? = null)

/**
 * Turns one file name into its new name. Pure: no Android types, no file system, so every
 * rule below is exercised by the unit tests instead of by a device.
 *
 * The order is fixed and matters:
 *   find/replace -> delete words -> clear -> case -> spaces -> prefix/suffix -> numbering
 *
 * The extension is split off first and re-appended last, so clearing the name, numbering
 * and case changes can never drop it. With `showFormat` on, find/replace and word deletion
 * also see the extension, which is how `.zip` becomes `.cbz`; the rest of the recipe still
 * works on the name body. Prefix and suffix are typed by the user and are never re-cased or
 * space-cleaned, so what appears in the field is what appears in the name.
 */
object RenameEngine {

  private val DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
  private val TIME = DateTimeFormatter.ofPattern("HH-mm-ss", Locale.US)
  private val TOKEN = Regex("\\{(date|time|name|ext)\\}", RegexOption.IGNORE_CASE)

  fun buildName(recipe: RenameRecipe, source: NameSource, index: Int?): NameResult {
    // A folder has no extension, so its whole name is the body and the format rules do not
    // apply; a dot inside a folder name is just part of the name.
    val offersFormat = recipe.showFormat && !source.isDirectory
    val original = if (source.isDirectory) {
      FileName.Parts(source.fullName, "")
    } else {
      FileName.split(source.fullName)
    }

    // The format switch widens what the text edits see, not what the recipe renames: with
    // it on, a replacement can rewrite ".jpg" into ".png" and the result is split again.
    var edited = if (offersFormat) source.fullName else original.base

    if (recipe.find.isNotEmpty()) {
      edited = try {
        applyFind(edited, recipe)
      } catch (e: IllegalArgumentException) {
        return NameResult(edited, "Invalid find pattern")
      }
    }

    for (word in recipe.deleteWords) {
      if (word.isEmpty()) continue
      edited = if (recipe.caseSensitive) edited.replace(word, "")
      else edited.replace(word, "", ignoreCase = true)
    }

    val parts = if (offersFormat) FileName.split(edited) else FileName.Parts(edited, original.ext)

    var text = if (recipe.clearName) "" else parts.base
    text = applyCase(text, recipe.caseMode)
    text = applySpaces(text, recipe.spaceMode)

    val instant = Instant.ofEpochMilli(source.lastModified).atZone(ZoneId.systemDefault())
    val tokens = mapOf(
      "date" to DATE.format(instant),
      "time" to TIME.format(instant),
      "name" to text,
      "ext" to parts.ext.removePrefix("."),
    )
    val prefix = expand(recipe.prefix, tokens)
    val suffix = expand(recipe.suffix, tokens)

    val number = if (recipe.numbering.enabled && index != null) recipe.numbering.format(index) else null
    var body = text
    if (number != null) {
      body = if (recipe.numbering.atEnd) join(body, number, recipe.numbering.separator)
      else join(number, body, recipe.numbering.separator)
    }

    var name = prefix + body + suffix + parts.ext
    name = name.trim()

    // Clearing the base and adding nothing back would leave a bare extension (".jpg"),
    // which is a dotfile rather than a name someone meant to give the file.
    if (name == parts.ext && parts.ext.isNotEmpty()) {
      return NameResult(name, "Name would be empty")
    }

    return NameResult(name, FileName.invalidReason(name))
  }

  private fun applyFind(text: String, recipe: RenameRecipe): String {
    if (recipe.regex) {
      val options = if (recipe.caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
      return Regex(recipe.find, options).replace(text, recipe.replace)
    }
    return if (recipe.caseSensitive) text.replace(recipe.find, recipe.replace)
    else text.replace(recipe.find, recipe.replace, ignoreCase = true)
  }

  private fun applyCase(text: String, mode: CaseMode): String = when (mode) {
    CaseMode.KEEP -> text
    CaseMode.UPPER -> text.uppercase(Locale.ROOT)
    CaseMode.LOWER -> text.lowercase(Locale.ROOT)
    CaseMode.TITLE -> titleCase(text)
  }

  private fun titleCase(text: String): String {
    val out = StringBuilder(text.length)
    var atWordStart = true
    for (ch in text) {
      out.append(if (atWordStart) ch.uppercaseChar() else ch)
      atWordStart = ch.isWhitespace() || ch == '_' || ch == '-'
    }
    return out.toString()
  }

  private fun applySpaces(text: String, mode: SpaceMode): String {
    if (mode == SpaceMode.KEEP) return text
    val collapsed = text.replace(Regex("[ \\t\\u00A0]+"), " ").trim()
    return when (mode) {
      SpaceMode.KEEP -> text
      SpaceMode.TRIM -> text.trim()
      SpaceMode.COLLAPSE -> collapsed
      SpaceMode.UNDERSCORE -> collapsed.replace(' ', '_')
      SpaceMode.REMOVE -> text.replace(Regex("[ \\t\\u00A0]"), "")
    }
  }

  private fun expand(text: String, tokens: Map<String, String>): String =
    TOKEN.replace(text) { match -> tokens[match.groupValues[1].lowercase(Locale.ROOT)] ?: match.value }

  private fun join(a: String, b: String, separator: String): String = when {
    a.isEmpty() -> b
    b.isEmpty() -> a
    else -> a + separator + b
  }
}
