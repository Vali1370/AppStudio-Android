package com.appstudio.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CanvasSelectionTest {
    private fun block(id: String, groupId: String = "", locked: Boolean = false) =
        CanvasBlock(kind = "عنوان", text = id, id = id, groupId = groupId, locked = locked)

    @Test
    fun selectingMultipleMembersOfOneGroupCountsAsOneUnit() {
        val blocks = listOf(block("a", "group-1"), block("b", "group-1"), block("c"))

        assertEquals(1, canvasSelectionUnitCount(blocks, setOf("a", "b")))
        assertEquals(setOf("a", "b"), expandCanvasSelectionToGroups(blocks, setOf("a")))
    }

    @Test
    fun separateGroupsAndStandaloneBlocksCountAsSeparateUnits() {
        val blocks = listOf(
            block("a", "group-1"),
            block("b", "group-1"),
            block("c", "group-2"),
            block("d")
        )

        assertEquals(3, canvasSelectionUnitCount(blocks, setOf("a", "c", "d")))
    }

    @Test
    fun groupIdsCannotCollideWithStandaloneSelectionKeys() {
        val blocks = listOf(
            block("a", "single:b"),
            block("b")
        )

        assertEquals(2, canvasSelectionUnitCount(blocks, setOf("a", "b")))
        assertEquals(listOf(listOf(0), listOf(1)), editableSelectionUnits(blocks, setOf("a", "b")))
    }

    @Test
    fun emptyOrUnknownSelectionDoesNotCreateUnits() {
        val blocks = listOf(block("a"), block("b", "group-1"))

        assertEquals(0, canvasSelectionUnitCount(blocks, emptySet()))
        assertEquals(0, canvasSelectionUnitCount(blocks, setOf("missing")))
        assertTrue(expandCanvasSelectionToGroups(blocks, setOf("missing")).isEmpty())
    }

    @Test
    fun editableSelectionExpandsGroupsAndKeepsStandaloneBlocksSeparate() {
        val blocks = listOf(
            block("a", "group-1"),
            block("b", "group-1"),
            block("c")
        )

        assertEquals(
            listOf(listOf(0, 1), listOf(2)),
            editableSelectionUnits(blocks, setOf("a", "c"))
        )
    }

    @Test
    fun lockedMemberMakesItsWholeGroupNonEditable() {
        val blocks = listOf(
            block("a", "group-1"),
            block("b", "group-1", locked = true),
            block("c")
        )

        assertEquals(listOf(listOf(2)), editableSelectionUnits(blocks, setOf("a", "c")))
    }
}
