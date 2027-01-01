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

    private fun positioned(
        id: String,
        x: Int,
        y: Int,
        width: Int = 10,
        height: Int = 10,
        groupId: String = "",
        locked: Boolean = false
    ) = CanvasBlock(
        kind = "عنوان",
        text = id,
        id = id,
        xDp = x,
        yDp = y,
        widthDp = width,
        heightDp = height,
        groupId = groupId,
        locked = locked
    )

    @Test
    fun aligningSelectionMovesWholeGroupAndPreservesMemberOffsets() {
        val blocks = listOf(
            positioned("a", 10, 20, groupId = "g"),
            positioned("b", 30, 45, groupId = "g"),
            positioned("c", 100, 80)
        )

        val aligned = alignCanvasSelection(blocks, setOf("a", "c"), "left")

        assertEquals(10, aligned[0].xDp)
        assertEquals(30, aligned[1].xDp)
        assertEquals(25, aligned[1].xDp - aligned[0].xDp)
        assertEquals(10, aligned[2].xDp)
        assertEquals(20, aligned[0].yDp)
        assertEquals(45, aligned[1].yDp)
    }

    @Test
    fun lockedGroupIsNotMovedDuringAlignment() {
        val blocks = listOf(
            positioned("a", 20, 20, groupId = "locked-group"),
            positioned("b", 40, 35, groupId = "locked-group", locked = true),
            positioned("c", 100, 70),
            positioned("d", 150, 90)
        )

        val aligned = alignCanvasSelection(blocks, setOf("a", "c", "d"), "left")

        assertEquals(20, aligned[0].xDp)
        assertEquals(40, aligned[1].xDp)
        assertEquals(100, aligned[2].xDp)
        assertEquals(100, aligned[3].xDp)
    }

    @Test
    fun distributingFewerThanThreeUnitsIsNoOp() {
        val blocks = listOf(positioned("a", 0, 0), positioned("b", 80, 0))

        assertEquals(blocks, distributeCanvasSelection(blocks, setOf("a", "b"), horizontal = true))
    }

    @Test
    fun horizontalDistributionUsesEqualGapsBetweenThreeUnits() {
        val blocks = listOf(
            positioned("a", 0, 0),
            positioned("b", 40, 0),
            positioned("c", 100, 0)
        )

        val distributed = distributeCanvasSelection(blocks, setOf("a", "b", "c"), horizontal = true)

        assertEquals(listOf(0, 50, 100), distributed.map { it.xDp })
    }

    @Test
    fun movingLayerGroupKeepsItsMembersTogetherAndInOriginalOrder() {
        val blocks = listOf(
            positioned("a", 0, 0, groupId = "g"),
            positioned("b", 0, 20, groupId = "g"),
            positioned("c", 0, 40),
            positioned("d", 0, 60)
        )

        val moved = moveCanvasLayerUnit(blocks, "a", 1)

        assertEquals(listOf("c", "a", "b", "d"), moved.map { it.id })
    }

    @Test
    fun movingLayerUnitToTargetSupportsBeforeAndAfter() {
        val blocks = listOf(positioned("a", 0, 0), positioned("b", 0, 20), positioned("c", 0, 40))

        assertEquals(
            listOf("a", "c", "b"),
            moveCanvasLayerUnitToTarget(blocks, "b", "c", direction = 1).map { it.id }
        )
        assertEquals(
            listOf("b", "a", "c"),
            moveCanvasLayerUnitToTarget(blocks, "b", "a", direction = -1).map { it.id }
        )
    }

    @Test
    fun layerNeighborResolvesTheAdjacentUnitAndTypedKeysDoNotCollide() {
        val blocks = listOf(
            positioned("group-member", 0, 0, groupId = "single:standalone"),
            positioned("standalone", 0, 20),
            positioned("last", 0, 40)
        )

        assertEquals("standalone", canvasLayerUnitNeighborId(blocks, "group-member", 1))
        assertEquals("group-member", canvasLayerUnitNeighborId(blocks, "standalone", -1))
        assertEquals(listOf("standalone", "group-member", "last"), moveCanvasLayerUnit(blocks, "group-member", 1).map { it.id })
    }

}
