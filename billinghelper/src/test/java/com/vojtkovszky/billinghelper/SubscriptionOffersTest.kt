package com.vojtkovszky.billinghelper

import com.vojtkovszky.billinghelper.TestData.Offer
import com.vojtkovszky.billinghelper.TestData.Phase
import com.vojtkovszky.billinghelper.TestData.freeTrial
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * One base plan per period with a free-trial offer on it. Play lists the base plan itself as an
 * entry with no offer id, next to its offers, in no defined order, so every case runs in both orders.
 */
class SubscriptionOffersTest {

    private val monthly = Phase(4_990_000L, "$4.99", "P1M")
    private val yearly = Phase(39_990_000L, "$39.99", "P1Y")

    private val monthlyBase = Offer("p1m", null, "p1m-base", listOf(monthly))
    private val monthlyTrial = Offer("p1m", "trial", "p1m-trial", listOf(freeTrial("P3D"), monthly))
    private val yearlyBase = Offer("p1y", null, "p1y-base", listOf(yearly))
    private val yearlyTrial = Offer("p1y", "trial", "p1y-trial", listOf(freeTrial("P1W"), yearly))

    private val offerFirst = TestData.subscription("sub", listOf(monthlyTrial, monthlyBase, yearlyTrial, yearlyBase))
    private val basePlanFirst = TestData.subscription("sub", listOf(monthlyBase, monthlyTrial, yearlyBase, yearlyTrial))
    private val bothOrders = listOf(offerFirst, basePlanFirst)

    // the user already used the trial: Play omits the offer and returns only the base plans
    private val trialNotReturned = TestData.subscription("sub", listOf(monthlyBase, yearlyBase))

    // --- selection rule ---

    @Test
    fun `without offer selects the base plan in either order`() {
        bothOrders.forEach { details ->
            assertEquals("p1m-base", details.getSubscriptionOffer(basePlanId = "p1m", withoutOffer = true)?.offerToken)
            assertEquals("p1y-base", details.getSubscriptionOffer(basePlanId = "p1y", withoutOffer = true)?.offerToken)
        }
    }

    @Test
    fun `offer id selects the offer in either order`() {
        bothOrders.forEach { details ->
            assertEquals("p1m-trial", details.getSubscriptionOffer(basePlanId = "p1m", offerId = "trial")?.offerToken)
            assertEquals("p1y-trial", details.getSubscriptionOffer(basePlanId = "p1y", offerId = "trial")?.offerToken)
        }
    }

    @Test
    fun `base plan alone keeps selecting the first entry of that base plan`() {
        assertEquals("p1m-trial", offerFirst.getSubscriptionOffer(basePlanId = "p1m")?.offerToken)
        assertEquals("p1m-base", basePlanFirst.getSubscriptionOffer(basePlanId = "p1m")?.offerToken)
    }

    @Test
    fun `without offer and no base plan selects the first base plan`() {
        assertEquals("p1m-base", offerFirst.getSubscriptionOffer(withoutOffer = true)?.offerToken)
    }

    @Test
    fun `without offer combined with an offer id selects nothing`() {
        bothOrders.forEach { details ->
            assertNull(details.getSubscriptionOffer(basePlanId = "p1m", offerId = "trial", withoutOffer = true))
        }
    }

    @Test
    fun `offer not returned by the store selects nothing while the base plan is still found`() {
        assertNull(trialNotReturned.getSubscriptionOffer(basePlanId = "p1m", offerId = "trial"))
        assertEquals("p1m-base", trialNotReturned.getSubscriptionOffer(basePlanId = "p1m", withoutOffer = true)?.offerToken)
    }

    @Test
    fun `in-app product has no subscription offer`() {
        assertNull(TestData.inAppProduct("lifetime").getSubscriptionOffer(withoutOffer = true))
    }

    // --- prices ---

    @Test
    fun `price without offer is the base plan price in either order`() {
        bothOrders.forEach { details ->
            assertEquals("$4.99", details.getFormattedPrice(subscriptionBasePlanId = "p1m", subscriptionWithoutOffer = true))
            assertEquals("$39.99", details.getFormattedPrice(subscriptionBasePlanId = "p1y", subscriptionWithoutOffer = true))
            assertEquals(
                "$3.33",
                details.getFormattedPriceDivided(subscriptionBasePlanId = "p1y", divider = 12, subscriptionWithoutOffer = true)
            )
        }
    }

    @Test
    fun `price by base plan alone keeps the legacy first entry`() {
        // unchanged: with the trial offer listed first its free phase is returned
        assertEquals("Free", offerFirst.getFormattedPrice(subscriptionBasePlanId = "p1m"))
        assertEquals("$4.99", basePlanFirst.getFormattedPrice(subscriptionBasePlanId = "p1m"))
        assertEquals("$3.33", basePlanFirst.getFormattedPriceDivided(subscriptionBasePlanId = "p1y", divider = 12))
    }

    @Test
    fun `price of an offer phase`() {
        bothOrders.forEach { details ->
            assertEquals("Free", details.getFormattedPrice(subscriptionBasePlanId = "p1m", subscriptionOfferId = "trial"))
            assertEquals(
                "$4.99",
                details.getFormattedPrice(
                    subscriptionBasePlanId = "p1m",
                    subscriptionOfferId = "trial",
                    subscriptionPricingPhaseIndex = 1
                )
            )
        }
    }

    @Test
    fun `price without offer combined with an offer id is null`() {
        assertNull(
            basePlanFirst.getFormattedPrice(
                subscriptionBasePlanId = "p1m",
                subscriptionOfferId = "trial",
                subscriptionWithoutOffer = true
            )
        )
    }

    @Test
    fun `in-app price ignores subscription parameters`() {
        val inApp = TestData.inAppProduct("lifetime")
        assertEquals("$9.99", inApp.getFormattedPrice(subscriptionWithoutOffer = true))
        assertEquals("$4.99", inApp.getFormattedPriceDivided(divider = 2, subscriptionWithoutOffer = true))
    }

    // --- free trial helpers ---

    @Test
    fun `offer returned by the store`() {
        bothOrders.forEach { details ->
            assertTrue(details.hasSubscriptionOffer("p1m", "trial"))
            assertTrue(details.hasSubscriptionOffer(null, "trial"))
            assertFalse(details.hasSubscriptionOffer("p1m", "intro"))
        }
        assertFalse(trialNotReturned.hasSubscriptionOffer("p1m", "trial"))
    }

    @Test
    fun `free trial length`() {
        bothOrders.forEach { details ->
            assertEquals("P3D", details.getFreeTrialPeriod("p1m", "trial"))
            assertEquals(3, details.getFreeTrialDays("p1m", "trial"))
            assertEquals("P1W", details.getFreeTrialPeriod("p1y", "trial"))
            assertEquals(7, details.getFreeTrialDays("p1y", "trial"))
        }
    }

    @Test
    fun `free trial in months has a period but no day count`() {
        val details = TestData.subscription("sub", listOf(Offer("p1y", "trial", "t", listOf(freeTrial("P1M"), yearly))))
        assertEquals("P1M", details.getFreeTrialPeriod("p1y", "trial"))
        assertNull(details.getFreeTrialDays("p1y", "trial"))
    }

    @Test
    fun `free trial over several cycles is its total length`() {
        val details = TestData.subscription(
            "sub",
            listOf(Offer("p1m", "trial", "t", listOf(freeTrial("P1W", billingCycleCount = 2), monthly)))
        )
        assertEquals("P2W", details.getFreeTrialPeriod("p1m", "trial"))
        assertEquals(14, details.getFreeTrialDays("p1m", "trial"))
    }

    @Test
    fun `price after free trial`() {
        bothOrders.forEach { details ->
            assertEquals("$4.99", details.getFormattedPriceAfterFreeTrial("p1m", "trial"))
            assertEquals("$39.99", details.getFormattedPriceAfterFreeTrial("p1y", "trial"))
        }
    }

    @Test
    fun `price after free trial skips to the first paid phase`() {
        val intro = Phase(1_990_000L, "$1.99", "P1M", recurrenceMode = 2, billingCycleCount = 3)
        val details = TestData.subscription(
            "sub",
            listOf(Offer("p1m", "trial-intro", "t", listOf(freeTrial("P3D"), intro, monthly)))
        )
        assertEquals("$1.99", details.getFormattedPriceAfterFreeTrial("p1m", "trial-intro"))
    }

    @Test
    fun `no free trial when the offer is missing or has no free phase`() {
        assertNull(trialNotReturned.getFreeTrialPeriod("p1m", "trial"))
        assertNull(trialNotReturned.getFreeTrialDays("p1m", "trial"))
        assertNull(trialNotReturned.getFormattedPriceAfterFreeTrial("p1m", "trial"))

        val intro = TestData.subscription(
            "sub",
            listOf(Offer("p1m", "intro", "t", listOf(Phase(1_990_000L, "$1.99", "P1M", recurrenceMode = 2, billingCycleCount = 1), monthly)))
        )
        assertNull(intro.getFreeTrialPeriod("p1m", "intro"))
        assertNull(intro.getFreeTrialDays("p1m", "intro"))
        assertNull(intro.getFormattedPriceAfterFreeTrial("p1m", "intro"))
    }

    // --- ISO 8601 periods ---

    @Test
    fun `iso period parsing and days`() {
        assertEquals(3, IsoPeriod.parse("P3D")?.toDays())
        assertEquals(7, IsoPeriod.parse("P1W")?.toDays())
        assertEquals(10, IsoPeriod.parse("P1W3D")?.toDays())
        assertNull(IsoPeriod.parse("P1M")?.toDays())
        assertNull(IsoPeriod.parse("P1Y")?.toDays())
        assertNull(IsoPeriod.parse("P"))
        assertNull(IsoPeriod.parse("3D"))
        assertNull(IsoPeriod.parse("PT12H"))
        assertEquals("P2W", IsoPeriod.parse("P1W")?.times(2).toString())
        assertEquals("P1Y6M", IsoPeriod(1, 6, 0, 0).toString())
        assertEquals("P0D", IsoPeriod(0, 0, 0, 0).toString())
    }
}
