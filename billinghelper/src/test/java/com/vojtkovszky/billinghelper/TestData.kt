package com.vojtkovszky.billinghelper

import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import org.json.JSONArray
import org.json.JSONObject

/**
 * Builds real billing objects from the JSON the store returns, so tests run against the
 * library's own parsing instead of mocks.
 */
internal object TestData {

    // purchaseState in store JSON: 0 purchased, 4 pending.
    // itemLevel: products as Billing 9.2 item-level entries ("products" objects) instead of "productIds"
    fun purchase(
        token: String,
        products: List<String> = listOf("product"),
        orderId: String? = "GPA.$token",
        pending: Boolean = false,
        acknowledged: Boolean = false,
        itemLevel: Boolean = false,
    ): Purchase {
        val json = JSONObject()
            .put("packageName", "com.example")
        if (itemLevel) {
            json.put("products", JSONArray(products.map {
                JSONObject().put("productId", it).put("quantity", 1).put("autoRenewing", true)
            }))
        } else {
            json.put("productIds", JSONArray(products))
        }
        json
            .put("purchaseTime", 1_700_000_000_000L)
            .put("purchaseState", if (pending) 4 else 0)
            .put("purchaseToken", token)
            .put("acknowledged", acknowledged)
        orderId?.let { json.put("orderId", it) }
        return Purchase(json.toString(), "signature")
    }

    data class Phase(
        val priceMicros: Long = 4_990_000L,
        val formattedPrice: String = "$4.99",
        val billingPeriod: String = "P1M",
        // ProductDetails.RecurrenceMode: 1 infinite recurring, 2 finite recurring, 3 non recurring
        val recurrenceMode: Int = 1,
        val billingCycleCount: Int = 0,
    )

    // a free trial phase as Play returns it: no price, one finite cycle
    fun freeTrial(billingPeriod: String = "P3D", billingCycleCount: Int = 1) = Phase(
        priceMicros = 0L,
        formattedPrice = "Free",
        billingPeriod = billingPeriod,
        recurrenceMode = 2,
        billingCycleCount = billingCycleCount,
    )

    data class Offer(
        val basePlanId: String,
        val offerId: String?,
        val token: String,
        val phases: List<Phase> = listOf(Phase()),
    )

    fun subscription(productId: String, offers: List<Offer>): ProductDetails =
        productDetails(productId, BillingClient.ProductType.SUBS) { json ->
            json.put("subscriptionOfferDetails", JSONArray().apply {
                offers.forEach { offer ->
                    put(JSONObject()
                        .put("basePlanId", offer.basePlanId)
                        .apply { offer.offerId?.let { put("offerId", it) } }
                        .put("offerIdToken", offer.token)
                        .put("offerTags", JSONArray())
                        .put("pricingPhases", JSONArray().apply {
                            offer.phases.forEach { phase ->
                                put(JSONObject()
                                    .put("priceAmountMicros", phase.priceMicros)
                                    .put("priceCurrencyCode", "USD")
                                    .put("formattedPrice", phase.formattedPrice)
                                    .put("billingPeriod", phase.billingPeriod)
                                    .put("recurrenceMode", phase.recurrenceMode)
                                    .put("billingCycleCount", phase.billingCycleCount))
                            }
                        }))
                }
            })
        }

    fun inAppProduct(productId: String): ProductDetails =
        productDetails(productId, BillingClient.ProductType.INAPP) { json ->
            json.put("oneTimePurchaseOfferDetails", JSONObject()
                .put("priceAmountMicros", 9_990_000L)
                .put("priceCurrencyCode", "USD")
                .put("formattedPrice", "$9.99"))
        }

    // ProductDetails has no public constructor; the JSON one is what the library itself uses
    private fun productDetails(
        productId: String,
        type: String,
        extra: (JSONObject) -> Unit
    ): ProductDetails {
        val json = JSONObject()
            .put("productId", productId)
            .put("type", type)
            .put("title", "$productId (App)")
            .put("name", productId)
            .put("description", "description")
            .put("skuDetailsToken", "skuDetailsToken")
            .also(extra)
        val constructor = ProductDetails::class.java.getDeclaredConstructor(String::class.java)
        constructor.isAccessible = true
        return constructor.newInstance(json.toString())
    }
}
