package com.finnuen.quickrename.rename

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RenameEngineTest {

  private fun build(
    recipe: RenameRecipe,
    file: String = "photo.jpg",
    index: Int? = null,
    millis: Long = 0L,
    directory: Boolean = false,
  ): NameResult = RenameEngine.buildName(recipe, NameSource(file, millis, directory), index)

  @Test
  fun theDefaultRecipeChangesNothing() {
    val result = build(RenameRecipe())
    assertEquals("photo.jpg", result.name)
    assertNull(result.problem)
  }

  @Test
  fun prefixAndSuffixGoAroundTheBaseOnly() {
    val result = build(RenameRecipe(prefix = "Holiday_", suffix = "_final"))
    assertEquals("Holiday_photo_final.jpg", result.name)
  }

  @Test
  fun theExtensionIsEditedOnlyWhenTheFormatIsShown() {
    val hidden = build(RenameRecipe(find = ".jpg", replace = ".png"))
    assertEquals("photo.jpg", hidden.name)

    val shown = build(RenameRecipe(find = ".jpg", replace = ".png", showFormat = true))
    assertEquals("photo.png", shown.name)

    val untouched = build(RenameRecipe(showFormat = true))
    assertEquals("photo.jpg", untouched.name)
  }

  @Test
  fun clearingTheNameNeedsSomethingToPutBack() {
    val empty = build(RenameRecipe(clearName = true))
    assertEquals("Name would be empty", empty.problem)

    val shown = build(RenameRecipe(clearName = true, showFormat = true))
    assertEquals(".jpg", shown.name)
    assertEquals("Name would be empty", shown.problem)

    val prefixed = build(RenameRecipe(clearName = true, prefix = "Untitled_"))
    assertEquals("Untitled_.jpg", prefixed.name)
    assertNull(prefixed.problem)
  }

  @Test
  fun clearAndNumberingNeverDropTheExtension() {
    val recipe = RenameRecipe(
      clearName = true,
      numbering = Numbering(enabled = true, digits = 1),
    )
    assertEquals("1.jpg", build(recipe, file = "04.jpg", index = 0).name)
    assertEquals("1.jpg", build(recipe.copy(showFormat = true), file = "04.jpg", index = 0).name)
  }

  @Test
  fun theFormatCanChangeWhileTheRecipeStillApplies() {
    val result = build(
      RenameRecipe(
        clearName = true,
        find = ".jpg",
        replace = ".cbz",
        showFormat = true,
        numbering = Numbering(enabled = true, digits = 3),
      ),
      file = "04.jpg",
      index = 0,
    )
    assertEquals("001.cbz", result.name)
  }

  @Test
  fun numberingPadsAndCanSitAfterTheName() {
    val before = build(
      RenameRecipe(numbering = Numbering(enabled = true, digits = 3, start = 1)),
      index = 2,
    )
    assertEquals("003_photo.jpg", before.name)

    val after = build(
      RenameRecipe(numbering = Numbering(enabled = true, digits = 2, start = 5, step = 3, atEnd = true)),
      index = 2,
    )
    assertEquals("photo_11.jpg", after.name)
  }

  @Test
  fun numberingReplacesAClearedNameInsteadOfLeavingASeparator() {
    val result = build(
      RenameRecipe(clearName = true, numbering = Numbering(enabled = true, digits = 3)),
      index = 0,
    )
    assertEquals("001.jpg", result.name)
  }

  @Test
  fun wordsAreDeletedRegardlessOfCase() {
    val result = build(RenameRecipe(deleteWords = listOf("img")), file = "IMG_001.jpg")
    assertEquals("_001.jpg", result.name)
  }

  @Test
  fun caseAndSpacesAreCleanedBeforePrefixesAreAdded() {
    val upper = build(RenameRecipe(caseMode = CaseMode.UPPER), file = "photo.jpg")
    assertEquals("PHOTO.jpg", upper.name)

    val underscores = build(RenameRecipe(spaceMode = SpaceMode.UNDERSCORE), file = "my file.jpg")
    assertEquals("my_file.jpg", underscores.name)

    val title = build(RenameRecipe(caseMode = CaseMode.TITLE), file = "my file.jpg")
    assertEquals("My File.jpg", title.name)

    val tightened = build(RenameRecipe(spaceMode = SpaceMode.COLLAPSE), file = "my   file.jpg")
    assertEquals("my file.jpg", tightened.name)
  }

  @Test
  fun tokensAreFilledInFromTheFile() {
    val result = build(RenameRecipe(prefix = "{date}_", suffix = "_{ext}"))
    assertEquals(true, result.name.matches(Regex("\\d{4}-\\d{2}-\\d{2}_photo_jpg\\.jpg")))
  }

  @Test
  fun prefixTextIsNotRecased() {
    val result = build(RenameRecipe(prefix = "Keep_This", caseMode = CaseMode.UPPER))
    assertEquals("Keep_ThisPHOTO.jpg", result.name)
  }

  @Test
  fun aPathSeparatorInThePrefixIsRefused() {
    val result = build(RenameRecipe(prefix = "a/b"))
    assertNotNull(result.problem)
  }

  @Test
  fun aBrokenRegexIsReportedRatherThanThrown() {
    val result = build(RenameRecipe(find = "[", regex = true))
    assertEquals("Invalid find pattern", result.problem)
  }

  @Test
  fun regexReplaceCanRewriteACapturedPiece() {
    val result = build(
      RenameRecipe(find = "(\\d+)", replace = "n$1", regex = true),
      file = "IMG_001.jpg",
    )
    assertEquals("IMG_n001.jpg", result.name)
  }

  @Test
  fun numberingFormattingIsBounded() {
    assertEquals("001", Numbering(digits = 3).format(0))
    assertEquals("11", Numbering(digits = 2, start = 5, step = 3).format(2))
    assertEquals("1", Numbering(digits = 0).format(0))
    assertEquals("000001", Numbering(digits = 99).format(0))
    assertEquals(1, Numbering().digits)
  }

  @Test
  fun aFolderKeepsItsWholeNameIncludingDots() {
    val result = build(RenameRecipe(prefix = "X_"), file = "My.Folder", directory = true)
    assertEquals("X_My.Folder", result.name)
    assertNull(result.problem)
  }

  @Test
  fun aFolderHasNoFormatToKeep() {
    val cleared = build(
      RenameRecipe(
        clearName = true,
        numbering = Numbering(enabled = true, digits = 2),
      ),
      file = "Archive.v2",
      index = 0,
      directory = true,
    )
    assertEquals("01", cleared.name)

    val replaced = build(
      RenameRecipe(find = ".", replace = "_"),
      file = "My.Folder",
      directory = true,
    )
    assertEquals("My_Folder", replaced.name)
  }
}
