package dev.patrickgold.florisboard.ime.media

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.patrickgold.florisboard.app.settings.UserTier
import dev.patrickgold.florisboard.app.settings.VStuUserManager
import dev.patrickgold.florisboard.app.settings.StickerSyncManager
import dev.patrickgold.florisboard.app.settings.media.VStuImageProcessor
import dev.patrickgold.florisboard.app.settings.media.VStuInterstitialAdManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class ShareToStickerActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        VStuInterstitialAdManager.loadAd(this)
        val urisToProcess = extractUris(intent)

        if (urisToProcess.isEmpty()) {
            finish()
            return
        }

        setContent {
            var showAdGate by remember { mutableStateOf(false) }
            var isProcessing by remember { mutableStateOf(false) }

            // 1. Màn hình Loading
            if (isProcessing) {
                Dialog(onDismissRequest = { }, properties = DialogProperties(false, false)) {
                    Box(modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface).padding(24.dp)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(text = "Đang lưu Sticker...", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 2. AlertDialog "Cổng chào" quảng cáo
            if (showAdGate) {
                AlertDialog(
                    onDismissRequest = { finish() },
                    title = { Text("Lượt lưu nhanh đã hết") },
                    text = { Text("Bạn đã dùng hết lượt lưu sticker nhanh miễn phí. Xem một đoạn quảng cáo để tiếp tục lưu số ảnh này, hoặc mở app để nâng cấp nhé!") },
                    confirmButton = {
                        Button(onClick = {
                            showAdGate = false
                            // Gọi Ads thật, sau khi xong/lỗi mới chạy logic lưu
                            VStuInterstitialAdManager.showAdForShare(this@ShareToStickerActivity, urisToProcess.size) {
                                isProcessing = true
                                processAndSaveStickers(urisToProcess)
                            }
                        }) { Text("Xem quảng cáo") }
                    },
                    dismissButton = {
                        TextButton(onClick = {
                            val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
                            startActivity(launchIntent)
                            finish()
                        }) { Text("Mở App VStu") }
                    }
                )
            }

            LaunchedEffect(Unit) {
                val baseDir = File(filesDir, "vstu_stickers")
                val currentLocalStickers = if (baseDir.exists()) baseDir.walk().filter { it.isFile && it.extension == "png" }.count() else 0

                VStuUserManager.syncUserData(this@ShareToStickerActivity) {
                    val limit = VStuUserManager.currentTier.stickerLimit

                    // Bước 1: Check giới hạn cứng (Bộ nhớ đầy)
                    if (currentLocalStickers >= limit && VStuUserManager.currentTier != UserTier.PRO) {
                        showLimitToast()
                        finish()
                    }
                    // Bước 2: Check cổng chào Ads (Lưu nhanh quá 5 cái)
                    else if (VStuInterstitialAdManager.isThresholdReached(urisToProcess.size)) {
                        showAdGate = true
                    }
                    // Bước 3: Cho lưu luôn (Nhưng vẫn cộng dồn lượt share ngầm)
                    else {
                        VStuInterstitialAdManager.incrementShareCount(urisToProcess.size)
                        isProcessing = true
                        processAndSaveStickers(urisToProcess)
                    }
                }
            }
        }
    }

    private fun extractUris(currentIntent: Intent?): List<Uri> {
        if (currentIntent == null) return emptyList()
        val uris = mutableListOf<Uri>()
        if (currentIntent.type?.startsWith("image/") == true) {
            when (currentIntent.action) {
                Intent.ACTION_SEND -> { currentIntent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)?.let { uris.add(it) } }
                Intent.ACTION_SEND_MULTIPLE -> { currentIntent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.let { uris.addAll(it) } }
            }
        }
        return uris
    }

    private fun showLimitToast() {
        val msg = when (VStuUserManager.currentTier) {
            UserTier.PHEN -> "Gói Phèn đầy rồi (20 ảnh). Hãy đăng nhập để tăng thêm!"
            UserTier.THUONG -> "Hạn mức 50 ảnh đã hết. Vui lòng mở app nâng cấp!"
            UserTier.PLUS -> "Gói Plus đầy rồi (250 ảnh). Hãy nâng cấp Pro nhé!"
            else -> ""
        }
        if (msg.isNotBlank()) Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }

    private fun processAndSaveStickers(uris: List<Uri>) {
        CoroutineScope(Dispatchers.IO).launch {
            var successCount = 0
            for (uri in uris) {
                try {
                    val inputStream = contentResolver.openInputStream(uri)
                    val originalBitmap = BitmapFactory.decodeStream(inputStream)
                    inputStream?.close()

                    if (originalBitmap != null) {
                        val scaledBitmap = VStuImageProcessor.createStandardStickerBitmap(originalBitmap)
                        saveStickerToFile(scaledBitmap)
                        successCount++
                        scaledBitmap.recycle()
                    }
                } catch (e: Exception) { e.printStackTrace() }
            }
            withContext(Dispatchers.Main) {
                if (successCount > 0) {
                    Toast.makeText(this@ShareToStickerActivity, "🔥 Đã thêm $successCount ảnh!", Toast.LENGTH_SHORT).show()
                }
                finish()
            }
        }
    }

    private fun saveStickerToFile(bitmap: Bitmap) {
        val baseDir = File(filesDir, "vstu_stickers")
        val stickerDir = File(baseDir, "Default")
        if (!stickerDir.exists()) stickerDir.mkdirs()
        val fileName = "sticker_${UUID.randomUUID().toString().replace("-", "")}.png"
        val file = File(stickerDir, fileName)

        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.flush()
        }

        if (VStuUserManager.currentTier != UserTier.PHEN) {
            StickerSyncManager.uploadSticker(Uri.fromFile(file), fileName) { success ->
                if (success) VStuUserManager.incrementStickerCount { }
            }
        }
    }
}
