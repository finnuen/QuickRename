package com.finnuen.quickrename.util

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The one place a failure is written down. Logcat gets the same line so a failure can be
 * watched live over adb, and the file can be pulled from the app's external folder without
 * root. Failures only, never a log of normal use; it rotates at 64 KB.
 */
object AppLog {
  const val TAG = "QuickRename"
  private const val NAME = "quickrename.log"
  private const val LIMIT_BYTES = 64L * 1024L

  fun file(context: Context): File {
    val base = context.getExternalFilesDir(null) ?: context.filesDir
    return File(base, NAME)
  }

  fun record(context: Context, message: String, error: Throwable? = null) {
    Log.e(TAG, message, error)
    runCatching {
      val target = file(context)
      target.parentFile?.mkdirs()
      if (target.length() > LIMIT_BYTES) target.delete()
      val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
      val detail = error?.let { "\n" + it.stackTraceToString() }.orEmpty()
      target.appendText("$stamp $message$detail\n")
    }
  }
}
