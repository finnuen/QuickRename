package com.finnuen.quickrename.rename

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RenamePlannerTest {

  private fun file(name: String, parent: String = "p", modified: Long = 0L): PlanFile =
    PlanFile(id = "$parent/$name", parentId = parent, fullName = name, lastModified = modified)

  private fun all(files: List<PlanFile>): Set<String> = files.map { it.id }.toSet()

  @Test
  fun aTakenNameIsAConflictOnlyWhileItsHolderStaysPut() {
    val files = listOf(file("a.txt"), file("x_a.txt"))
    val alone = RenamePlanner.plan(RenameRecipe(prefix = "x_"), files, setOf(files[0].id))
    assertEquals("Already in this folder: x_a.txt", alone[0].problem)

    val both = RenamePlanner.plan(RenameRecipe(prefix = "x_"), files, all(files))
    assertNull(both[0].problem)
    assertEquals("x_a.txt", both[0].target)
    assertEquals("x_x_a.txt", both[1].target)
  }

  @Test
  fun twoFilesRenamedToTheSameNameAreBothFlagged() {
    val files = listOf(file("x1.txt"), file("y1.txt"))
    val rows = RenamePlanner.plan(
      RenameRecipe(find = "(x|y)1", replace = "same", regex = true),
      files,
      all(files),
    )
    assertEquals("Another file is renamed to the same name", rows[0].problem)
    assertEquals("Another file is renamed to the same name", rows[1].problem)
    assertFalse(rows[0].active)
    assertFalse(rows[1].active)
  }

  @Test
  fun onlySelectedFilesAreNumbered() {
    val files = listOf(file("a.txt"), file("b.txt"), file("c.txt"))
    val rows = RenamePlanner.plan(
      RenameRecipe(numbering = Numbering(enabled = true, digits = 2)),
      files,
      setOf(files[1].id, files[2].id),
    )
    assertEquals("a.txt", rows[0].target)
    assertTrue(rows[0].unchanged)
    assertEquals("01_b.txt", rows[1].target)
    assertEquals("02_c.txt", rows[2].target)
    assertTrue(rows[1].active)
  }

  @Test
  fun aCaseOnlyRenameIsNotAConflictWithItself() {
    val files = listOf(file("Photo.jpg"))
    val rows = RenamePlanner.plan(
      RenameRecipe(find = "Photo", replace = "photo", caseSensitive = true),
      files,
      all(files),
    )
    assertEquals("photo.jpg", rows[0].target)
    assertNull(rows[0].problem)
    assertFalse(rows[0].unchanged)
    assertTrue(rows[0].active)
  }

  @Test
  fun anEmptyRecipeMarksEveryRowUnchanged() {
    val files = listOf(file("a.txt"), file("b.txt"))
    val rows = RenamePlanner.plan(RenameRecipe(), files, all(files))
    assertTrue(rows.all { it.unchanged })
    assertTrue(rows.none { it.active })
  }

  @Test
  fun anInvalidNameIsReportedWithItsReason() {
    val files = listOf(file("a.txt"))
    val rows = RenamePlanner.plan(RenameRecipe(prefix = "bad/"), files, all(files))
    assertNotNull(rows[0].problem)
    assertFalse(rows[0].active)
  }

  @Test
  fun aFolderAndAFileCompeteForTheSameTarget() {
    val folder = PlanFile(
      id = "p/afolder",
      parentId = "p",
      fullName = "afolder",
      isDirectory = true,
    )
    val holder = PlanFile(id = "p/x_afolder", parentId = "p", fullName = "x_afolder")
    val files = listOf(folder, holder)

    val alone = RenamePlanner.plan(RenameRecipe(prefix = "x_"), files, setOf(folder.id))
    assertEquals("Already in this folder: x_afolder", alone[0].problem)

    val both = RenamePlanner.plan(RenameRecipe(prefix = "x_"), files, all(files))
    assertNull(both[0].problem)
    assertEquals("x_afolder", both[0].target)
    assertEquals("x_x_afolder", both[1].target)
  }
}
