package com.example.monetization

import android.app.Activity
import android.content.Context
import android.os.Build
import android.util.Log
import android.webkit.WebView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "AdManager"

class AdManager(context: Context) {
    private val appContext = context.applicationContext
    private var rewardedAd: RewardedAd? = null
    @Volatile
    private var initialized = false

    private val _isRewardedReady = MutableStateFlow(false)
    val isRewardedReady: StateFlow<Boolean> = _isRewardedReady.asStateFlow()

    private val _adStatus = MutableStateFlow<String?>(null)
    val adStatus: StateFlow<String?> = _adStatus.asStateFlow()

    private fun canInitializeAds(): Boolean {
        return try {
            val gmsAvailable = GoogleApiAvailability.getInstance()
                .isGooglePlayServicesAvailable(appContext) == ConnectionResult.SUCCESS
            val hasWebView = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WebView.getCurrentWebViewPackage() != null
            } else {
                true
            }
            gmsAvailable && hasWebView
        } catch (e: Exception) {
            Log.w(TAG, "Ad environment check failed: ${e.message}")
            false
        }
    }

    fun initializeIfNeeded(isPremium: Boolean = false, adsEnabled: Boolean = true) {
        if (initialized || isPremium || !adsEnabled) return
        initialize()
    }

    fun initialize() {
        if (initialized) return
        if (!canInitializeAds()) {
            Log.w(TAG, "Play Services or WebView unavailable; skipping MobileAds initialization.")
            return
        }
        try {
            initialized = true
            // Respect age-appropriate and policy-compliant request config
            val config = RequestConfiguration.Builder()
                .setMaxAdContentRating(RequestConfiguration.MAX_AD_CONTENT_RATING_G)
                .build()
            MobileAds.setRequestConfiguration(config)
            MobileAds.initialize(appContext) {
                loadRewardedAd()
            }
        } catch (e: Exception) {
            initialized = false
            Log.w(TAG, "MobileAds init skipped/failed: ${e.message}")
        }
    }

    fun loadRewardedAd() {
        if (!initialized) {
            initialize()
            if (!initialized) return
        }
        try {
            val unitId = appContext.getString(R.string.admob_rewarded_unit_id)
            val request = AdRequest.Builder().build()
            RewardedAd.load(
                appContext,
                unitId,
                request,
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        rewardedAd = ad
                        _isRewardedReady.value = true
                        _adStatus.value = null
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        rewardedAd = null
                        _isRewardedReady.value = false
                        Log.w(TAG, "Rewarded ad failed to load: ${error.message}")
                    }
                }
            )
        } catch (e: Exception) {
            Log.w(TAG, "Rewarded ad load skipped: ${e.message}")
        }
    }

    fun showRewardedAd(
        activity: Activity?,
        isVoiceOrAssessmentActive: Boolean,
        isPremium: Boolean,
        onRewardEarned: () -> Unit,
        onUnavailable: (String) -> Unit
    ) {
        if (isPremium) {
            onUnavailable("Premium members enjoy unlimited ad-free access.")
            return
        }
        if (isVoiceOrAssessmentActive) {
            onUnavailable("Ads are paused during active speaking sessions.")
            return
        }
        if (activity == null) {
            onUnavailable("Unable to display ad without an Activity.")
            return
        }
        if (!initialized) {
            initialize()
        }
        val ad = rewardedAd
        if (ad == null) {
            loadRewardedAd()
            onUnavailable("Rewarded video is still loading. Please try again in a moment.")
            return
        }
        ad.show(activity) { _ ->
            onRewardEarned()
            rewardedAd = null
            _isRewardedReady.value = false
            loadRewardedAd()
        }
    }
}

@Composable
fun AdMobBanner(
    isPremium: Boolean,
    adsEnabled: Boolean,
    isVoiceOrAssessmentActive: Boolean,
    modifier: Modifier = Modifier
) {
    // Strictly never show ads to Premium users or during active AI conversations/assessments
    if (isPremium || !adsEnabled || isVoiceOrAssessmentActive) return

    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { ctx ->
            AdView(ctx).apply {
                setAdSize(AdSize.BANNER)
                adUnitId = ctx.getString(R.string.admob_banner_unit_id)
                try {
                    val gmsOk = GoogleApiAvailability.getInstance()
                        .isGooglePlayServicesAvailable(ctx) == ConnectionResult.SUCCESS
                    if (gmsOk) {
                        loadAd(AdRequest.Builder().build())
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Banner load skipped: ${e.message}")
                }
            }
        }
    )
}
