package dev.patrickgold.florisboard.app.settings

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.*
import android.widget.Toast

object VStuBillingManager : PurchasesUpdatedListener {
    private const val TAG = "VStuBilling"

    // 🔥 ID Sản phẩm Mua một lần trên Play Console
    const val ID_PLUS_LIFETIME = "vstu_plus_lifetime"
    const val ID_PRO_LIFETIME = "vstu_pro_lifetime"

    private lateinit var billingClient: BillingClient
    private val productDetailsMap = mutableMapOf<String, ProductDetails>()

    fun initialize(context: Context) {
        billingClient = BillingClient.newBuilder(context)
            .setListener(this)
            .enablePendingPurchases()
            .build()
        startConnection()
    }

    private fun startConnection() {
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    queryProducts()
                }
            }
            override fun onBillingServiceDisconnected() {
                startConnection()
            }
        })
    }

    private fun queryProducts() {
        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(ID_PLUS_LIFETIME)
                .setProductType(BillingClient.ProductType.INAPP) // 🔥 CHỐT: Mua một lần
                .build(),
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(ID_PRO_LIFETIME)
                .setProductType(BillingClient.ProductType.INAPP) // 🔥 CHỐT: Mua một lần
                .build()
        )

        val params = QueryProductDetailsParams.newBuilder().setProductList(productList).build()
        billingClient.queryProductDetailsAsync(params) { _, list ->
            list.forEach { productDetailsMap[it.productId] = it }
        }
    }

    fun launchBillingFlow(activity: Activity, productId: String) {
        val productDetails = productDetailsMap[productId]

        // 🔥 NẾU KHÔNG TÌM THẤY SẢN PHẨM TRÊN GOOGLE PLAY, BÁO LỖI NGAY
        if (productDetails == null) {
            Log.e(TAG, "Lỗi nặng: Không tìm thấy gói $productId trên Google Play!")
            Toast.makeText(activity, "Chưa lấy được bảng giá từ Google Play. Hãy thử lại sau!", Toast.LENGTH_LONG).show()
            return
        }

        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(productDetails)
            .build()

        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .build()

        billingClient.launchBillingFlow(activity, flowParams)
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: List<Purchase>?) {
        if (result.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) {
            for (purchase in purchases) {
                handlePurchase(purchase)
            }
        }
    }

    private fun handlePurchase(purchase: Purchase) {
        // Đối với hàng mua một lần, phải Acknowledge để không bị hoàn tiền sau 3 ngày
        if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED && !purchase.isAcknowledged) {
            val params = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken)
                .build()

            billingClient.acknowledgePurchase(params) { result ->
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    // Cập nhật Tier lên Firebase
                    val tier = if (purchase.products.contains(ID_PLUS_LIFETIME)) UserTier.PLUS else UserTier.PRO
                    VStuUserManager.upgradeTier(tier) {
                        Log.d(TAG, "Đã kích hoạt vĩnh viễn gói: $tier")
                    }
                }
            }
        }
    }
}
