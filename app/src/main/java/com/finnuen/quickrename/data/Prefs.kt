package com.finnuen.quickrename.data

import android.content.Context
import androidx.core.content.edit
import com.finnuen.quickrename.rename.CaseMode
import com.finnuen.quickrename.rename.Numbering
import com.finnuen.quickrename.rename.RenameRecipe
import com.finnuen.quickrename.rename.SpaceMode
import com.finnuen.quickrename.ui.ThemeMode
import org.json.JSONArray
import org.json.JSONObject

data class FolderRef(val uri: String, val name: String)

/**
 * Everything QuickRename remembers between launches, in one SharedPreferences file:
 * theme, recipe, saved words, recent folders, split size, and the last rename batch.
 * A second key here is a second thing to keep in step, so there is exactly one.
 */
class Prefs(context: Context) {

  private val sp = context.getSharedPreferences("quickrename", Context.MODE_PRIVATE)

  var themeMode: ThemeMode
    get() = runCatching { ThemeMode.valueOf(sp.getString(KEY_THEME, null) ?: "") }
      .getOrDefault(ThemeMode.SYSTEM)
    set(value) = sp.edit { putString(KEY_THEME, value.name) }

  var lastUpdateCheck: Long
    get() = sp.getLong(KEY_UPDATE, 0L)
    set(value) = sp.edit { putLong(KEY_UPDATE, value) }

  /** Share of the split given to the file list, 0.28..0.80. */
  var splitRatio: Float
    get() = sp.getFloat(KEY_SPLIT, 0.46f).coerceIn(0.28f, 0.80f)
    set(value) = sp.edit { putFloat(KEY_SPLIT, value.coerceIn(0.28f, 0.80f)) }

  var toolsCollapsed: Boolean
    get() = sp.getBoolean(KEY_COLLAPSED, false)
    set(value) = sp.edit { putBoolean(KEY_COLLAPSED, value) }

  var recipe: RenameRecipe
    get() = runCatching {
      recipeFromJson(JSONObject(sp.getString(KEY_RECIPE, null) ?: "{}"))
    }.getOrDefault(RenameRecipe())
    set(value) = sp.edit { putString(KEY_RECIPE, recipeToJson(value).toString()) }

  var savedWords: List<String>
    get() = runCatching {
      val array = JSONArray(sp.getString(KEY_WORDS, null) ?: "[]")
      (0 until array.length()).map { array.getString(it) }.filter { it.isNotBlank() }
    }.getOrDefault(emptyList())
    set(value) = sp.edit {
      putString(KEY_WORDS, JSONArray().apply { value.forEach { put(it) } }.toString())
    }

  var recentFolders: List<FolderRef>
    get() = runCatching {
      val array = JSONArray(sp.getString(KEY_RECENT, null) ?: "[]")
      (0 until array.length()).mapNotNull { i -> array.optJSONObject(i)?.let(::folderFromJson) }
    }.getOrDefault(emptyList())
    set(value) = sp.edit {
      putString(KEY_RECENT, JSONArray().apply { value.forEach { put(folderToJson(it)) } }.toString())
    }

  fun addRecent(folder: FolderRef) {
    val next = (listOf(folder) + recentFolders.filterNot { it.uri == folder.uri }).take(MAX_RECENT)
    recentFolders = next
  }

  fun removeRecent(uri: String) {
    recentFolders = recentFolders.filterNot { it.uri == uri }
  }

  var lastFolder: FolderRef?
    get() = runCatching {
      sp.getString(KEY_LAST_FOLDER, null)?.let { folderFromJson(JSONObject(it)) }
    }.getOrNull()
    set(value) = sp.edit {
      if (value == null) remove(KEY_LAST_FOLDER) else putString(KEY_LAST_FOLDER, folderToJson(value).toString())
    }

  /** A batch that was started but never marked finished; offered for Undo on launch. */
  var pendingBatch: RenameBatch?
    get() = batch(KEY_PENDING)
    set(value) = putBatch(KEY_PENDING, value)

  var lastBatch: RenameBatch?
    get() = batch(KEY_LAST)
    set(value) = putBatch(KEY_LAST, value)

  private fun batch(key: String): RenameBatch? = runCatching {
    sp.getString(key, null)?.let { RenameBatch.fromJson(JSONObject(it)) }
  }.getOrNull()

  private fun putBatch(key: String, value: RenameBatch?) = sp.edit {
    if (value == null) remove(key) else putString(key, value.toJson().toString())
  }

  private fun folderToJson(folder: FolderRef) = JSONObject().apply {
    put("uri", folder.uri)
    put("name", folder.name)
  }

  private fun folderFromJson(json: JSONObject) = FolderRef(
    uri = json.optString("uri"),
    name = json.optString("name"),
  )

  private fun recipeToJson(recipe: RenameRecipe) = JSONObject().apply {
    put("clearName", recipe.clearName)
    put("prefix", recipe.prefix)
    put("suffix", recipe.suffix)
    put("find", recipe.find)
    put("replace", recipe.replace)
    put("regex", recipe.regex)
    put("caseSensitive", recipe.caseSensitive)
    put("deleteWords", JSONArray().apply { recipe.deleteWords.forEach { put(it) } })
    put("numbering", JSONObject().apply {
      put("enabled", recipe.numbering.enabled)
      put("digits", recipe.numbering.digits)
      put("start", recipe.numbering.start)
      put("step", recipe.numbering.step)
      put("atEnd", recipe.numbering.atEnd)
      put("separator", recipe.numbering.separator)
    })
    put("showFormat", recipe.showFormat)
    put("caseMode", recipe.caseMode.name)
    put("spaceMode", recipe.spaceMode.name)
  }

  private fun recipeFromJson(json: JSONObject): RenameRecipe {
    val words = json.optJSONArray("deleteWords") ?: JSONArray()
    val numbering = json.optJSONObject("numbering") ?: JSONObject()
    return RenameRecipe(
      clearName = json.optBoolean("clearName", false),
      prefix = json.optString("prefix"),
      suffix = json.optString("suffix"),
      find = json.optString("find"),
      replace = json.optString("replace"),
      regex = json.optBoolean("regex", false),
      caseSensitive = json.optBoolean("caseSensitive", false),
      deleteWords = (0 until words.length()).map { words.optString(it) }.filter { it.isNotEmpty() },
      numbering = Numbering(
        enabled = numbering.optBoolean("enabled", false),
        digits = numbering.optInt("digits", 1).coerceIn(1, 6),
        start = numbering.optInt("start", 1),
        step = numbering.optInt("step", 1),
        atEnd = numbering.optBoolean("atEnd", false),
        separator = numbering.optString("separator", "_"),
      ),
      showFormat = json.optBoolean("showFormat", false),
      caseMode = runCatching { CaseMode.valueOf(json.optString("caseMode")) }
        .getOrDefault(CaseMode.KEEP),
      spaceMode = runCatching { SpaceMode.valueOf(json.optString("spaceMode")) }
        .getOrDefault(SpaceMode.KEEP),
    )
  }

  private companion object {
    const val KEY_THEME = "theme"
    const val KEY_UPDATE = "lastUpdateCheck"
    const val KEY_SPLIT = "splitRatio"
    const val KEY_COLLAPSED = "toolsCollapsed"
    const val KEY_RECIPE = "recipe"
    const val KEY_WORDS = "savedWords"
    const val KEY_RECENT = "recentFolders"
    const val KEY_LAST_FOLDER = "lastFolder"
    const val KEY_PENDING = "pendingBatch"
    const val KEY_LAST = "lastBatch"
    const val MAX_RECENT = 8
  }
}
