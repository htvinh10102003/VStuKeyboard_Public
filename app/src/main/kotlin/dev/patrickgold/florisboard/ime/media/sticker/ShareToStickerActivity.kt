package dev.patrickgold.florisboard.ime.media

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class ShareToStickerActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (intent?.action == Intent.ACTION_SEND && intent.type?.startsWith("image/") == true) {
            val imageUri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            if (imageUri != null) {
                CoroutineScope(Dispatchers.IO).launch {
                    val success = processAndSaveSticker(imageUri)
                    withContext(Dispatchers.Main) {
                        if (success) {
                            Toast.makeText(applicationContext, "Đã lưu Sticker VStu thành công!", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(applicationContext, "Lỗi khi lưu Sticker!", Toast.LENGTH_SHORT).show()
                        }
                        finish()
                    }
                }
            } else {
                finish()
            }
        } else {
            finish()
        }
    }

    private fun processAndSaveSticker(uri: Uri): Boolean {
        return try {
            val inputStream = contentResolver.openInputStream(uri)
            val originalBitmap = BitmapFactory.decodeStream(inputStream)
            inputStream?.close()

            if (originalBitmap == null) return false

            // Tạo bạt trong suốt 512x512
            val finalSize = 512
            val outputBitmap = Bitmap.createBitmap(finalSize, finalSize, Bitmap.Config.ARGB_8888)
            outputBitmap.eraseColor(android.graphics.Color.TRANSPARENT)
            val canvas = android.graphics.Canvas(outputBitmap)

            // Tính tỷ lệ để ảnh không méo
            val ratio = Math.min(
                finalSize.toFloat() / originalBitmap.width,
                finalSize.toFloat() / originalBitmap.height
            )
            val width = Math.round(ratio * originalBitmap.width)
            val height = Math.round(ratio * originalBitmap.height)
            val scaledBitmap = Bitmap.createScaledBitmap(originalBitmap, width, height, true)

            // Vẽ ảnh vào giữa bạt
            val left = (finalSize - width) / 2f
            val top = (finalSize - height) / 2f
            canvas.drawBitmap(scaledBitmap, left, top, null)

            // Lưu cố định vào filesDir/stickers
            val stickerDir = File(filesDir, "stickers")
            if (!stickerDir.exists()) {
                stickerDir.mkdirs()
            }

            val fileName = "vstu_sticker_${System.currentTimeMillis()}.png"
            val file = File(stickerDir, fileName)

            val outputStream = FileOutputStream(file)
            outputBitmap.compress(Bitmap.CompressFormat.PNG, 100, outputStream)
            outputStream.flush()
            outputStream.close()

            originalBitmap.recycle()
            scaledBitmap.recycle()
            outputBitmap.recycle()

            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }
}
