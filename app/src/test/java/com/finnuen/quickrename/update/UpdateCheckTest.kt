package com.finnuen.quickrename.update

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckTest {

  @Test
  fun versionsAreComparedAsNumbers() {
    assertTrue(UpdateCheck.isNewer("1.10", "1.9"))
    assertTrue(UpdateCheck.isNewer("2.0", "1.99"))
    assertTrue(UpdateCheck.isNewer("1.18.1", "1.18"))
    assertFalse(UpdateCheck.isNewer("1.9", "1.10"))
    assertFalse(UpdateCheck.isNewer("1.0", "1.0.0"))
    assertFalse(UpdateCheck.isNewer("0.9", "1.0"))
  }

  @Test
  fun aLeadingVBumpTagIsTolerated() {
    assertTrue(UpdateCheck.isNewer("v1.2", "1.1"))
  }
}
