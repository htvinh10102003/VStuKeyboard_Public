package dev.patrickgold.florisboard.app.settings.media

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint

object StickerEffectUtils {

    /**
     * Hàm ma thuật: Biến ảnh bóc nền thành Sticker thật sự.
     * Thêm viền trắng (Outline) và bóng đổ (Shadow) bao quanh ảnh trong suốt.
     */
    fun applyStickerEffect(
        original: Bitmap,
        outlineSize: Float = 15f,
        outlineColor: Int = Color.WHITE,
        shadowSize: Float = 10f,
        shadowColor: Int = Color.parseColor("#40000000") // Đen mờ 25%
    ): Bitmap {
        // Tăng kích thước khung vẽ để có chỗ chứa viền và bóng (không bị cắt lẹm)
        val margin = (outlineSize + shadowSize + 5).toInt()
        val outBitmap = Bitmap.createBitmap(
            original.width + margin * 2,
            original.height + margin * 2,
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(outBitmap)

        // 1. Trích xuất hình dáng của ảnh (Alpha channel)
        val alphaBitmap = original.extractAlpha()

        // 2. VẼ BÓNG ĐỔ (SHADOW)
        val shadowPaint = Paint().apply {
            color = shadowColor
            maskFilter = BlurMaskFilter(shadowSize, BlurMaskFilter.Blur.NORMAL)
        }
        // Vẽ bóng đổ lệch xuống dưới một chút (offset Y)
        canvas.drawBitmap(alphaBitmap, margin.toFloat(), margin.toFloat() + shadowSize / 2, shadowPaint)

        // 3. VẼ VIÈN TRẮNG (OUTLINE)
        val outlinePaint = Paint().apply {
            color = outlineColor
            style = Paint.Style.STROKE
            strokeWidth = outlineSize
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        // Mẹo: Vẽ viền dày bằng cách fill và stroke cục alpha
        val fillPaint = Paint().apply {
            color = outlineColor
            style = Paint.Style.FILL
        }
        canvas.drawBitmap(alphaBitmap, margin.toFloat(), margin.toFloat(), outlinePaint)
        canvas.drawBitmap(alphaBitmap, margin.toFloat(), margin.toFloat(), fillPaint)

        // 4. VẼ ẢNH GỐC ĐÈ LÊN TRÊN CÙNG
        canvas.drawBitmap(original, margin.toFloat(), margin.toFloat(), null)

        // Dọn dẹp RAM
        alphaBitmap.recycle()

        return outBitmap
    }
}
