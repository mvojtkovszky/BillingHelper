@file:Suppress("unused")

package com.vojtkovszky.billinghelper

import com.android.billingclient.api.ProductDetails

/**
 * Returns the entry of [ProductDetails.getSubscriptionOfferDetails] selected by the given parameters,
 * or null if none matches or the product is not a subscription.
 *
 * Play lists every base plan as an entry of its own, whose `offerId` is null, next to the entries of
 * the offers on that base plan. The order of the entries is not defined. This is the one selection
 * rule used by [SubscriptionPurchaseParams], [getFormattedPrice], [getFormattedPriceDivided] and the
 * free-trial helpers:
 * - [basePlanId]: only entries of this base plan. Null means any base plan.
 * - [offerId]: only the entry of this offer. Null means any entry, the base plan itself or any offer.
 * - [withoutOffer]: only the base plan itself, without any offer (the entry whose `offerId` is null).
 *   Use it to buy or price a base plan when an offer, such as a free trial, also exists on it.
 *   Combined with a non-null [offerId] nothing matches.
 *
 * Of the matching entries the first one in the store's list is returned. Use [offerId] or
 * [withoutOffer] when a base plan has offers, otherwise the entry returned may be either.
 */
fun ProductDetails.getSubscriptionOffer(
    basePlanId: String? = null,
    offerId: String? = null,
    withoutOffer: Boolean = false
): ProductDetails.SubscriptionOfferDetails? {
    return subscriptionOfferDetails?.firstOrNull { offer ->
        (basePlanId == null || offer.basePlanId == basePlanId) &&
                (offerId == null || offer.offerId == offerId) &&
                (!withoutOffer || offer.offerId == null)
    }
}

/**
 * Determine whether the store currently returns offer [offerId] of base plan [basePlanId]
 * (any base plan if null). Play only returns the offers the user is eligible for, so this is the
 * eligibility check for an offer, such as a free trial the user has not used yet.
 * Note that product details must be queried again to reflect a change in eligibility.
 */
fun ProductDetails.hasSubscriptionOffer(basePlanId: String?, offerId: String): Boolean =
    getSubscriptionOffer(basePlanId = basePlanId, offerId = offerId) != null

/**
 * Returns the length of the free trial of offer [offerId] on base plan [basePlanId] (any base plan
 * if null) as an ISO 8601 period, for example "P3D", "P1W" or "P1M". The free trial is the first
 * pricing phase with a price of zero. A trial phase repeating over several billing cycles is
 * returned as its total length.
 *
 * @return the period, or null if the offer is not returned by the store (see [hasSubscriptionOffer])
 *         or has no free phase.
 */
fun ProductDetails.getFreeTrialPeriod(basePlanId: String?, offerId: String): String? {
    val phase = getSubscriptionOffer(basePlanId = basePlanId, offerId = offerId)
        ?.getFreeTrialPhase() ?: return null
    val cycles = phase.billingCycleCount
    if (cycles <= 1) return phase.billingPeriod
    return IsoPeriod.parse(phase.billingPeriod)?.times(cycles)?.toString() ?: phase.billingPeriod
}

/**
 * Same as [getFreeTrialPeriod], but returns the length in days.
 *
 * @return number of days, or null if there is no free trial or its length is given in months or
 *         years, which have no fixed number of days (use [getFreeTrialPeriod] then).
 */
fun ProductDetails.getFreeTrialDays(basePlanId: String?, offerId: String): Int? =
    getFreeTrialPeriod(basePlanId, offerId)?.let { IsoPeriod.parse(it)?.toDays() }

/**
 * Returns the formatted price of the first paid pricing phase of offer [offerId] on base plan
 * [basePlanId] (any base plan if null) that follows its free trial, for example "$4.99".
 * For an offer that only adds a free trial this is the price of the base plan.
 *
 * @return formatted price, or null if the offer is not returned by the store, has no free phase
 *         or no paid phase after it.
 */
fun ProductDetails.getFormattedPriceAfterFreeTrial(basePlanId: String?, offerId: String): String? {
    val phases = getSubscriptionOffer(basePlanId = basePlanId, offerId = offerId)
        ?.pricingPhases?.pricingPhaseList ?: return null
    val trialIndex = phases.indexOfFirst { it.priceAmountMicros == 0L }
    if (trialIndex < 0) return null
    return phases.drop(trialIndex + 1).firstOrNull { it.priceAmountMicros > 0L }?.formattedPrice
}

// first pricing phase with no price
private fun ProductDetails.SubscriptionOfferDetails.getFreeTrialPhase(): ProductDetails.PricingPhase? =
    pricingPhases.pricingPhaseList.firstOrNull { it.priceAmountMicros == 0L }

/**
 * The parts of an ISO 8601 period as Play uses them for billing periods ("P3D", "P1W", "P1M", "P1Y").
 * java.time.Period needs API 26, the library supports API 23.
 */
internal data class IsoPeriod(val years: Int, val months: Int, val weeks: Int, val days: Int) {

    operator fun times(factor: Int) = IsoPeriod(years * factor, months * factor, weeks * factor, days * factor)

    // null when given in months or years, which have no fixed number of days
    fun toDays(): Int? = if (years != 0 || months != 0) null else weeks * 7 + days

    override fun toString(): String = buildString {
        append('P')
        if (years != 0) append(years).append('Y')
        if (months != 0) append(months).append('M')
        if (weeks != 0) append(weeks).append('W')
        if (days != 0 || length == 1) append(days).append('D')
    }

    companion object {
        private val regex = """^P(?:(\d+)Y)?(?:(\d+)M)?(?:(\d+)W)?(?:(\d+)D)?$""".toRegex()

        fun parse(period: String): IsoPeriod? {
            val match = regex.matchEntire(period.trim().uppercase()) ?: return null
            val parts = match.groupValues.drop(1)
            if (parts.all { it.isEmpty() }) return null
            val (years, months, weeks, days) = parts.map { it.toIntOrNull() ?: 0 }
            return IsoPeriod(years, months, weeks, days)
        }
    }
}
