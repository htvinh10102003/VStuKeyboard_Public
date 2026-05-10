package dev.patrickgold.florisboard.app.settings.media

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import dev.patrickgold.florisboard.app.settings.UserTier
import dev.patrickgold.florisboard.app.settings.VStuUserManager

object VStuInterstitialAdManager {
    private var mInterstitialAd: InterstitialAd? = null
    private const val TAG = "VStuInterstitialAd"

    // ID thật của ông - Giữ nguyên nhé
    private const val AD_UNIT_ID = "ca-app-pub-9810716504618887/6352012315"

    private var actionCount = 0
    private var shareActionCount = 0

    fun loadAd(context: Context) {
        val adRequest = AdRequest.Builder().build()
        InterstitialAd.load(context, AD_UNIT_ID, adRequest, object : InterstitialAdLoadCallback() {
            override fun onAdFailedToLoad(adError: LoadAdError) {
                Log.e(TAG, "Lỗi load quảng cáo: ${adError.message}")
                mInterstitialAd = null
            }
            override fun onAdLoaded(interstitialAd: InterstitialAd) {
                Log.d(TAG, "Đã nạp sẵn quảng cáo trung gian.")
                mInterstitialAd = interstitialAd
            }
        })
    }

    // Kiểm tra xem lượt share tới có bị dính "Cổng chào" không
    fun isThresholdReached(count: Int, threshold: Int = 5): Boolean {
        val currentTier = VStuUserManager.currentTier
        if (currentTier == UserTier.PLUS || currentTier == UserTier.PRO) return false
        return (shareActionCount + count) >= threshold
    }

    // Cộng dồn lượt share mà không hiện Ads (Dành cho trường hợp chưa đủ 5 cái)
    fun incrementShareCount(count: Int) {
        shareActionCount += count
        Log.d(TAG, "Cộng dồn share ngầm: $shareActionCount/5")
    }

    // Hiện quảng cáo cho đường Editor (Ngưỡng 3)
    fun showAdIfEligible(activity: Activity, onFinished: () -> Unit) {
        showAdInternal(activity, count = 1, threshold = 3, isSharePath = false, onFinished)
    }

    // Hiện quảng cáo cho đường Share (Ngưỡng 5)
    fun showAdForShare(activity: Activity, count: Int, threshold: Int = 5, onFinished: () -> Unit) {
        showAdInternal(activity, count, threshold, isSharePath = true, onFinished)
    }

    private fun showAdInternal(
        activity: Activity,
        count: Int,
        threshold: Int,
        isSharePath: Boolean,
        onFinished: () -> Unit
    ) {
        val currentTier = VStuUserManager.currentTier
        if (currentTier == UserTier.PLUS || currentTier == UserTier.PRO) {
            onFinished()
            return
        }

        if (isSharePath) shareActionCount += count else actionCount += count
        val currentCount = if (isSharePath) shareActionCount else actionCount

        if (currentCount >= threshold) {
            if (mInterstitialAd != null) {
                mInterstitialAd?.fullScreenContentCallback = object: FullScreenContentCallback() {
                    override fun onAdDismissedFullScreenContent() {
                        resetCounter(isSharePath)
                        mInterstitialAd = null
                        loadAd(activity)
                        onFinished()
                    }
                    override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                        resetCounter(isSharePath)
                        mInterstitialAd = null
                        loadAd(activity)
                        onFinished()
                    }
                }
                mInterstitialAd?.show(activity)
            } else {
                Log.d(TAG, "Ads chưa sẵn sàng (vẫn reset để user không bị lặp ads).")
                resetCounter(isSharePath)
                loadAd(activity)
                onFinished()
            }
        } else {
            onFinished()
        }
    }

    private fun resetCounter(isSharePath: Boolean) {
        if (isSharePath) shareActionCount = 0 else actionCount = 0
    }
}
