package com.finnuen.quickrename.update

import java.net.HttpURLConnection
import java.net.URL

/**
 * One unauthenticated request to the newest GitHub release. A failure is not reported:
 * a plane, a firewall and a GitHub outage look the same from here, and none of them is
 * the user's problem. No self-download; the answer only names a version.
 */
object UpdateCheck {

  private const val REPO = "finnuen/QuickRename"
  private const val LATEST_URL = "https://api.github.com/repos/$REPO/releases/latest"

  fun latestVersion(): String? = runCatching {
    val connection = (URL(LATEST_URL).openConnection() as HttpURLConnection).apply {
      connectTimeout = 4000
      readTimeout = 4000
      requestMethod = "GET"
      setRequestProperty("Accept", "application/vnd.github+json")
      setRequestProperty("User-Agent", "QuickRename")
    }
    try {
      if (connection.responseCode != 200) return null
      val body = connection.inputStream.bufferedReader().use { it.readText() }
      Regex("\"tag_name\"\\s*:\\s*\"([^\"]+)\"")
        .find(body)
        ?.groupValues
        ?.get(1)
        ?.removePrefix("v")
    } finally {
      connection.disconnect()
    }
  }.getOrNull()

  /** Compares the numbers, not the strings: 1.10 is newer than 1.9. */
  fun isNewer(latest: String, current: String): Boolean {
    // Older tags carry a leading v; strip it here as well as at the fetch, so a string
    // that reached this function another way still compares correctly.
    val a = latest.trim().removePrefix("v").split('.').map { it.trim().toIntOrNull() ?: 0 }
    val b = current.trim().removePrefix("v").split('.').map { it.trim().toIntOrNull() ?: 0 }
    for (i in 0 until maxOf(a.size, b.size)) {
      val x = a.getOrElse(i) { 0 }
      val y = b.getOrElse(i) { 0 }
      if (x != y) return x > y
    }
    return false
  }
}
