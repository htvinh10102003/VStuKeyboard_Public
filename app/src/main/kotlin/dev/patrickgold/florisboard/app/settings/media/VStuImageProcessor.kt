package dev.patrickgold.florisboard.app.settings.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.ByteBufferExtractor
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.imagesegmenter.ImageSegmenter
import com.google.mediapipe.tasks.vision.imagesegmenter.ImageSegmenter.ImageSegmenterOptions

object VStuImageProcessor {
    private var segmenter: ImageSegmenter? = null
    private var isInitialized = false
    private var isError = false

    // Khởi tạo AI Offline 1 lần duy nhất
    fun initialize(context: Context) {
        if (isInitialized || isError) return
        try {
            // 🔥 LÁ CHẮN 1: Kiểm tra file tflite có thực sự tồn tại trong assets không trước khi gọi C++
            val assetExists = context.assets.list("")?.contains("selfie_segmenter.tflite") == true
            if (!assetExists) {
                android.util.Log.e("VStuImageProcessor", "❌ KHÔNG TÌM THẤY FILE selfie_segmenter.tflite TRONG ASSETS!")
                isError = true
                return
            }

            val baseOptions = BaseOptions.builder().setModelAssetPath("selfie_segmenter.tflite").build()
            val options = ImageSegmenterOptions.builder()
                .setBaseOptions(baseOptions)
                .setOutputCategoryMask(true)
                .setOutputConfidenceMasks(false)
                .build()

            segmenter = ImageSegmenter.createFromOptions(context, options)
            isInitialized = true
        } catch (e: Exception) {
            e.printStackTrace()
            isError = true
        } catch (t: Throwable) { // 🔥 LÁ CHẮN 2: Bắt sống lỗi sập lõi C++ (Fatal Signal)
            t.printStackTrace()
            isError = true
        }
    }

    // Hàm xử lý bóc nền
    fun process(source: Bitmap): Bitmap {
        val currentSegmenter = segmenter ?: return source
        try {
            val mpImage = BitmapImageBuilder(source).build()
            val result = currentSegmenter.segment(mpImage)

            if (!result.categoryMask().isPresent) return source
            val maskImage = result.categoryMask().get()

            // Trích xuất Mask thành ma trận Byte
            val byteBuffer = ByteBufferExtractor.extract(maskImage)

            val width = source.width
            val height = source.height
            val pixels = IntArray(width * height)
            source.getPixels(pixels, 0, width, 0, 0, width, height)

            val outputPixels = IntArray(width * height)
            for (i in 0 until width * height) {
                val category = byteBuffer.get(i).toInt() and 0xFF
                // category > 0 nghĩa là chủ thể (người), = 0 là phông nền
                if (category > 0) {
                    outputPixels[i] = pixels[i]
                } else {
                    outputPixels[i] = Color.TRANSPARENT
                }
            }
            return Bitmap.createBitmap(outputPixels, width, height, Bitmap.Config.ARGB_8888)
        } catch (e: Exception) {
            e.printStackTrace()
            return source // Nếu lỗi thì trả về ảnh gốc
        }
    }

    // Resize ảnh về 512x512 chuẩn Sticker
    fun createStandardStickerBitmap(source: Bitmap): Bitmap {
        val targetSize = 512
        val result = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val scale = minOf(targetSize.toFloat() / source.width, targetSize.toFloat() / source.height)
        val scaledWidth = source.width * scale
        val scaledHeight = source.height * scale
        val left = (targetSize - scaledWidth) / 2f
        val top = (targetSize - scaledHeight) / 2f
        canvas.drawBitmap(source, null, RectF(left, top, left + scaledWidth, top + scaledHeight), null)
        return result
    }
}
