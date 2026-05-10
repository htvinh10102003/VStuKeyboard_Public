package dev.patrickgold.florisboard.ime.translation

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions

object VStuTranslator {
    private var translator: Translator? = null
    var isReady = false
        private set

    // Khởi tạo cặp ngôn ngữ (Mặc định: Việt -> Anh)
    // Ông có thể làm thêm UI để đổi ngôn ngữ sau
    fun init(
        sourceLang: String = TranslateLanguage.VIETNAMESE,
        targetLang: String = TranslateLanguage.ENGLISH,
        onReady: () -> Unit,
        onError: (Exception) -> Unit
    ) {
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(sourceLang)
            .setTargetLanguage(targetLang)
            .build()

        translator?.close() // Đóng cái cũ nếu có
        translator = Translation.getClient(options)

        // Điều kiện tải data (chỉ cần tải 1 lần đầu tiên)
        val conditions = DownloadConditions.Builder()
            .requireWifi() // Có thể bỏ dòng này nếu muốn tải bằng 4G
            .build()

        translator?.downloadModelIfNeeded(conditions)
            ?.addOnSuccessListener {
                isReady = true
                onReady()
            }
            ?.addOnFailureListener { exception ->
                isReady = false
                onError(exception)
            }
    }

    // Hàm dịch trực tiếp
    fun translate(text: String, onSuccess: (String) -> Unit) {
        if (text.isBlank()) {
            onSuccess("")
            return
        }
        translator?.translate(text)
            ?.addOnSuccessListener { translatedText ->
                onSuccess(translatedText)
            }
            ?.addOnFailureListener {
                // Lỗi thì trả về chữ rỗng hoặc báo lỗi
            }
    }

    fun close() {
        translator?.close()
    }
}
