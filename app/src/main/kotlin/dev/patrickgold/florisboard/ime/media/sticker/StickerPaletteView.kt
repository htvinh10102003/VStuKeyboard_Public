package dev.patrickgold.florisboard.ime.media


import android.graphics.BitmapFactory
import android.inputmethodservice.InputMethodService
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

@Composable
fun StickerPaletteView(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val baseDir = File(context.filesDir, "vstu_stickers")

    // 🔥 BÍ QUYẾT: Hút màu chữ trực tiếp từ hệ thống Theme Snygg của FlorisBoard
    // Phải lấy ở ngoài này trước khi bị TabRow của Google ghi đè màu!
    val florisTextColor = LocalContentColor.current

    // Nạp lại danh sách thư mục mỗi khi mở tab Sticker trên bàn phím
    var categories by remember { mutableStateOf(emptyList<File>()) }
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var stickerFiles by remember { mutableStateOf(emptyList<File>()) }

    // Quét thư mục vật lý
    LaunchedEffect(Unit) {
        if (!baseDir.exists()) baseDir.mkdirs()
        categories = baseDir.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name } ?: emptyList()
    }

    // Tự động load ảnh khi user chuyển Tab con
    LaunchedEffect(selectedTabIndex, categories) {
        if (categories.isNotEmpty() && selectedTabIndex < categories.size) {
            val currentCategory = categories[selectedTabIndex]
            stickerFiles = currentCategory.listFiles()?.filter { it.extension == "png" }?.toList() ?: emptyList()
        } else {
            stickerFiles = emptyList()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // --- THANH SUB-TAB (HIỂN THỊ CÁC BỘ STICKER) ---
        if (categories.isNotEmpty()) {
            ScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                edgePadding = 8.dp,
                containerColor = Color.Transparent,
                contentColor = florisTextColor, // 🔥 Ép TabRow dùng màu của FlorisBoard
                divider = {}
            ) {
                categories.forEachIndexed { index, categoryDir ->
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = { selectedTabIndex = index },
                        text = {
                            Text(
                                text = categoryDir.name,
                                color = florisTextColor, // 🔥 Ép chữ dùng màu của FlorisBoard
                                fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 13.sp
                            )
                        }
                    )
                }
            }
        }

        // --- LƯỚI HIỂN THỊ STICKER ĐỂ BẤM GỬI ---
        if (stickerFiles.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Chưa có sticker nào trong bộ này.\nVào ứng dụng để thêm nhé!",
                    color = florisTextColor.copy(alpha = 0.6f), // 🔥 Lấy màu FlorisBoard và làm mờ 60%
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                contentPadding = PaddingValues(8.dp),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                items(stickerFiles) { file ->
                    val bitmap = remember(file) { BitmapFactory.decodeFile(file.absolutePath) }
                    if (bitmap != null) {
                        Box(
                            modifier = Modifier
                                .padding(4.dp)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    val imeService = context as? InputMethodService
                                    if (imeService != null) {
                                        StickerSender.sendSticker(context, imeService, file)
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(0.9f)
                            )
                        }
                    }
                }
            }
        }
    }
}
