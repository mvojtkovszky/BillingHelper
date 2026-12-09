# BillingHelper
Simplify the use of Google Play Billing Library (v9.2.1). 
Handles client connection, querying product details, owned purchases, different purchase types, 
acknowledging purchases, verify purchase signatures etc.

## How does it work?
Make sure your `Activity`/`Fragment` implements `BillingListener` and initializes `BillingHelper`
``` kotlin
class MainActivity: AppCompatActivity(), BillingListener {

    lateinit var billing: BillingHelper

    override fun onCreate(savedInstanceState: Bundle?, persistentState: PersistableBundle?) {
        super.onCreate(savedInstanceState, persistentState)

        // Construct helper - by default, connection will be initialized immediately with product 
        // details and owned purchases queried. All events are reported via billingListener.
        // At least one of productInAppPurchases or productSubscriptions is required.
        // For more configuration options, check BillingHelper constructor parameters.
        billing = BillingHelper(
            context = this, 
            productInAppPurchases = listOf("inAppPurchaseProductName1", "inAppPurchaseProductName2"),
            productSubscriptions = listOf("subscriptionProductName"),
            billingListener = this
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        // make sure to clean it up when you're done
        billing.endClientConnection()
    }

    override fun onBillingEvent(event: BillingEvent, message: String?) {
        // receive an event based on calls to billing
    }
}
```

<br/>Use any of its public methods or attributes, `BillingHelper` will do all the heavy lifting and always report changes via `BillingListener`
``` kotlin
fun consumePurchase(purchase: Purchase)
fun endClientConnection()
fun getPurchasesWithProductName(productName: String): List<Purchase>
fun getProductDetails(productName: String): ProductDetails?
fun getUnfetchedProducts(): List<UnfetchedProduct>
fun isPurchased(productName: String): Boolean
fun isPurchasedAnyOf(vararg productNames: String): Boolean
fun launchPurchaseFlow(
    activity: Activity,
    productName: String,
    subscriptionParams: SubscriptionPurchaseParams? = null,
    obfuscatedAccountId: String? = null,
    obfuscatedProfileId: String? = null,
    isOfferPersonalized: Boolean? = null
)
fun initClientConnection(queryProductDetailsOnConnected: Boolean, queryOwnedPurchasesOnConnected: Boolean)
fun initQueryOwnedPurchases(includeSuspendedSubscriptions: Boolean = false)
fun initQueryProductDetails()
fun acknowledgePurchases(purchases: List<Purchase>)
fun isFeatureSupported(feature: String): Boolean
fun addBillingListener(listener: BillingListener)
fun removeBillingListener(listener: BillingListener)

var queryProductDetailsOnConnected: Boolean
var queryOwnedPurchasesOnConnected: Boolean
var autoAcknowledgePurchases: Boolean
var enableLogging: Boolean

var billingClient: BillingClient
    private set
val billingReady: Boolean
val connectionState: Int
var purchasesQueried: Boolean
    private set
var productDetailsQueried: Boolean
    private set
var isConnectionFailure: Boolean
    private set
val purchasesPresentable: Boolean
```

<br/>`BillingEvent` includes all of the things you might be interested in, served via `BillingListener`
``` kotlin
enum class BillingEvent {
    BILLING_CONNECTED,
    BILLING_CONNECTION_FAILED,
    BILLING_DISCONNECTED,
    QUERY_PRODUCT_DETAILS_COMPLETE,
    QUERY_PRODUCT_DETAILS_FAILED,
    QUERY_OWNED_PURCHASES_COMPLETE,
    QUERY_OWNED_PURCHASES_FAILED,
    PURCHASE_COMPLETE,
    PURCHASE_FAILED,
    PURCHASE_CANCELLED,
    PURCHASE_ACKNOWLEDGE_SUCCESS,
    PURCHASE_ACKNOWLEDGE_FAILED,
    CONSUME_PURCHASE_SUCCESS,
    CONSUME_PURCHASE_FAILED
}
```

<br/>`ProductDetails` extensions format prices and pick subscription offers
``` kotlin
val details = billing.getProductDetails(yourProductName)
// Get formatted price for a product
val formattedPrice = details?.getFormattedPrice() // "16.80 EUR"
val dividedPrice = details?.getFormattedPriceDivided(divider = 4) // "4.20 EUR"
// The offer a purchase or price uses: by base plan, by offer, or the base plan itself withoutOffer
val offer = details?.getSubscriptionOffer(basePlanId = "p1y", withoutOffer = true)

// Other helpers
details?.isSubscription()
details?.isInAppPurchase()
purchase.isPurchased() // a Purchase in the PURCHASED state
```

### Subscriptions with a free-trial offer
Set up one base plan per period (for example `p1m`, `p1y`) with a free-trial offer on it (for example `trial`),
so each plan has one price. Play lists a base plan itself as an offer with no offer id next to its offers,
in no defined order, so name the offer or ask for the base plan `withoutOffer`:
``` kotlin
val details = billing.getProductDetails("premium") ?: return

// Play only returns the trial offer to users who are eligible for it
val trialAvailable = details.hasSubscriptionOffer(basePlanId = "p1y", offerId = "trial")

// buy with the free trial
billing.launchPurchaseFlow(activity, "premium",
    subscriptionParams = SubscriptionPurchaseParams(basePlanId = "p1y", offerId = "trial"))
// buy the same plan without the free trial
billing.launchPurchaseFlow(activity, "premium",
    subscriptionParams = SubscriptionPurchaseParams(basePlanId = "p1y", withoutOffer = true))

// the plan's price, never the trial's free phase
val price = details.getFormattedPrice(subscriptionBasePlanId = "p1y", subscriptionWithoutOffer = true) // "$39.99"
val perMonth = details.getFormattedPriceDivided(subscriptionBasePlanId = "p1y", divider = 12,
    subscriptionWithoutOffer = true) // "$3.33"
// the trial's length and what is charged after it
val trialPeriod = details.getFreeTrialPeriod(basePlanId = "p1y", offerId = "trial") // "P3D"
val trialDays = details.getFreeTrialDays(basePlanId = "p1y", offerId = "trial") // 3, null if given in months or years
val priceAfterTrial = details.getFormattedPriceAfterFreeTrial(basePlanId = "p1y", offerId = "trial") // "$39.99"
```

## Best practices
Since library caches latest state of products and purchases as they are known to an instance based 
on the data requested, it's suggested to rely on a **single instance** of BillingHelper in your app.
<br/>
Otherwise you may need to check for the latest information before using the purchased items or 
item details (manually handle the Optimistic Concurrency Control).


## Great! How do I get started?
Make sure root build.gradle repositories include JitPack
``` gradle
allprojects {
    repositories {
        maven { url 'https://jitpack.io' }
    }
}
```

And BillingHelper dependency is added to app build.gradle
``` gradle
dependencies {
    implementation "com.github.mvojtkovszky:BillingHelper:$latest_version"
}
```
