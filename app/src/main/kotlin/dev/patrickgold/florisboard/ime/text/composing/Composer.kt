package dev.patrickgold.florisboard.ime.text.composing

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

interface Composer {
    val id: String
    val label: String
    val toRead: Int

    fun getActions(precedingText: String, toInsert: String): Pair<Int, String>
}

@Serializable
@SerialName("appender")
object Appender : Composer {
    override val id = "appender"
    override val label = "Appender"
    override val toRead = 0

    override fun getActions(precedingText: String, toInsert: String): Pair<Int, String> {
        return 0 to toInsert
    }
}

@Serializable
@SerialName("with-rules")
class WithRules(
    override val id: String,
    override val label: String,
    val rules: Map<String, String> = emptyMap(),
) : Composer {
    override val toRead = if (id == "telex") 15 else if (rules.isNotEmpty()) (rules.keys.maxOf { it.length } - 1).coerceAtLeast(0) else 0

    @Transient val ruleOrder = rules.keys.toList().sortedBy { it.length }.reversed()

    // =================================================================
    // 🔥 VSTU FIX: BỘ NHỚ ẢO (SHADOW BUFFER) - TRỊ TẬN GỐC ZALO/MESS
    // =================================================================
    companion object {
        var vstuShadowWord = ""
        var lastTypingTime = 0L
    }

    override fun getActions(precedingText: String, toInsert: String): Pair<Int, String> {
        val currentTime = System.currentTimeMillis()
        // Nếu ông ngừng gõ quá 2 giây (có thể đã chuyển ô chat hoặc đổi chỗ con trỏ), reset bộ nhớ ảo
        if (currentTime - lastTypingTime > 2000) {
            vstuShadowWord = ""
        }
        lastTypingTime = currentTime

        // Dọn dẹp rác (Icon) do app gửi về
        var safePreceding = precedingText.replace('\uFFFC', ' ').replace('\u200B', ' ')

        // 🚨 QUAN TRỌNG NHẤT: Nếu App nói dối là rỗng, nhưng mình BIẾT mình vừa gõ chữ -> Dùng chữ trong trí nhớ!
        if (safePreceding.trim().isEmpty() && vstuShadowWord.isNotEmpty()) {
            safePreceding = vstuShadowWord
        }

        // --- XỬ LÝ TELEX ---
        if (id == "telex" && toInsert.length == 1) {
            val lastWord = safePreceding.takeLastWhile { it.isLetter() }
            if (lastWord.isNotEmpty()) {
                val processedWord = VietnameseTelexEngine.process(lastWord, toInsert[0])
                if (processedWord != null && processedWord != lastWord + toInsert) {
                    vstuShadowWord = processedWord // Cập nhật trí nhớ
                    return lastWord.length to processedWord
                }
            }
        }

        // --- XỬ LÝ CÁC LUẬT KHÁC (MACRO, VNI...) ---
        val str = safePreceding + toInsert
        for (key in ruleOrder) {
            if (str.lowercase().endsWith(key)) {
                val value = rules.getValue(key)
                val matchedPart = str.takeLast(key.length)
                val firstChar = matchedPart.first()

                val isAllUpperCase = matchedPart.all { it.isUpperCase() }
                val isTitleCase = firstChar.isUpperCase()

                val result = when {
                    isAllUpperCase -> value.uppercase()
                    isTitleCase -> value.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
                    else -> value
                }

                // Cập nhật trí nhớ sau khi biến đổi
                vstuShadowWord = safePreceding.dropLast(key.length - 1) + result
                return (key.length - 1) to result
            }
        }

        // --- GHI NHỚ NẾU GÕ CHỮ MỚI ---
        if (toInsert.length == 1 && toInsert[0].isLetter()) {
            val lastWord = safePreceding.takeLastWhile { it.isLetter() }
            vstuShadowWord = lastWord + toInsert
        } else {
            // Gõ dấu cách, số, hoặc ký tự đặc biệt thì xóa trí nhớ (ngắt từ)
            vstuShadowWord = ""
        }

        return 0 to toInsert
    }
}


object VietnameseTelexEngine {
    private const val VOWELS = "aăâeêioôơuưy"
    private val TONE_MAP = listOf(
        "aáàảãạ", "ăắằẳẵặ", "âấầẩẫậ",
        "eéèẻẽẹ", "êếềểễệ",
        "iíìỉĩị",
        "oóòỏõọ", "ôốồổỗộ", "ơớờởỡợ",
        "uúùủũụ", "ưứừửữự",
        "yýỳỷỹỵ"
    )

    // Bóc tách hoàn toàn "Chữ gốc" và "Thanh điệu (Dấu)"
    private fun extractBaseAndTone(word: String): Pair<String, Int> {
        var baseWord = ""
        var currentTone = 0
        for (char in word) {
            var found = false
            for (row in TONE_MAP) {
                val idx = row.indexOf(char.lowercaseChar())
                if (idx != -1) {
                    baseWord += row[0]
                    if (idx > 0) currentTone = idx
                    found = true
                    break
                }
            }
            if (!found) baseWord += char.lowercaseChar()
        }
        return baseWord to currentTone
    }

    fun process(word: String, key: Char): String? {
        if (!key.isLetter()) return null

        val lowerKey = key.lowercaseChar()

        // 🔥 VSTU FIX: Tách rõ Dấu thanh và Phím ghép chữ
        val isToneKey = lowerKey in listOf('s', 'f', 'r', 'x', 'j', 'z')
        val isModifier = lowerKey in listOf('s', 'f', 'r', 'x', 'j', 'z', 'a', 'e', 'o', 'w', 'd')

        val combinedWord = word + key

        // 🔥 VSTU FIX: Chỉ kế thừa in hoa nếu gõ DẤU THANH
        val isAllUpper = if (word.isEmpty()) {
            key.isUpperCase()
        } else if (isToneKey) {
            word.all { it.isUpperCase() }
        } else {
            combinedWord.all { it.isUpperCase() }
        }

        val isFirstUpper = if (word.isEmpty()) key.isUpperCase() else word.first().isUpperCase()

        val (baseWord, currentTone) = extractBaseAndTone(word)
        var newTone = currentTone
        var newBaseWord = baseWord
        var isUndo = false
        var appliedModifier = false
        val hasVowel = baseWord.any { it in VOWELS }

        if (isModifier) {
            when (lowerKey) {
                's', 'f', 'r', 'x', 'j' -> {
                    if (hasVowel) {
                        val targetTone = when (lowerKey) { 's'->1; 'f'->2; 'r'->3; 'x'->4; 'j'->5; else->0 }
                        if (currentTone == targetTone) {
                            isUndo = true
                            newTone = 0
                        } else {
                            newTone = targetTone
                        }
                        appliedModifier = true
                    }
                }
                'z' -> {
                    if (hasVowel && currentTone != 0) {
                        newTone = 0
                        appliedModifier = true
                    }
                }
                'd' -> {
                    val dIdx = newBaseWord.lastIndexOf('d')
                    val ddIdx = newBaseWord.lastIndexOf('đ')
                    if (ddIdx != -1) {
                        newBaseWord = newBaseWord.substring(0, ddIdx) + 'd' + newBaseWord.substring(ddIdx + 1)
                        isUndo = true; appliedModifier = true
                    } else if (dIdx != -1) {
                        newBaseWord = newBaseWord.substring(0, dIdx) + 'đ' + newBaseWord.substring(dIdx + 1)
                        appliedModifier = true
                    }
                }
                'a', 'e', 'o' -> {
                    val hat = when (lowerKey) { 'a'->'â'; 'e'->'ê'; 'o'->'ô'; else->' ' }
                    val hatIdx = newBaseWord.lastIndexOf(hat)
                    val normalIdx = newBaseWord.lastIndexOf(lowerKey)
                    if (hatIdx != -1) {
                        newBaseWord = newBaseWord.substring(0, hatIdx) + lowerKey + newBaseWord.substring(hatIdx + 1)
                        isUndo = true; appliedModifier = true
                    } else if (normalIdx != -1) {
                        newBaseWord = newBaseWord.substring(0, normalIdx) + hat + newBaseWord.substring(normalIdx + 1)
                        appliedModifier = true
                    }
                }
                'w' -> {
                    val awIdx = newBaseWord.lastIndexOf('ă')
                    val owIdx = newBaseWord.lastIndexOf('ơ')
                    val uwIdx = newBaseWord.lastIndexOf('ư')
                    if (awIdx != -1 || owIdx != -1 || uwIdx != -1) {
                        if (awIdx != -1) newBaseWord = newBaseWord.substring(0, awIdx) + 'a' + newBaseWord.substring(awIdx + 1)
                        if (owIdx != -1) newBaseWord = newBaseWord.substring(0, owIdx) + 'o' + newBaseWord.substring(owIdx + 1)
                        if (uwIdx != -1) newBaseWord = newBaseWord.substring(0, uwIdx) + 'u' + newBaseWord.substring(uwIdx + 1)
                        isUndo = true; appliedModifier = true
                    } else {
                        val oaIdx = newBaseWord.lastIndexOf("oa")
                        if (oaIdx != -1) {
                            newBaseWord = newBaseWord.substring(0, oaIdx) + "oă" + newBaseWord.substring(oaIdx + 2)
                            appliedModifier = true
                        } else {
                            val aIdx = newBaseWord.lastIndexOf('a')
                            val oIdx = newBaseWord.lastIndexOf('o')
                            val uIdx = newBaseWord.lastIndexOf('u')
                            var modified = false
                            if (uIdx != -1 && oIdx != -1 && (oIdx == uIdx + 1)) {
                                newBaseWord = newBaseWord.substring(0, uIdx) + "ươ" + newBaseWord.substring(oIdx + 1)
                                modified = true
                            } else {
                                if (oIdx != -1) { newBaseWord = newBaseWord.substring(0, oIdx) + 'ơ' + newBaseWord.substring(oIdx + 1); modified = true }
                                if (uIdx != -1) { newBaseWord = newBaseWord.substring(0, uIdx) + 'ư' + newBaseWord.substring(uIdx + 1); modified = true }
                                if (!modified && aIdx != -1) { newBaseWord = newBaseWord.substring(0, aIdx) + 'ă' + newBaseWord.substring(aIdx + 1); modified = true }
                            }
                            if (modified) appliedModifier = true
                            else if (newBaseWord.endsWith("q")) {
                                newBaseWord = newBaseWord.dropLast(1) + "qu"
                                appliedModifier = true
                            }
                        }
                    }
                }
            }

            if (!appliedModifier) {
                if (lowerKey == 'd' && newBaseWord.endsWith('d')) {
                    newBaseWord = newBaseWord.dropLast(1) + 'đ'
                    appliedModifier = true
                } else if (lowerKey == 'w') {
                    newBaseWord += 'ư'
                    appliedModifier = true
                }
            }
        }

        if (!appliedModifier) {
            newBaseWord = baseWord + lowerKey
            newTone = currentTone
        }

        // --- ĐẮP DẤU VÀ ĐỊNH DẠNG HOA/THƯỜNG ---
        fun applyToneAndFormat(baseStr: String, tone: Int): String {
            var vowelEnd = baseStr.indexOfLast { it in VOWELS }
            if (vowelEnd == -1) return baseStr

            var vowelStart = vowelEnd
            while (vowelStart > 0 && baseStr[vowelStart - 1] in VOWELS) { vowelStart-- }

            val vowels = baseStr.substring(vowelStart..vowelEnd)
            val hasFinalConsonant = vowelEnd < baseStr.length - 1
            val hasQuOrGi = baseStr.startsWith("qu") || baseStr.startsWith("gi")

            var targetVowelIndex = 0
            if (vowels.length == 2) {
                targetVowelIndex = if (hasFinalConsonant || hasQuOrGi || vowels in listOf("oa", "oe", "uy", "uơ", "uê", "ue", "oă", "oâ")) 1 else 0
            } else if (vowels.length == 3) {
                targetVowelIndex = if (vowels in listOf("uyê", "uya", "iươ", "uye")) 2 else 1
            }

            val result = StringBuilder(baseStr.substring(0, vowelStart))
            for (i in vowels.indices) {
                val v = vowels[i]
                if (i == targetVowelIndex && tone != 0) {
                    val row = TONE_MAP.find { it[0] == v }
                    result.append(row?.get(tone) ?: v)
                } else result.append(v)
            }
            result.append(baseStr.substring(vowelEnd + 1))
            return result.toString()
        }

        // --- QUYẾT ĐỊNH KẾT QUẢ ĐẦU RA ---
        if (isUndo) {
            val revertedWord = applyToneAndFormat(newBaseWord, newTone)
            return formatCase(revertedWord + lowerKey, isAllUpper, isFirstUpper)
        } else {
            val finalWord = applyToneAndFormat(newBaseWord, newTone)
            return formatCase(finalWord, isAllUpper, isFirstUpper)
        }
    }

    private fun formatCase(word: String, isAllUpper: Boolean, isFirstUpper: Boolean): String {
        return when {
            isAllUpper -> word.uppercase()
            isFirstUpper -> word.replaceFirstChar { it.titlecase() }
            else -> word
        }
    }
}
