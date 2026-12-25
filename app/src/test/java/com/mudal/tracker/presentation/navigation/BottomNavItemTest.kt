package com.mudal.tracker.presentation.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class BottomNavItemTest {

    private val allRoutes = BottomNavItem.all.map { it.route }.toSet()

    @Test
    fun `nothing hidden by default shows every tab in order`() {
        assertEquals(
            listOf(BottomNavItem.Home, BottomNavItem.Transactions, BottomNavItem.Budgets, BottomNavItem.Plans, BottomNavItem.Settings),
            BottomNavItem.visible(emptySet())
        )
    }

    @Test
    fun `home stays even when every route is hidden`() {
        assertEquals(listOf(BottomNavItem.Home), BottomNavItem.visible(allRoutes))
    }

    @Test
    fun `hidden tabs drop out and the rest keep their order`() {
        assertEquals(
            listOf(BottomNavItem.Home, BottomNavItem.Budgets, BottomNavItem.Settings),
            BottomNavItem.visible(setOf("transactions", "plans"))
        )
    }

    @Test
    fun `home is not offered as hideable`() {
        assertFalse(BottomNavItem.Home in BottomNavItem.hideable)
        assertEquals(BottomNavItem.all.size - 1, BottomNavItem.hideable.size)
    }

    @Test
    fun `being on a tab that was just hidden falls back to home`() {
        assertEquals("home", BottomNavItem.fallbackFor("plans", setOf("plans")))
        assertEquals("home", BottomNavItem.fallbackFor("transactions", setOf("transactions", "plans")))
    }

    @Test
    fun `visible tabs and home stay put`() {
        assertNull(BottomNavItem.fallbackFor("budgets", setOf("plans")))
        assertNull(BottomNavItem.fallbackFor("home", allRoutes))
    }
}
