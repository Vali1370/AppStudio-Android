package com.htmltoapk.converter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ImporterPathPolicyTest {
 @Test fun acceptsNestedAssetPath() {
  assertEquals("images/logo.png", ProjectImporter.normalizeAndValidatePath("images/logo.png"))
 }

 @Test fun normalizesWindowsSeparators() {
  assertEquals("images/logo.png", ProjectImporter.normalizeAndValidatePath(listOf("images", "logo.png").joinToString(92.toChar().toString())))
 }

 @Test fun rejectsParentTraversal() {
  assertThrows(IllegalArgumentException::class.java) {
   ProjectImporter.normalizeAndValidatePath("../outside.html")
  }
 }

 @Test fun rejectsAbsolutePath() {
  assertThrows(IllegalArgumentException::class.java) {
   ProjectImporter.normalizeAndValidatePath("/outside.html")
  }
 }

 @Test fun rejectsEmptyPathSegments() {
  assertThrows(IllegalArgumentException::class.java) {
   ProjectImporter.normalizeAndValidatePath("images//logo.png")
  }
 }

 @Test fun rejectsExcessivePathLength() {
  assertThrows(IllegalArgumentException::class.java) {
   ProjectImporter.normalizeAndValidatePath("a".repeat(513))
  }
 }
}
