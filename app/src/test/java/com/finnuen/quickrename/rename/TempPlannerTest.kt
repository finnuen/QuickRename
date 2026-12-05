package com.finnuen.quickrename.rename

import org.junit.Assert.assertEquals
import org.junit.Test

class TempPlannerTest {

  @Test
  fun aSwapNeedsBothFilesOutOfTheWayFirst() {
    val moves = listOf(
      Move("1", "p", "a.txt", "b.txt"),
      Move("2", "p", "b.txt", "a.txt"),
    )
    assertEquals(listOf(true, true), TempPlanner.needsTemp(moves))
  }

  @Test
  fun aChainOnlyNeedsTheFirstFileMovedAside() {
    val moves = listOf(
      Move("1", "p", "a.txt", "b.txt"),
      Move("2", "p", "b.txt", "c.txt"),
    )
    assertEquals(listOf(true, false), TempPlanner.needsTemp(moves))
  }

  @Test
  fun aCaseOnlyRenameGoesThroughATemporaryName() {
    val moves = listOf(Move("1", "p", "Photo.jpg", "photo.jpg"))
    assertEquals(listOf(true), TempPlanner.needsTemp(moves))
  }

  @Test
  fun aFreeTargetNeedsNoTemporaryName() {
    val moves = listOf(Move("1", "p", "a.txt", "c.txt"))
    assertEquals(listOf(false), TempPlanner.needsTemp(moves))
  }

  @Test
  fun theSameNameInAnotherFolderIsNotAHolder() {
    val moves = listOf(
      Move("1", "p", "a.txt", "b.txt"),
      Move("2", "q", "b.txt", "c.txt"),
    )
    assertEquals(listOf(false, false), TempPlanner.needsTemp(moves))
  }
}
