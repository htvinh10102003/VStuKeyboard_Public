package dev.patrickgold.florisboard.ime.dictionary

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.PriorityQueue

// Cấu trúc nhánh cây
class TrieNode {
    val children = mutableMapOf<Char, TrieNode>()
    var isWord = false
    var word: String = ""
    var totalScore: Int = 0
}

object SmartSuggestionManager {
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default + kotlinx.coroutines.SupervisorJob())
    private val root = TrieNode()
    // Bộ nhớ tạm lưu điểm User vừa gõ để tối ưu, không ghi vào ổ cứng liên tục
    private val pendingScores = mutableMapOf<String, Int>()

    // 1. Nạp từ DB lên RAM
    fun buildDictionary(wordsFromDb: List<WordEntity>) {
        root.children.clear()
        for (item in wordsFromDb) {
            insertWord(item.word, item.baseScore + (item.userScore * 10))
        }
    }

    private fun insertWord(word: String, score: Int) {
        var current = root
        for (char in word.lowercase()) {
            if (!current.children.containsKey(char)) {
                current.children[char] = TrieNode()
            }
            current = current.children[char]!!
        }
        current.isWord = true
        current.word = word
        current.totalScore = score
    }

    // 2. Thuật toán moi từ gợi ý (siêu nhẹ)
    fun getSuggestions(prefix: String, maxCount: Int = 3): List<String> {
        if (prefix.isBlank()) return emptyList()

        var current = root
        for (char in prefix.lowercase()) {
            current = current.children[char] ?: return emptyList()
        }

        // Khởi tạo giỏ đựng
        val pq = PriorityQueue<TrieNode> { a, b ->
            if (a.totalScore != b.totalScore) {
                b.totalScore.compareTo(a.totalScore)
            } else {
                a.word.length.compareTo(b.word.length)
            }
        }

        // 🔥 BƯỚC QUAN TRỌNG NHẤT: Thu hoạch toàn bộ từ ở nhánh này đổ vào giỏ
        collectAllWords(current, pq)

        val results = mutableListOf<String>()
        while (pq.isNotEmpty() && results.size < maxCount) {
            val node = pq.poll()
            if (node != null && node.word.isNotEmpty()) {
                results.add(node.word)
            }
        }
        return results
    }

    private fun collectAllWords(node: TrieNode, pq: PriorityQueue<TrieNode>) {
        if (node.isWord) {
            val w = node.word
            if (isValidVietnameseWord(w)) {
                pq.add(node)
            }
        }
        for (child in node.children.values) {
            collectAllWords(child, pq)
        }
    }
    // Bộ regex chứa toàn bộ nguyên âm tiếng Việt
    private val vietnameseVowels = Regex("[aeiouyàáãạảăắằẵặẳâấầẫậẩèéẽẹẻêếềễệểìíĩịỉòóõọỏôốồỗộổơớờỡợởùúũụủưứừữựửỳýỹỵỷ]")

    // Bộ kiểm tra từ sai chính tả
    private fun isValidVietnameseWord(word: String): Boolean {
        // 1. Phải dài hơn 1 chữ cái (đã lọc ở bước trước)
        if (word.length <= 1) return false

        // 2. Phải là chữ cái hoặc dấu cách
        if (!word.all { it.isLetter() || it == ' ' }) return false

        // 3. Lọc bỏ các từ chứa phụ âm ngoại lai không phải tiếng Việt chuẩn (f, j, w, z)
        // (Nếu ông muốn cho phép gõ từ tiếng Anh như "wifi", "facebook" thì xóa dòng này đi)
        if (Regex("[fjwz]").containsMatchIn(word.lowercase())) return false

        // 4. Tuyệt đối không có 3 chữ cái giống hệt nhau đứng cạnh nhau (ví dụ: nhhh, ammm)
        if (Regex("(.)\\1\\1").containsMatchIn(word.lowercase())) return false

        // 5. MỖI TỪ (cách nhau bởi dấu cách) BẮT BUỘC PHẢI CÓ NGUYÊN ÂM
        // Ví dụ: "không" -> hợp lệ. "khng" -> chặn ngay!
        val parts = word.split(" ")
        for (part in parts) {
            if (part.isNotBlank() && !vietnameseVowels.containsMatchIn(part.lowercase())) {
                return false
            }
        }

        return true
    }

    // 3. Cơ chế học (User Score +1) - Gọi khi user bấm chọn từ
    // Sửa lại hàm này để không cần truyền DAO vào cho rắc rối
    fun learnWord(word: String) {
        val w = word.lowercase()
        var current = root
        for (char in w) {
            current = current.children[char] ?: break
        }

        if (current.isWord && current.word == w) {
            // Từ đã có: Tăng điểm trên RAM
            current.totalScore += 10
            pendingScores[w] = (pendingScores[w] ?: 0) + 1
        } else {
            // TỪ MỚI HOÀN TOÀN: Tạm thời nạp vào RAM (Cây Trie)
            // Nó sẽ được lưu vào DB sau khi hàm flushScoresToDatabase được gọi
            insertWord(w, 500)
            pendingScores[w] = (pendingScores[w] ?: 0) + 1
        }
    }

    // 4. Đồng bộ xuống Database (Gọi khi ẩn bàn phím)
    suspend fun flushScoresToDatabase(dao: WordDao) {
        if (pendingScores.isEmpty()) return
        withContext(Dispatchers.IO) {
            for ((word, count) in pendingScores) {
                // Kiểm tra xem từ này đã có trong DB chưa
                val existing = dao.queryExact(word) // Ông cần thêm hàm queryExact vào WordDao nếu chưa có
                if (existing.isNotEmpty()) {
                    dao.addScoreToWord(word, count * 10)
                } else {
                    // Nếu là từ mới hoàn toàn thì Insert mới vào
                    dao.insertAll(listOf(WordEntity(word = word, baseScore = 500, userScore = count)))
                }
            }
            pendingScores.clear()
        }
    }
}
