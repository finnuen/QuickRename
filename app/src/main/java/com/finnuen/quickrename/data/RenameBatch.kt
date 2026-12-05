package com.finnuen.quickrename.data

import org.json.JSONArray
import org.json.JSONObject

/** One completed (or attempted) rename, kept so Undo can reverse it later. */
data class BatchItem(
  val parentId: String,
  val fromName: String,
  val toName: String,
)

/**
 * A rename batch. It is written to settings before the first rename (finished = false), so
 * a crash or a kill mid-batch can be offered for Undo on the next launch instead of leaving
 * the folder half renamed with no record of what it was.
 */
data class RenameBatch(
  val folderUri: String,
  val startedAt: Long,
  val finished: Boolean,
  val items: List<BatchItem>,
) {
  fun toJson(): JSONObject = JSONObject().apply {
    put("folder", folderUri)
    put("startedAt", startedAt)
    put("finished", finished)
    put("items", JSONArray().apply {
      items.forEach { item ->
        put(JSONObject().apply {
          put("parent", item.parentId)
          put("from", item.fromName)
          put("to", item.toName)
        })
      }
    })
  }

  companion object {
    fun fromJson(json: JSONObject): RenameBatch {
      val items = mutableListOf<BatchItem>()
      val array = json.optJSONArray("items") ?: JSONArray()
      for (i in 0 until array.length()) {
        val item = array.optJSONObject(i) ?: continue
        items += BatchItem(
          parentId = item.optString("parent"),
          fromName = item.optString("from"),
          toName = item.optString("to"),
        )
      }
      return RenameBatch(
        folderUri = json.optString("folder"),
        startedAt = json.optLong("startedAt"),
        finished = json.optBoolean("finished", true),
        items = items,
      )
    }
  }
}
