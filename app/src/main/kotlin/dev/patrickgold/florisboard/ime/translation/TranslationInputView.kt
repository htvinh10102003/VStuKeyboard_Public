package dev.patrickgold.florisboard.ime.translation

import android.inputmethodservice.InputMethodService
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.nl.translate.TranslateLanguage

// 🔥 1. ĐƯA DANH SÁCH NGÔN NGỮ VÀO COMPOSABLE ĐỂ NÓ TỰ ĐỘNG LẮNG NGHE NGÔN NGỮ HỆ THỐNG
@Composable
fun getLocalizedSupportedLanguages(): Map<String, String> {
    // Lấy ngôn ngữ hiện tại của máy điện thoại
    val currentLanguage = LocalConfiguration.current.locales.get(0).language
    val isVi = currentLanguage == "vi" // Kiểm tra xem máy có đang dùng Tiếng Việt không

    return mapOf(
        TranslateLanguage.VIETNAMESE to if (isVi) "Việt" else "Vietnamese",
        TranslateLanguage.ENGLISH to if (isVi) "Anh" else "English",
        TranslateLanguage.CHINESE to if (isVi) "Trung" else "Chinese",
        TranslateLanguage.JAPANESE to if (isVi) "Nhật" else "Japanese",
        TranslateLanguage.KOREAN to if (isVi) "Hàn" else "Korean",
        TranslateLanguage.FRENCH to if (isVi) "Pháp" else "French",
        TranslateLanguage.RUSSIAN to if (isVi) "Nga" else "Russian"
    )
}

@Composable
fun TranslationInputView(
    modifier: Modifier = Modifier,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val inputConnection = remember(context) { (context as? InputMethodService)?.currentInputConnection }

    // 🔥 2. GỌI HÀM LẤY DANH SÁCH NGÔN NGỮ DỊCH
    val supportedLanguages = getLocalizedSupportedLanguages()

    // State lưu ngôn ngữ đang chọn
    var sourceLang by remember { mutableStateOf(TranslateLanguage.VIETNAMESE) }
    var targetLang by remember { mutableStateOf(TranslateLanguage.ENGLISH) }

    // State cho Menu xổ xuống
    var sourceMenuExpanded by remember { mutableStateOf(false) }
    var targetMenuExpanded by remember { mutableStateOf(false) }

    var isModelReady by remember { mutableStateOf(VStuTranslator.isReady) }
    var isTranslating by remember { mutableStateOf(false) }

    // Tự động Load AI mỗi khi ông đổi ngôn ngữ
    LaunchedEffect(sourceLang, targetLang) {
        isModelReady = false
        VStuTranslator.init(
            sourceLang = sourceLang,
            targetLang = targetLang,
            onReady = { isModelReady = true },
            onError = { /* Xử lý lỗi tải */ }
        )
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // --- KHU VỰC CHỌN NGÔN NGỮ (DROPDOWN) ---
        Row(
            modifier = Modifier.padding(start = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Nút chọn ngôn ngữ GỐC
            Box {
                Text(
                    text = supportedLanguages[sourceLang] ?: "VI",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { sourceMenuExpanded = true }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
                DropdownMenu(expanded = sourceMenuExpanded, onDismissRequest = { sourceMenuExpanded = false }) {
                    supportedLanguages.forEach { (code, name) ->
                        DropdownMenuItem(
                            text = { Text(name) },
                            onClick = { sourceLang = code; sourceMenuExpanded = false }
                        )
                    }
                }
            }

            // Nút Đảo chiều ngôn ngữ
            IconButton(
                onClick = {
                    val temp = sourceLang
                    sourceLang = targetLang
                    targetLang = temp
                },
                modifier = Modifier.size(24.dp)
            ) {
                Icon(Icons.Default.SwapHoriz, contentDescription = "Đổi chiều", tint = MaterialTheme.colorScheme.primary)
            }

            // Nút chọn ngôn ngữ ĐÍCH
            Box {
                Text(
                    text = supportedLanguages[targetLang] ?: "EN",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { targetMenuExpanded = true }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                )
                DropdownMenu(expanded = targetMenuExpanded, onDismissRequest = { targetMenuExpanded = false }) {
                    supportedLanguages.forEach { (code, name) ->
                        DropdownMenuItem(
                            text = { Text(name) },
                            onClick = { targetLang = code; targetMenuExpanded = false }
                        )
                    }
                }
            }
        }

        // --- NÚT DỊCH THẦN TỐC ---
        Button(
            onClick = {
                if (!isModelReady || isTranslating) return@Button

                val textToTranslate = inputConnection?.getTextBeforeCursor(1000, 0)?.toString() ?: ""
                if (textToTranslate.isNotBlank()) {
                    isTranslating = true
                    VStuTranslator.translate(textToTranslate) { translated ->
                        isTranslating = false
                        if (translated.isNotBlank()) {
                            inputConnection?.deleteSurroundingText(textToTranslate.length, 0)
                            inputConnection?.commitText(translated, 1)
                        }
                    }
                }
            },
            enabled = isModelReady && !isTranslating,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            modifier = Modifier.height(32.dp)
        ) {
            if (isTranslating || !isModelReady) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            } else {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp).padding(end = 4.dp))
                // Nút "Dịch" cũng tự động đổi ngôn ngữ luôn!
                Text(if (LocalConfiguration.current.locales.get(0).language == "vi") "Dịch" else "Translate", fontSize = 13.sp)
            }
        }

        // --- NÚT ĐÓNG ---
        IconButton(onClick = onClose) {
            Icon(Icons.Default.Close, contentDescription = "Đóng", modifier = Modifier.size(20.dp))
        }
    }
}
