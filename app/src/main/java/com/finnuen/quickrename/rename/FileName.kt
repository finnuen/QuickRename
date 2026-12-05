package com.finnuen.quickrename.rename

/**
 * The two pieces of a file name that the recipe treats differently. `ext` keeps its dot,
 * or is empty for a name with no extension (and for a dotfile, where the leading dot is
 * part of the base, not an extension).
 */
object FileName {

  data class Parts(val base: String, val ext: String)

  fun split(full: String): Parts {
    val dot = full.lastIndexOf('.')
    if (dot <= 0 || dot == full.length - 1) return Parts(full, "")
    return Parts(full.substring(0, dot), full.substring(dot))
  }

  /** Natural order, so `IMG_2` sorts before `IMG_10`; case is ignored, then broken by case. */
  fun naturalCompare(a: String, b: String): Int {
    var i = 0
    var j = 0
    while (i < a.length && j < b.length) {
      val ca = a[i]
      val cb = b[j]
      if (ca.isDigit() && cb.isDigit()) {
        var endA = i
        while (endA < a.length && a[endA].isDigit()) endA++
        var endB = j
        while (endB < b.length && b[endB].isDigit()) endB++
        val digitsA = a.substring(i, endA).trimStart('0')
        val digitsB = b.substring(j, endB).trimStart('0')
        if (digitsA.length != digitsB.length) return digitsA.length - digitsB.length
        val cmp = digitsA.compareTo(digitsB)
        if (cmp != 0) return cmp
        i = endA
        j = endB
      } else {
        val cmp = ca.lowercaseChar().compareTo(cb.lowercaseChar())
        if (cmp != 0) return cmp
        i++
        j++
      }
    }
    val rest = (a.length - i) - (b.length - j)
    if (rest != 0) return rest
    return a.compareTo(b)
  }

  /**
   * What a renamer must refuse, in the words the row shows. Android itself accepts more
   * than this; the limits here are the ones that leave a file another tool can still open.
   */
  fun invalidReason(name: String): String? {
    if (name.isBlank()) return "Name is empty"
    if (name == "." || name == "..") return "Not a file name"
    if (name.any { it == '/' || it == '\\' }) return "Contains a path separator"
    if (name.any { it.code < 0x20 || it.code == 0x7F }) return "Contains a control character"
    if (name.endsWith(" ") || name.endsWith(".")) return "Ends with a space or dot"
    if (name.toByteArray(Charsets.UTF_8).size > 255) return "Name is too long (over 255 bytes)"
    return null
  }
}
