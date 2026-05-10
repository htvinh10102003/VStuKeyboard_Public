package dev.patrickgold.florisboard.app.settings

import android.content.Context
import android.net.Uri
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

enum class UserTier(val stickerLimit: Int, val canSync: Boolean, val adDuration: Int) {
    PHEN(20, false, 0),
    THUONG(20, true, 25),
    PLUS(100, true, 10),
    PRO(Int.MAX_VALUE, true, 0)
}

object VStuUserManager {
    private val db = FirebaseFirestore.getInstance()
    var unsyncedStickers by mutableStateOf<Set<String>>(emptySet())
    private val auth = FirebaseAuth.getInstance()

    private const val PREFS_NAME = "vstu_user_prefs"
    private const val KEY_WORD_COUNT = "typed_word_count"

    var currentTier by mutableStateOf(UserTier.PHEN)
    var currentStickerCount by mutableStateOf(0)
    var hasSyncedOnce by mutableStateOf(false)
    var bonusSlots by mutableStateOf(0)
    var userAvatarUrl by mutableStateOf<Uri?>(null)
    var typedWordCount by mutableIntStateOf(0)

    fun loadUnsyncedStickers(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        unsyncedStickers = prefs.getStringSet("unsynced_stickers", emptySet()) ?: emptySet()
    }

    fun updateUnsyncedStickers(context: Context, newSet: Set<String>) {
        unsyncedStickers = newSet
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putStringSet("unsynced_stickers", newSet).apply()
    }

    fun loadLocalWordCount(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        typedWordCount = prefs.getInt(KEY_WORD_COUNT, 0)
    }

    fun syncUserData(context: Context, onComplete: (Boolean) -> Unit) {
        val currentUser = auth.currentUser
        if (currentUser == null) {
            currentTier = UserTier.PHEN
            currentStickerCount = 0
            bonusSlots = 0
            userAvatarUrl = null
            loadLocalWordCount(context)
            loadUnsyncedStickers(context) // 🔥 THÊM DÒNG NÀY (Load khi đang logout)
            onComplete(true)
            return
        }

        userAvatarUrl = currentUser.photoUrl
        loadLocalWordCount(context)
        loadUnsyncedStickers(context) // 🔥 THÊM DÒNG NÀY (Load khi đã login)

        db.collection("users").document(currentUser.uid).get()
            .addOnSuccessListener { doc ->
                if (doc != null && doc.exists()) {
                    val tierStr = doc.getString("tier") ?: "THUONG"
                    currentTier = try { UserTier.valueOf(tierStr) } catch (e: Exception) { UserTier.THUONG }
                    currentStickerCount = doc.getLong("stickerCount")?.toInt() ?: 0
                    bonusSlots = doc.getLong("bonusSlots")?.toInt() ?: 0

                    val cloudWordCount = doc.getLong("typedWordCount")?.toInt() ?: 0

                    if (cloudWordCount > typedWordCount) {
                        typedWordCount = cloudWordCount
                        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                            .edit().putInt(KEY_WORD_COUNT, typedWordCount).apply()
                    } else if (typedWordCount > cloudWordCount) {
                        db.collection("users").document(currentUser.uid).update("typedWordCount", typedWordCount)
                    }
                } else {
                    initializeNewUser(currentUser.uid, context)
                }
                onComplete(true)
            }
            .addOnFailureListener {
                onComplete(false)
            }
    }

    private fun initializeNewUser(uid: String, context: Context) {
        val data = mapOf(
            "tier" to "THUONG",
            "stickerCount" to 0,
            "bonusSlots" to 0,
            "typedWordCount" to typedWordCount,
            "email" to (auth.currentUser?.email ?: "Unknown")
        )
        db.collection("users").document(uid).set(data)
        currentTier = UserTier.THUONG
        currentStickerCount = 0
        bonusSlots = 0
    }

    fun incrementStickerCount(onComplete: (Boolean) -> Unit) {
        val uid = auth.currentUser?.uid ?: return
        currentStickerCount++
        db.collection("users").document(uid)
            .update("stickerCount", currentStickerCount)
            .addOnSuccessListener { onComplete(true) }
            .addOnFailureListener {
                currentStickerCount--
                onComplete(false)
            }
    }

    fun decrementStickerCount(onComplete: (Boolean) -> Unit) {
        val uid = auth.currentUser?.uid ?: return
        if (currentStickerCount > 0) currentStickerCount--

        db.collection("users").document(uid)
            .update("stickerCount", currentStickerCount)
            .addOnSuccessListener { onComplete(true) }
            .addOnFailureListener {
                currentStickerCount++
                onComplete(false)
            }
    }

    fun addBonusSlots(amount: Int, onComplete: () -> Unit) {
        val uid = auth.currentUser?.uid ?: return
        val newBonus = bonusSlots + amount

        db.collection("users").document(uid).update("bonusSlots", newBonus)
            .addOnSuccessListener {
                bonusSlots = newBonus
                onComplete()
            }
            .addOnFailureListener {}
    }

    fun upgradeTier(newTier: UserTier, onComplete: (Boolean) -> Unit) {
        val uid = auth.currentUser?.uid ?: return

        db.collection("users").document(uid)
            .update("tier", newTier.name)
            .addOnSuccessListener {
                currentTier = newTier
                onComplete(true)
            }
            .addOnFailureListener { onComplete(false) }
    }

    fun incrementWordCount(context: Context) {
        typedWordCount++

        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putInt(KEY_WORD_COUNT, typedWordCount).apply()

        if (typedWordCount % 20 == 0) {
            auth.currentUser?.uid?.let { uid ->
                db.collection("users").document(uid).update("typedWordCount", typedWordCount)
            }
        }
    }

    fun clearAllLocalStickers(context: Context) {
        val baseDir = File(context.filesDir, "vstu_stickers")
        if (baseDir.exists()) {
            baseDir.deleteRecursively() // Xóa sạch folder sticker
        }

        // Reset lại số liệu
        currentStickerCount = 0
        hasSyncedOnce = false

        // 🔥 THÊM DÒNG NÀY: Xóa sạch danh sách Unsynced khi đăng xuất
        updateUnsyncedStickers(context, emptySet())
    }
}
