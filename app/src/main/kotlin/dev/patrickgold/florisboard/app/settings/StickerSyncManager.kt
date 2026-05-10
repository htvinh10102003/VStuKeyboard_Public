package dev.patrickgold.florisboard.app.settings

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.storage.FirebaseStorage
import java.io.File

object StickerSyncManager {
    private val storage = FirebaseStorage.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private const val TAG = "VStuSync"

    private fun getStorageRef(uid: String, fileName: String = ""): com.google.firebase.storage.StorageReference {
        val rootPath = "stickers/$uid"
        return if (fileName.isEmpty()) {
            storage.reference.child(rootPath)
        } else {
            storage.reference.child("$rootPath/$fileName")
        }
    }

    fun uploadSticker(localFileUri: Uri, fileName: String, onResult: (Boolean) -> Unit) {
        if (!VStuUserManager.currentTier.canSync) {
            onResult(false)
            return
        }

        val uid = auth.currentUser?.uid ?: return onResult(false)

        getStorageRef(uid, fileName).putFile(localFileUri)
            .addOnSuccessListener { onResult(true) }
            .addOnFailureListener { onResult(false) }
    }

    fun deleteSticker(fileName: String, onResult: (Boolean) -> Unit) {
        if (!VStuUserManager.currentTier.canSync) {
            onResult(false)
            return
        }

        val uid = auth.currentUser?.uid ?: return onResult(false)

        getStorageRef(uid, fileName).delete()
            .addOnSuccessListener { onResult(true) }
            .addOnFailureListener { onResult(false) }
    }

    fun downloadAllStickers(context: Context, onComplete: () -> Unit) {
        if (!VStuUserManager.currentTier.canSync) {
            onComplete()
            return
        }

        val uid = auth.currentUser?.uid
        if (uid == null) {
            onComplete()
            return
        }

        val baseDir = File(context.filesDir, "vstu_stickers/Default")
        if (!baseDir.exists()) baseDir.mkdirs()

        getStorageRef(uid).listAll().addOnSuccessListener { listResult ->
            val totalFiles = listResult.items.size
            if (totalFiles == 0) {
                onComplete()
                return@addOnSuccessListener
            }

            var finishedCount = 0
            listResult.items.forEach { fileRef ->
                val localFile = File(baseDir, fileRef.name)

                if (!localFile.exists()) {
                    fileRef.getFile(localFile).addOnCompleteListener {
                        finishedCount++
                        if (finishedCount == totalFiles) onComplete()
                    }
                } else {
                    finishedCount++
                    if (finishedCount == totalFiles) onComplete()
                }
            }
        }.addOnFailureListener {
            onComplete()
        }
    }

    fun performTwoWaySyncOnLogin(context: Context, onComplete: (Int) -> Unit) {
        if (!VStuUserManager.currentTier.canSync) {
            onComplete(-1)
            return
        }

        val uid = auth.currentUser?.uid ?: return onComplete(-1)

        val baseDir = File(context.filesDir, "vstu_stickers/Default")
        if (!baseDir.exists()) baseDir.mkdirs()

        val localFiles = baseDir.listFiles()?.filter { it.extension == "png" } ?: emptyList()
        val localFileNames = localFiles.map { it.name }.toSet()

        getStorageRef(uid).listAll().addOnSuccessListener { listResult ->
            val cloudFileNames = listResult.items.map { it.name }.toSet()
            val limit = VStuUserManager.currentTier.stickerLimit // 🔥 Lấy giới hạn gói

            // 1. Kéo file từ Mây về Máy (Giữ nguyên)
            val filesToDownload = cloudFileNames - localFileNames
            filesToDownload.forEach { fileName ->
                val localFile = File(baseDir, fileName)
                getStorageRef(uid, fileName).getFile(localFile)
            }

            // 🔥 2. XỬ LÝ UP TỪ MÁY LÊN MÂY (CÓ KIỂM SOÁT SLOT)
            val filesToUploadCandidates = localFileNames - cloudFileNames
            val availableSlots = limit - cloudFileNames.size // Xem trên mây còn chứa được bao nhiêu

            // Nếu là gói PRO thì up thả ga, còn lại thì lấy đúng số lượng slot còn trống
            val filesToUpload = if (VStuUserManager.currentTier == UserTier.PRO) {
                filesToUploadCandidates.toList()
            } else {
                filesToUploadCandidates.take(maxOf(0, availableSlots))
            }

            // Những file không lọt vào danh sách upload -> Bị đánh dấu Unsynced
            val filesMarkedUnsynced = filesToUploadCandidates - filesToUpload.toSet()
            VStuUserManager.updateUnsyncedStickers(context, filesMarkedUnsynced.toSet())

            // Bắt đầu up những file hợp lệ
            filesToUpload.forEach { fileName ->
                val localFile = File(baseDir, fileName)
                uploadSticker(Uri.fromFile(localFile), fileName) { success ->
                    if (success) {
                        // Nếu sau này ông muốn xóa biểu tượng unsynced khi up lẻ tẻ thì xử lý ở đây
                    }
                }
            }

            // 🔥 3. CHỐT SỐ LƯỢNG (Chỉ đếm những cái đã có trên mây + vừa up thành công/đang up)
            val totalSyncedStickers = cloudFileNames.size + filesToUpload.size
            FirebaseFirestore.getInstance().collection("users").document(uid)
                .update("stickerCount", totalSyncedStickers)

            VStuUserManager.currentStickerCount = totalSyncedStickers
            VStuUserManager.hasSyncedOnce = true

            onComplete(totalSyncedStickers)
        }.addOnFailureListener {
            onComplete(-1)
        }
    }
}
