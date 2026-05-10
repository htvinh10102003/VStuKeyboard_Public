package dev.patrickgold.florisboard.app.settings

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback

object VStuAdManager {
    private var rewardedAd: RewardedAd? = null
    private const val TAG = "VStuAdManager"

    // 🔥 ID Test của Google. Khi nào app lên Store thì thay ID thật vào đây nhé Vinh.
    private const val AD_UNIT_ID = "ca-app-pub-9810716504618887/9093725722"

    fun initialize(context: Context) {
        MobileAds.initialize(context) {
            // Khởi tạo xong thì tải sẵn 1 video luôn cho nóng
            loadRewardedAd(context)
        }
    }

    private fun loadRewardedAd(context: Context) {
        val adRequest = AdRequest.Builder().build()
        RewardedAd.load(context, AD_UNIT_ID, adRequest, object : RewardedAdLoadCallback() {
            override fun onAdFailedToLoad(adError: LoadAdError) {
                Log.d(TAG, "Lỗi tải quảng cáo: ${adError.message}")
                rewardedAd = null
            }

            override fun onAdLoaded(ad: RewardedAd) {
                Log.d(TAG, "Quảng cáo đã sẵn sàng!")
                rewardedAd = ad
            }
        })
    }

    fun showRewardedAd(activity: Activity, onRewardEarned: () -> Unit, onAdClosed: () -> Unit) {
        if (rewardedAd != null) {
            rewardedAd?.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdDismissedFullScreenContent() {
                    Log.d(TAG, "Người dùng đã đóng quảng cáo.")
                    rewardedAd = null
                    // Đóng xong thì tải cái mới để dành lần sau
                    loadRewardedAd(activity)
                    onAdClosed()
                }

                override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                    Log.d(TAG, "Không thể hiển thị quảng cáo: ${adError.message}")
                    rewardedAd = null
                    onAdClosed()
                }
            }

            rewardedAd?.show(activity) { _ ->
                // 🔥 THÀNH CÔNG: Người dùng đã xem hết video
                onRewardEarned()
            }
        } else {
            Log.d(TAG, "Quảng cáo chưa tải xong hoặc bị lỗi.")
            // Tải lại để lần sau user bấm thì có
            loadRewardedAd(activity)
            onAdClosed()
        }
    }
}
