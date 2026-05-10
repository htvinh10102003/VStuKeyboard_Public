package dev.patrickgold.florisboard.app.settings.media

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import org.florisboard.lib.compose.stringRes

import dev.patrickgold.florisboard.app.Routes
import dev.patrickgold.florisboard.app.LocalNavController
import dev.patrickgold.florisboard.app.settings.VStuUserManager
import dev.patrickgold.florisboard.app.settings.UserTier
import dev.patrickgold.florisboard.app.settings.StickerSyncManager
import dev.patrickgold.florisboard.app.settings.VStuAdManager

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun StickerManagerScreen() {
    val context = LocalContext.current
    val navController = LocalNavController.current
    val coroutineScope = rememberCoroutineScope()

    val baseDir = File(context.filesDir, "vstu_stickers")
    if (!baseDir.exists()) baseDir.mkdirs()

    val systemDefaultDir = File(baseDir, "Default")
    if (!systemDefaultDir.exists()) systemDefaultDir.mkdirs()

    var categories by remember { mutableStateOf(baseDir.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name } ?: emptyList()) }
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    if (selectedTabIndex >= categories.size) selectedTabIndex = maxOf(0, categories.size - 1)

    val currentCategory = categories.getOrNull(selectedTabIndex)
    var stickerFiles by remember { mutableStateOf(currentCategory?.listFiles()?.toList() ?: emptyList()) }

    fun refreshData() {
        categories = baseDir.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name } ?: emptyList()
        stickerFiles = categories.getOrNull(selectedTabIndex)?.listFiles()?.toList() ?: emptyList()
    }

    LaunchedEffect(selectedTabIndex, categories) { refreshData() }

    var showAddTabDialog by remember { mutableStateOf(false) }
    var showDeleteTabDialog by remember { mutableStateOf(false) }
    var showSaveLocationDialog by remember { mutableStateOf<Bitmap?>(null) }
    var showLimitDialog by remember { mutableStateOf(false) }

    var isSyncingFromServer by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }
    var activeBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var activeFile by remember { mutableStateOf<File?>(null) }

    // 🔥 STATE CHO CHẾ ĐỘ CHỌN HÀNG LOẠT
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedFiles by remember { mutableStateOf<Set<File>>(emptySet()) }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }
    var showBatchMoveDialog by remember { mutableStateOf(false) }

    fun exitSelectionMode() {
        isSelectionMode = false
        selectedFiles = emptySet()
    }

    // Bắt sự kiện bấm nút Back trên điện thoại để thoát chế độ chọn
    BackHandler(enabled = isSelectionMode) {
        exitSelectionMode()
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val legacyDir = File(baseDir, "Mặc định")
            if (legacyDir.exists()) {
                legacyDir.listFiles()?.forEach { file -> file.renameTo(File(systemDefaultDir, file.name)) }
                legacyDir.deleteRecursively()
            }
        }

        if (VStuUserManager.currentTier != UserTier.PHEN && !VStuUserManager.hasSyncedOnce) {
            isSyncingFromServer = true
            VStuUserManager.syncUserData(context) {
                StickerSyncManager.downloadAllStickers(context) {
                    VStuUserManager.hasSyncedOnce = true
                    isSyncingFromServer = false
                    refreshData()
                }
            }
        }

        VStuAdManager.initialize(context)
        VStuInterstitialAdManager.loadAd(context)
        withContext(Dispatchers.IO) { VStuImageProcessor.initialize(context) }
    }

    val totalLimit = if (VStuUserManager.currentTier == UserTier.PRO) Int.MAX_VALUE else VStuUserManager.currentTier.stickerLimit + VStuUserManager.bonusSlots

    val imagePickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let {
            coroutineScope.launch {
                isProcessing = true
                withContext(Dispatchers.IO) {
                    try {
                        val inputStream = context.contentResolver.openInputStream(it)
                        val originalBitmap = BitmapFactory.decodeStream(inputStream)
                        inputStream?.close()

                        if (originalBitmap != null) {
                            val foregroundBmp = VStuImageProcessor.process(originalBitmap)
                            withContext(Dispatchers.Main) {
                                val finalStickerBmp = StickerEffectUtils.applyStickerEffect(foregroundBmp)
                                activeBitmap = finalStickerBmp
                                activeFile = null
                            }
                        }
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) { Toast.makeText(context, "Lỗi xử lý ảnh", Toast.LENGTH_SHORT).show() }
                    } finally {
                        withContext(Dispatchers.Main) { isProcessing = false }
                    }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            // 🔥 THAY ĐỔI TOP BAR KHI Ở CHẾ ĐỘ CHỌN
            if (isSelectionMode) {
                TopAppBar(
                    title = { Text("${selectedFiles.size} đã chọn", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = { exitSelectionMode() }) {
                            Icon(Icons.Default.Close, contentDescription = "Hủy chọn")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    actions = {
                        // Nút Di chuyển hàng loạt
                        IconButton(onClick = {
                            if (selectedFiles.isNotEmpty()) showBatchMoveDialog = true
                        }) {
                            Icon(Icons.Default.Folder, contentDescription = "Chuyển thư mục")
                        }
                        // Nút Xóa hàng loạt
                        IconButton(onClick = {
                            if (selectedFiles.isNotEmpty()) showBatchDeleteDialog = true
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Xóa", tint = Color.Red)
                        }
                    }
                )
            } else {
                TopAppBar(title = { Text(stringResource(R.string.sticker_manager__title), fontWeight = FontWeight.Bold) })
            }
        },
        floatingActionButton = {
            // Ẩn nút dấu + khi đang chọn hàng loạt cho đỡ vướng
            if (!isSelectionMode) {
                FloatingActionButton(
                    containerColor = MaterialTheme.colorScheme.primary,
                    onClick = {
                        val currentLocalStickers = baseDir.walk().filter { it.isFile && it.extension == "png" }.count()
                        if (currentLocalStickers >= totalLimit) showLimitDialog = true
                        else imagePickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                ) { Icon(Icons.Default.Add, contentDescription = null) }
            }
        }
    ) { paddingValues ->
        Column(modifier = Modifier.padding(paddingValues).fillMaxSize()) {
            ScrollableTabRow(selectedTabIndex = selectedTabIndex, edgePadding = 8.dp) {
                categories.forEachIndexed { index, categoryDir ->
                    val tabName = if (categoryDir.name == "Default") stringRes(R.string.sticker_manager__default_pack_name) else categoryDir.name
                    Tab(
                        selected = selectedTabIndex == index,
                        onClick = {
                            selectedTabIndex = index
                            exitSelectionMode() // Đổi tab thì tự hủy chọn
                        },
                        text = { Text(tabName, fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Normal) }
                    )
                }
                Tab(selected = false, onClick = { showAddTabDialog = true }, text = { Text("+ Gói mới", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) })
            }

            if (categories.size > 1 && currentCategory != null && !isSelectionMode) {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { showDeleteTabDialog = true }) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.Red)
                        Spacer(modifier = Modifier.width(4.dp))
                        val deleteLabel = if (currentCategory.name == "Default") stringRes(R.string.sticker_manager__default_pack_name) else currentCategory.name
                        Text(stringResource(R.string.sticker_manager__delete_pack_button, deleteLabel), color = Color.Red)
                    }
                }
            }

            if (stickerFiles.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(stringResource(R.string.sticker_manager__empty_state), textAlign = TextAlign.Center, color = Color.Gray) }
            } else {
                LazyVerticalGrid(columns = GridCells.Fixed(3), contentPadding = PaddingValues(8.dp), modifier = Modifier.fillMaxSize()) {
                    items(stickerFiles) { file ->
                        val isSelected = selectedFiles.contains(file)

                        StickerItem(
                            file = file,
                            isSelectionMode = isSelectionMode,
                            isSelected = isSelected,
                            onClick = {
                                if (isSelectionMode) {
                                    // Trong chế độ chọn: Click để tick / bỏ tick
                                    selectedFiles = if (isSelected) selectedFiles - file else selectedFiles + file
                                    if (selectedFiles.isEmpty()) isSelectionMode = false
                                } else {
                                    // Chế độ thường: Click để mở Editor
                                    val bitmap = BitmapFactory.decodeFile(file.absolutePath)
                                    if (bitmap != null) { activeBitmap = bitmap; activeFile = file }
                                }
                            },
                            onLongClick = {
                                if (!isSelectionMode) {
                                    // Bắt đầu chế độ chọn hàng loạt
                                    isSelectionMode = true
                                    selectedFiles = setOf(file)
                                } else {
                                    // Nếu đang ở chế độ chọn, giữ lâu cũng giống click tick/bỏ tick
                                    selectedFiles = if (isSelected) selectedFiles - file else selectedFiles + file
                                    if (selectedFiles.isEmpty()) isSelectionMode = false
                                }
                            }
                        )
                    }
                }
            }
        }

        // 🔥 DIALOG XÁC NHẬN XÓA HÀNG LOẠT
        if (showBatchDeleteDialog) {
            AlertDialog(
                onDismissRequest = { showBatchDeleteDialog = false },
                title = { Text("Xóa ${selectedFiles.size} ảnh?") },
                text = { Text("Những sticker này sẽ bị xóa khỏi máy và trên lưu trữ đám mây. Bạn có chắc chắn không?") },
                confirmButton = {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Red),
                        onClick = {
                            showBatchDeleteDialog = false
                            val filesToDelete = selectedFiles.toList()

                            filesToDelete.forEach { file ->
                                val fileName = file.name
                                file.delete() // Xóa ở máy

                                if (VStuUserManager.currentTier != UserTier.PHEN) {
                                    StickerSyncManager.deleteSticker(fileName) { success ->
                                        if (success) VStuUserManager.decrementStickerCount { }
                                    }
                                }
                            }

                            refreshData()
                            exitSelectionMode()
                            Toast.makeText(context, "Đã xóa thành công!", Toast.LENGTH_SHORT).show()
                        }
                    ) { Text("Xóa", color = Color.White) }
                },
                dismissButton = {
                    TextButton(onClick = { showBatchDeleteDialog = false }) { Text("Hủy") }
                }
            )
        }

        // 🔥 DIALOG CHUYỂN THƯ MỤC HÀNG LOẠT
        if (showBatchMoveDialog) {
            val otherCategories = categories.filter { it.absolutePath != currentCategory?.absolutePath }
            AlertDialog(
                onDismissRequest = { showBatchMoveDialog = false },
                title = { Text("Chuyển ${selectedFiles.size} ảnh tới...") },
                text = {
                    if (otherCategories.isEmpty()) {
                        Text("Bạn chưa tạo gói sticker nào khác để chuyển đến.")
                    } else {
                        Column {
                            otherCategories.forEach { cat ->
                                val otherCatName = if (cat.name == "Default") stringRes(R.string.sticker_manager__default_pack_name) else cat.name
                                TextButton(
                                    onClick = {
                                        showBatchMoveDialog = false
                                        selectedFiles.forEach { file ->
                                            file.renameTo(File(cat, file.name))
                                        }
                                        refreshData()
                                        exitSelectionMode()
                                        Toast.makeText(context, "Đã chuyển ảnh!", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(otherCatName, textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showBatchMoveDialog = false }) { Text(stringResource(R.string.action__cancel)) }
                }
            )
        }

        // ... Các Dialog cũ giữ nguyên ...
        if (isSyncingFromServer) { /* ... */ }
        if (showLimitDialog) { LimitReachedDialog(onDismiss = { showLimitDialog = false }, onUpgrade = { showLimitDialog = false; navController.navigate(Routes.Settings.Subscription) }, onWatchAd = { /* ... */ }) }
        if (showAddTabDialog) { /* ... */ }
        if (showDeleteTabDialog) { /* ... */ }

        showSaveLocationDialog?.let { bmpToSave -> /* ... */ }

        activeBitmap?.let { resolvedBitmap -> /* ... */ }

        if (isProcessing) {
            AlertDialog(onDismissRequest = { }, confirmButton = {}, title = { Text("Đang xử lý AI...") }, text = { Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) { CircularProgressIndicator() } })
        }
    }
}

// 🔥 COMPOSABLE STICKER ITEM MỚI (HỖ TRỢ TICK CHỌN)
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StickerItem(
    file: File,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val bitmap = remember(file) { BitmapFactory.decodeFile(file.absolutePath) }
    val context = LocalContext.current

    if (bitmap != null) {
        Box(
            modifier = Modifier
                .padding(4.dp)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.LightGray.copy(alpha = 0.2f))
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
            contentAlignment = Alignment.Center
        ) {
            Image(bitmap = bitmap.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize(0.9f))

            // Lớp phủ màu xanh và Icon Check khi được tick chọn
            if (isSelected) {
                Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)))
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Đã chọn",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                )
            }

            // Biểu tượng chưa đồng bộ (Chỉ hiện khi không bị tick chọn đè lên)
            if (!isSelected && VStuUserManager.unsyncedStickers.contains(file.name)) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                        .clickable { Toast.makeText(context, "Ảnh này chỉ lưu trên máy, hãy nâng cấp để đồng bộ.", Toast.LENGTH_LONG).show() }
                        .padding(4.dp)
                ) {
                    Icon(imageVector = Icons.Default.CloudOff, contentDescription = null, tint = Color.Yellow, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

// ... LimitReachedDialog giữ nguyên ...
@Composable
fun LimitReachedDialog(
    onDismiss: () -> Unit,
    onWatchAd: () -> Unit,
    onUpgrade: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFFFA500))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringRes(R.string.sticker_limit__dialog_title), fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Text(stringRes(R.string.sticker_limit__dialog_desc))
        },
        confirmButton = {
            Button(
                onClick = onUpgrade,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text(stringRes(R.string.sticker_limit__action_upgrade))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onWatchAd) {
                Icon(Icons.Default.PlayCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringRes(R.string.sticker_limit__action_watch_ad))
            }
        }
    )
}
