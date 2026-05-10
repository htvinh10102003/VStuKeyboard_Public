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

    override fun getActions(precedingText: String, toInsert: String): Pair<Int, String> {
        if (id == "telex" && toInsert.length == 1) {
            val lastWord = precedingText.takeLastWhile { it.isLetter() }
            if (lastWord.isNotEmpty()) {
                val processedWord = VietnameseTelexEngine.process(lastWord, toInsert[0])
                if (processedWord != null && processedWord != lastWord + toInsert) {
                    return lastWord.length to processedWord
                }
            }
        }

        val str = precedingText + toInsert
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

                return (key.length - 1) to result
            }
        }
        return 0 to toInsert
    }
}

/**
 * Lõi xử lý Tiếng Việt Telex (Smart Telex V4 - Stateless Robust Engine)
 * Xử lý hoàn hảo: Gõ tiếng Anh (const, test), Undo chuẩn xác, Không lưu state rác.
 */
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

    // 🛡️ BỘ LỌC SMART TELEX: Kiểm tra hình thái từ Tiếng Việt siêu chuẩn xác
    private fun isPlausibleVietnameseWord(word: String): Boolean {
        val lower = extractBaseAndTone(word).first
        if (lower.isEmpty()) return true

        var pattern = ""
        for (char in lower) {
            if (char in VOWELS) {
                if (pattern.isEmpty() || pattern.last() != 'V') pattern += 'V'
            } else {
                if (pattern.isEmpty() || pattern.last() != 'C') pattern += 'C'
            }
        }

        // 1. Tiếng Việt chỉ có duy nhất 1 cụm nguyên âm liền nhau
        if (pattern.contains("VCV")) return false

        // 2. Kiểm tra phụ âm cuối (Chỉ chấp nhận 8 tổ hợp hợp lệ)
        if (pattern.endsWith("C") && pattern.contains("V")) {
            val finalConsonants = lower.takeLastWhile { it !in VOWELS }
            val validFinals = listOf("c", "ch", "m", "n", "ng", "nh", "p", "t")
            if (finalConsonants !in validFinals) return false
        }

        // 3. Kiểm tra phụ âm đầu
        if (pattern.startsWith("C")) {
            val initials = lower.takeWhile { it !in VOWELS }
            val validInitials = listOf("b", "c", "ch", "d", "đ", "g", "gh", "gi", "h", "k", "kh", "l", "m", "n", "ng", "ngh", "nh", "p", "ph", "q", "qu", "r", "s", "t", "th", "tr", "v", "x")
            if (initials !in validInitials) {
                if (pattern == "C") return true // Cho phép gõ tắt
                return false
            }
        }

        return true
    }

    fun process(word: String, key: Char): String? {
        if (!key.isLetter()) return null

        val lowerKey = key.lowercaseChar()
        val isModifier = lowerKey in listOf('s', 'f', 'r', 'x', 'j', 'z', 'a', 'e', 'o', 'w', 'd')
        val combinedWord = word + key
        val isAllUpper = if (word.isEmpty()) key.isUpperCase() else if (isModifier) word.all { it.isUpperCase() } else combinedWord.all { it.isUpperCase() }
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

        // --- QUYẾT ĐỊNH KẾT QUẢ ĐẦU RA (HOÀN TOÀN KHÔNG TRẠNG THÁI) ---
        if (isUndo) {
            // Khi Undo (Gõ s s): Lột dấu từ gốc + Phím vừa gõ (VD: "té" + 's' -> "tes")
            val revertedWord = applyToneAndFormat(newBaseWord, newTone)
            return formatCase(revertedWord + lowerKey, isAllUpper, isFirstUpper)
        } else {
            val finalWord = applyToneAndFormat(newBaseWord, newTone)
            val finalStr = formatCase(finalWord, isAllUpper, isFirstUpper)

            // Auto-Revert: Nhận diện từ Tiếng Anh (const, test...) -> Phục hồi phím nguyên bản
            if (!isPlausibleVietnameseWord(finalStr)) {
                // Nếu bị lỗi do dấu thanh (VD: cón + t -> cónt), ta tự suy luận lại phím dấu
                if (currentTone != 0) {
                    val toneKey = when (currentTone) { 1->'s'; 2->'f'; 3->'r'; 4->'x'; 5->'j'; else->"" }
                    return formatCase(baseWord + toneKey + lowerKey, isAllUpper, isFirstUpper)
                }
                // Nếu không có dấu thanh, cứ ráp thô 2 chữ lại với nhau
                return formatCase(word + lowerKey, isAllUpper, isFirstUpper)
            }

            return finalStr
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

