package com.example.monetization

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "BillingManager"
const val PRODUCT_MONTHLY = "speakmate_premium_monthly"
const val PRODUCT_YEARLY = "speakmate_premium_yearly"

data class BillingUiState(
    val isConnected: Boolean = false,
    val products: List<ProductDetails> = emptyList(),
    val hasActivePlayPurchase: Boolean = false,
    val statusMessage: String = "Connecting to Google Play Billing...",
    val isLoading: Boolean = false
)

class BillingManager(
    context: Context,
    private val onVerifiedEntitlementChanged: (Boolean, String) -> Unit
) {
    private val appContext = context.applicationContext

    private val _state = MutableStateFlow(BillingUiState())
    val state: StateFlow<BillingUiState> = _state.asStateFlow()

    private val purchasesUpdatedListener = PurchasesUpdatedListener { billingResult, purchases ->
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                purchases?.forEach { handlePurchase(it) }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _state.value = _state.value.copy(
                    isLoading = false,
                    statusMessage = "Purchase cancelled. Your current plan remains unchanged."
                )
            }
            else -> {
                Log.w(TAG, "Play Billing response ${billingResult.responseCode}: ${billingResult.debugMessage}")
                _state.value = _state.value.copy(
                    isLoading = false,
                    statusMessage = "Google Play Billing could not complete the request (code ${billingResult.responseCode})."
                )
            }
        }
    }

    private val billingClient: BillingClient = BillingClient.newBuilder(appContext)
        .setListener(purchasesUpdatedListener)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .enablePrepaidPlans()
                .build()
        )
        .build()

    fun startConnection() {
        if (billingClient.isReady) {
            queryProductsAndActivePurchases()
            return
        }
        _state.value = _state.value.copy(isLoading = true)
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    _state.value = _state.value.copy(
                        isConnected = true,
                        isLoading = false,
                        statusMessage = "Connected to Google Play Billing."
                    )
                    queryProductsAndActivePurchases()
                } else {
                    Log.w(TAG, "Billing setup unavailable: ${result.responseCode} ${result.debugMessage}")
                    _state.value = _state.value.copy(
                        isConnected = false,
                        isLoading = false,
                        statusMessage = "Google Play Store is required to load live subscription plans."
                    )
                }
            }

            override fun onBillingServiceDisconnected() {
                _state.value = _state.value.copy(
                    isConnected = false,
                    statusMessage = "Play Billing service disconnected."
                )
            }
        })
    }

    fun queryProductsAndActivePurchases() {
        if (!billingClient.isReady) return
        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_MONTHLY)
                .setProductType(BillingClient.ProductType.SUBS)
                .build(),
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_YEARLY)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        )
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        billingClient.queryProductDetailsAsync(params) { result, detailsList ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                val msg = if (detailsList.isEmpty()) {
                    "Play Billing ready. Configure '$PRODUCT_MONTHLY' and '$PRODUCT_YEARLY' in Play Console to enable live checkout."
                } else {
                    "Play Store subscription plans loaded."
                }
                _state.value = _state.value.copy(
                    products = detailsList,
                    statusMessage = msg
                )
            }
        }

        val subsQuery = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        billingClient.queryPurchasesAsync(subsQuery) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                val active = purchases.firstOrNull { it.purchaseState == Purchase.PurchaseState.PURCHASED }
                if (active != null) {
                    handlePurchase(active)
                } else {
                    _state.value = _state.value.copy(hasActivePlayPurchase = false)
                }
            }
        }
    }

    fun launchSubscriptionFlow(activity: Activity?, productDetails: ProductDetails) {
        if (activity == null) {
            _state.value = _state.value.copy(statusMessage = "Unable to open Google Play sheet without an Activity.")
            return
        }
        val offerToken = productDetails.subscriptionOfferDetails?.firstOrNull()?.offerToken
        if (offerToken.isNullOrBlank()) {
            _state.value = _state.value.copy(statusMessage = "No active Play Console offer found for this plan.")
            return
        }
        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(productDetails)
            .setOfferToken(offerToken)
            .build()
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .build()
        billingClient.launchBillingFlow(activity, flowParams)
    }

    private fun handlePurchase(purchase: Purchase) {
        if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
            val tier = if (purchase.products.contains(PRODUCT_YEARLY)) "PREMIUM_YEARLY" else "PREMIUM_MONTHLY"
            if (!purchase.isAcknowledged) {
                val ackParams = AcknowledgePurchaseParams.newBuilder()
                    .setPurchaseToken(purchase.purchaseToken)
                    .build()
                billingClient.acknowledgePurchase(ackParams) { ackResult ->
                    if (ackResult.responseCode == BillingClient.BillingResponseCode.OK) {
                        _state.value = _state.value.copy(
                            hasActivePlayPurchase = true,
                            statusMessage = "Google Play Premium subscription active."
                        )
                        onVerifiedEntitlementChanged(true, tier)
                    }
                }
            } else {
                _state.value = _state.value.copy(
                    hasActivePlayPurchase = true,
                    statusMessage = "Google Play Premium subscription active."
                )
                onVerifiedEntitlementChanged(true, tier)
            }
        } else if (purchase.purchaseState == Purchase.PurchaseState.PENDING) {
            _state.value = _state.value.copy(
                statusMessage = "Payment pending confirmation in Google Play."
            )
        }
    }

    fun endConnection() {
        try {
            billingClient.endConnection()
        } catch (_: Exception) {
        }
    }
}
