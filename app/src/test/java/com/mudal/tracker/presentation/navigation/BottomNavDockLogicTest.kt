package com.mudal.tracker.presentation.navigation

import com.mudal.tracker.ui.components.dockTabWeight
import com.mudal.tracker.ui.components.shouldShowDockLabel
import org.junit.Assert.assertEquals
import org.junit.Test

class BottomNavDockLogicTest {
    @Test
    fun `icon-only dock hides labels and uses equal tab weights across font scales`() {
        assertEquals(false, shouldShowDockLabel(visibleTabCount = 5, isSelected = false, fontScale = 1.0f))
        assertEquals(false, shouldShowDockLabel(visibleTabCount = 5, isSelected = true, fontScale = 1.0f))
        assertEquals(false, shouldShowDockLabel(visibleTabCount = 5, isSelected = true, fontScale = 2.0f))
        assertEquals(false, shouldShowDockLabel(visibleTabCount = 2, isSelected = false, fontScale = 2.0f))
        assertEquals(1.0f, dockTabWeight(visibleTabCount = 5, isSelected = true, fontScale = 1.0f))
        assertEquals(1.0f, dockTabWeight(visibleTabCount = 5, isSelected = true, fontScale = 2.0f))
    }

    @Test
    fun `hiding all optional tabs still keeps Home visible`() {
        val allHidden = BottomNavItem.hideable.map { it.route }.toSet()
        assertEquals(listOf(BottomNavItem.Home), BottomNavItem.visible(allHidden))
    }
}
