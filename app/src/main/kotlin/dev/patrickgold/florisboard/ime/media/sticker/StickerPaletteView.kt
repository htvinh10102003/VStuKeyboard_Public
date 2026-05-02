package dev.patrickgold.florisboard.ime.media

import android.graphics.BitmapFactory
import android.inputmethodservice.InputMethodService
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StickerPaletteView() {
    val context = LocalContext.current
    val stickerDir = File(context.filesDir, "stickers")

    var stickerFiles by remember {
        mutableStateOf(stickerDir.listFiles()?.filter { it.extension == "png" }?.sortedByDescending { it.lastModified() } ?: emptyList())
    }

    var fileToDelete by remember { mutableStateOf<File?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        // LỚP DƯỚI: DANH SÁCH STICKER
        if (stickerFiles.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Chưa có sticker nào.\nBấm Share 1 tấm ảnh tách nền vào\n'Tạo Sticker VStu' nhé!",
                    textAlign = TextAlign.Center,
                    color = Color.Gray
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                contentPadding = PaddingValues(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(stickerFiles) { file ->
                    val bitmap = remember(file) { BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() }

                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = "Sticker",
                            modifier = Modifier
                                .padding(4.dp)
                                .size(72.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Transparent)
                                .combinedClickable(
                                    onClick = {
                                        val imeService = context as? InputMethodService
                                        if (imeService != null) {
                                            StickerSender.sendSticker(context, imeService, file)
                                        }
                                    },
                                    onLongClick = {
                                        fileToDelete = file
                                    }
                                )
                        )
                    }
                }
            }
        }

        // LỚP TRÊN (OVERLAY): HỘP THOẠI XÁC NHẬN XÓA TỰ CHẾ
        if (fileToDelete != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.7f))
                    // Bắt sự kiện chạm để không cho bấm xuyên qua lớp nền đen
                    .pointerInput(Unit) { detectTapGestures { } },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(20.dp)
                ) {
                    Text("Xóa Sticker?", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Bạn có chắc chắn muốn xóa sticker này khỏi VStuKeyboard không?", color = MaterialTheme.colorScheme.onSurface)
                    Spacer(modifier = Modifier.height(24.dp))
                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(onClick = { fileToDelete = null }) {
                            Text("Hủy")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                fileToDelete?.delete()
                                stickerFiles = stickerDir.listFiles()?.filter { it.extension == "png" }?.sortedByDescending { it.lastModified() } ?: emptyList()
                                fileToDelete = null
                            }
                        ) {
                            Text("Xóa")
                        }
                    }
                }
            }
        }
    }
}
