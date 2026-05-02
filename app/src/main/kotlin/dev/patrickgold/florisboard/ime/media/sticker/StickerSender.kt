package dev.patrickgold.florisboard.ime.media

import android.content.ClipDescription
import android.content.Context
import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.view.inputmethod.InputConnectionCompat
import androidx.core.view.inputmethod.InputContentInfoCompat
import java.io.File

object StickerSender {
    fun sendSticker(context: Context, imeService: InputMethodService, originalFile: File) {
        val editorInfo = imeService.currentInputEditorInfo
        val inputConnection = imeService.currentInputConnection
        if (editorInfo == null || inputConnection == null) {
            Toast.makeText(context, "Không có kết nối nhập liệu", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val cacheStickerDir = File(context.cacheDir, "shared_stickers")
            if (!cacheStickerDir.exists()) {
                cacheStickerDir.mkdirs()
            }

            val tempFile = File(cacheStickerDir, originalFile.name)
            originalFile.copyTo(tempFile, overwrite = true)

            // ĐÃ SỬA LẠI THÀNH BIẾN ĐỘNG (Bao trọn cả bản Debug lẫn Release)
            val authority = "${context.packageName}.provider.file"
            val uri = FileProvider.getUriForFile(context, authority, tempFile)

            context.grantUriPermission(
                editorInfo.packageName,
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )

            val clipDescription = ClipDescription("VStu Sticker", arrayOf("image/png"))
            val inputContentInfo = InputContentInfoCompat(uri, clipDescription, null)

            var flags = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1) {
                flags = InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION
            }

            val success = InputConnectionCompat.commitContent(
                inputConnection,
                editorInfo,
                inputContentInfo,
                flags,
                null
            )

            if (!success) {
                Toast.makeText(context, "App này không hỗ trợ dán ảnh!", Toast.LENGTH_SHORT).show()
            }

        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Lỗi gửi ảnh: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}
