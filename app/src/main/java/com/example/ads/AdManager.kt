package com.example.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.appopen.AppOpenAd
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import java.util.Date

object AdManager {
    private const val TAG = "AdManager"
    
    // AdMob Test Unit IDs
    const val BANNER_AD_UNIT_ID = "ca-app-pub-3256333970191721/9555334075"
    private const val INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-3256333970191721/84359050892"
    private const val APP_OPEN_AD_UNIT_ID = "ca-app-pub-3256333970191721/2013931571"

    private var interstitialAd: InterstitialAd? = null
    private var isInterstitialLoading = false

    private var appOpenAd: AppOpenAd? = null
    private var isAppOpenLoading = false
    private var appOpenLoadTime: Long = 0

    fun initialize(context: Context) {
        MobileAds.initialize(context) { status ->
            Log.d(TAG, "AdMob Initialized: $status")
            // Load initial ads
            loadInterstitial(context.applicationContext)
            loadAppOpenAd(context.applicationContext)
        }
    }

    // --- Interstitial Ads ---
    
    fun loadInterstitial(context: Context) {
        if (isInterstitialLoading || interstitialAd != null) return
        isInterstitialLoading = true
        
        val adRequest = AdRequest.Builder().build()
        InterstitialAd.load(
            context.applicationContext,
            INTERSTITIAL_AD_UNIT_ID,
            adRequest,
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialAd = ad
                    isInterstitialLoading = false
                    Log.d(TAG, "Interstitial ad loaded successfully")
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    interstitialAd = null
                    isInterstitialLoading = false
                    Log.e(TAG, "Failed to load Interstitial ad: ${error.message}")
                }
            }
        )
    }

    fun showInterstitial(activity: Activity, onAdDismissed: () -> Unit) {
        val ad = interstitialAd
        if (ad != null) {
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    Log.d(TAG, "Interstitial ad dismissed")
                    interstitialAd = null
                    loadInterstitial(activity.applicationContext)
                    onAdDismissed()
                }

                override fun onAdFailedToShowFullScreenContent(error: AdError) {
                    Log.e(TAG, "Failed to show Interstitial ad: ${error.message}")
                    interstitialAd = null
                    loadInterstitial(activity.applicationContext)
                    onAdDismissed()
                }
            }
            ad.show(activity)
        } else {
            Log.d(TAG, "Interstitial ad not ready, proceeding directly")
            loadInterstitial(activity.applicationContext)
            onAdDismissed()
        }
    }

    // --- App Open Ads ---

    fun loadAppOpenAd(context: Context, showImmediatelyOnLoadActivity: Activity? = null) {
        if (isAppOpenLoading || isAppOpenAvailable()) {
            if (isAppOpenAvailable() && showImmediatelyOnLoadActivity != null) {
                showAppOpenAd(showImmediatelyOnLoadActivity)
            }
            return
        }
        isAppOpenLoading = true

        val request = AdRequest.Builder().build()
        AppOpenAd.load(
            context.applicationContext,
            APP_OPEN_AD_UNIT_ID,
            request,
            object : AppOpenAd.AppOpenAdLoadCallback() {
                override fun onAdLoaded(ad: AppOpenAd) {
                    appOpenAd = ad
                    isAppOpenLoading = false
                    appOpenLoadTime = Date().time
                    Log.d(TAG, "App Open ad loaded successfully")
                    
                    if (showImmediatelyOnLoadActivity != null) {
                        showAppOpenAd(showImmediatelyOnLoadActivity)
                    }
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    appOpenAd = null
                    isAppOpenLoading = false
                    Log.e(TAG, "Failed to load App Open ad: ${error.message}")
                }
            }
        )
    }

    private fun wasLoadTimeLessThanNHoursAgo(numHours: Long): Boolean {
        val dateDifference = Date().time - appOpenLoadTime
        val numMilliSecondsPerHour: Long = 3600000
        return dateDifference < (numMilliSecondsPerHour * numHours)
    }

    fun isAppOpenAvailable(): Boolean {
        return appOpenAd != null && wasLoadTimeLessThanNHoursAgo(4)
    }

    fun showAppOpenAd(activity: Activity) {
        val ad = appOpenAd
        if (isAppOpenAvailable() && ad != null) {
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    Log.d(TAG, "App Open ad dismissed")
                    appOpenAd = null
                    loadAppOpenAd(activity.applicationContext)
                }

                override fun onAdFailedToShowFullScreenContent(error: AdError) {
                    Log.e(TAG, "Failed to show App Open ad: ${error.message}")
                    appOpenAd = null
                    loadAppOpenAd(activity.applicationContext)
                }
            }
            ad.show(activity)
        } else {
            Log.d(TAG, "App Open ad not available, reloading")
            loadAppOpenAd(activity.applicationContext)
        }
    }
}
