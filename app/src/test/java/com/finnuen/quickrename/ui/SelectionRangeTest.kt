package com.finnuen.quickrename.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionRangeTest {

  @Test
  fun aRangeAndSinglePositionsCombine() {
    assertEquals(setOf(1, 2, 3, 7), parsePositions("1-3, 7", 10))
  }

  @Test
  fun separatorsCanBeCommasSpacesOrSemicolons() {
    assertEquals(setOf(1, 2, 3, 4), parsePositions("1,2;3 4", 10))
  }

  @Test
  fun aBackwardsRangeIsTheSameRange() {
    assertEquals((10..20).toSet(), parsePositions("20-10", 30))
  }

  @Test
  fun positionsOutsideTheListAreClampedOrDropped() {
    assertEquals(setOf(1, 2, 3), parsePositions("0-3", 10))
    assertEquals(setOf(5), parsePositions("5, 99", 10))
    assertEquals(setOf(8, 9, 10), parsePositions("8-99", 10))
  }

  @Test
  fun emptyOrNonNumericInputSelectsNothing() {
    assertTrue(parsePositions("", 10).isEmpty())
    assertTrue(parsePositions("abc, 1-", 10).isEmpty())
    assertTrue(parsePositions("1-3", 0).isEmpty())
  }

  @Test
  fun unicodeDashesWork() {
    assertEquals(setOf(2, 3, 4), parsePositions("2\u20134", 10))
  }
}
