package com.localbuzz.app.feature.home.ranking

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SponsoredPlacementPolicyTest {

    @Test
    fun `inserts one sponsored item after every six organic items`() {
        val organic = (1..12).map { "organic-$it" }
        val sponsored = listOf("sponsored-1", "sponsored-2")

        val result = SponsoredPlacementPolicy.place(organic, sponsored, isSponsoredEligible = true)

        assertThat(result[6]).isEqualTo("sponsored-1")
        assertThat(result[13]).isEqualTo("sponsored-2")
        assertThat(result.count { it.startsWith("sponsored") }).isEqualTo(2)
    }

    @Test
    fun `never repeats the same sponsored item within one placement call`() {
        val organic = (1..20).map { "organic-$it" }
        val sponsored = listOf("sponsored-1")

        val result = SponsoredPlacementPolicy.place(organic, sponsored, isSponsoredEligible = true)

        assertThat(result.count { it == "sponsored-1" }).isEqualTo(1)
    }

    @Test
    fun `never displaces organic items -- every organic item survives`() {
        val organic = (1..12).map { "organic-$it" }
        val sponsored = listOf("sponsored-1", "sponsored-2")

        val result = SponsoredPlacementPolicy.place(organic, sponsored, isSponsoredEligible = true)

        assertThat(result.filter { it.startsWith("organic") }).containsExactlyElementsIn(organic).inOrder()
    }

    @Test
    fun `pro users see no sponsored content at all`() {
        val organic = (1..12).map { "organic-$it" }
        val sponsored = listOf("sponsored-1", "sponsored-2")

        val result = SponsoredPlacementPolicy.place(organic, sponsored, isSponsoredEligible = false)

        assertThat(result).isEqualTo(organic)
    }

    @Test
    fun `fewer than six organic items means no sponsored slot yet`() {
        val organic = (1..5).map { "organic-$it" }
        val sponsored = listOf("sponsored-1")

        val result = SponsoredPlacementPolicy.place(organic, sponsored, isSponsoredEligible = true)

        assertThat(result).isEqualTo(organic)
    }

    @Test
    fun `sponsored content still shows when there is no organic content at all`() {
        val result = SponsoredPlacementPolicy.place(emptyList(), listOf("sponsored-1"), isSponsoredEligible = true)
        assertThat(result).containsExactly("sponsored-1")
    }
}
