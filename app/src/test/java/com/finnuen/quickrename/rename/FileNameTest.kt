package com.finnuen.quickrename.rename

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FileNameTest {

  @Test
  fun splitKeepsTheExtensionApart() {
    assertEquals(FileName.Parts("photo", ".jpg"), FileName.split("photo.jpg"))
    assertEquals(FileName.Parts("archive.tar", ".gz"), FileName.split("archive.tar.gz"))
    assertEquals(FileName.Parts("photo", ""), FileName.split("photo"))
    assertEquals(FileName.Parts(".hidden", ""), FileName.split(".hidden"))
    assertEquals(FileName.Parts("a.b", ".c"), FileName.split("a.b.c"))
    assertEquals(FileName.Parts("", ""), FileName.split(""))
  }

  @Test
  fun naturalOrderPutsOneBeforeTen() {
    val names = listOf("IMG_10.jpg", "img_2.jpg", "IMG_1.jpg", "B.txt", "a.txt")
    val sorted = names.sortedWith { a, b -> FileName.naturalCompare(a, b) }
    assertEquals(listOf("a.txt", "B.txt", "IMG_1.jpg", "img_2.jpg", "IMG_10.jpg"), sorted)
  }

  @Test
  fun zeroPaddedNumbersSortByValue() {
    assertEquals(true, FileName.naturalCompare("IMG_9", "IMG_10") < 0)
    assertEquals(true, FileName.naturalCompare("IMG_1", "IMG_01") > 0)
  }

  @Test
  fun invalidNamesAreNamed() {
    assertEquals("Name is empty", FileName.invalidReason(""))
    assertEquals("Name is empty", FileName.invalidReason("   "))
    assertEquals("Contains a path separator", FileName.invalidReason("a/b.txt"))
    assertEquals("Contains a path separator", FileName.invalidReason("a\\b.txt"))
    assertEquals("Ends with a space or dot", FileName.invalidReason("trail."))
    assertEquals("Ends with a space or dot", FileName.invalidReason("trail "))
    assertNull(FileName.invalidReason("photo.jpg"))
    assertNull(FileName.invalidReason(".hidden"))
    assertEquals(
      "Name is too long (over 255 bytes)",
      FileName.invalidReason("a".repeat(256) + ".txt"),
    )
  }
}
