package com.localbuzz.app.core.navigation

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class TopLevelDestinationTest {

    @Test
    fun `bottom navigation has exactly 5 destinations`() {
        assertThat(TopLevelDestination.entries).hasSize(5)
    }

    @Test
    fun `each destination maps to a distinct MainRoutes route`() {
        val routes = TopLevelDestination.entries.map { it.route }
        assertThat(routes.toSet()).hasSize(TopLevelDestination.entries.size)
    }

    @Test
    fun `destinations are Home Explore Buzz Trips Account in order`() {
        assertThat(TopLevelDestination.entries.map { it.route }).containsExactly(
            MainRoutes.Home,
            MainRoutes.Explore,
            MainRoutes.Buzz,
            MainRoutes.Trips,
            MainRoutes.Account,
        ).inOrder()
    }
}
