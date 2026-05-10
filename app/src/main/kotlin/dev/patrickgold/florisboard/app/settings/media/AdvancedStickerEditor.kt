package dev.patrickgold.florisboard.app.settings.media

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import ja.burhanrashid52.photoeditor.OnSaveBitmap
import ja.burhanrashid52.photoeditor.PhotoEditor
import ja.burhanrashid52.photoeditor.PhotoEditorView
import ja.burhanrashid52.photoeditor.TextStyleBuilder

// ==========================================
// DRAWABLE: CLOUD BACKGROUND WITH CUSTOM COLOR
// ==========================================
class CloudBgDrawable(private val bgColor: Int) : android.graphics.drawable.Drawable() {
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = bgColor
    }
    override fun draw(canvas: android.graphics.Canvas) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        val r = h / 2.5f

        // Draw floating cloud puffs
        canvas.drawCircle(w * 0.2f, h * 0.3f, r, paint)
        canvas.drawCircle(w * 0.5f, h * 0.1f, r * 1.3f, paint)
        canvas.drawCircle(w * 0.8f, h * 0.3f, r, paint)
        canvas.drawCircle(w * 0.1f, h * 0.7f, r * 0.8f, paint)
        canvas.drawCircle(w * 0.9f, h * 0.7f, r * 0.8f, paint)

        // Draw rounded body
        canvas.drawRoundRect(0f, h * 0.2f, w, h, r, r, paint)
    }

    override fun getPadding(padding: android.graphics.Rect): Boolean {
        // Keep text inside the cloud shape
        padding.set(60, 80, 60, 60)
        return true
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { paint.colorFilter = colorFilter }
    override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
}

data class StickerCategory(val label: String, val icon: String, val entries: List<String>)

val stickerLibrary = listOf(
    StickerCategory("Smileys", "😀", listOf("😀","😂","🥰","😎","🤩","😍","🤔","🤬","😭","😤","😡","🥶","🥵","😱","😨","😢","😆","😅","🤣","😇","🙂","😉","😌","😋","😛","😜","🤪","😝","🤑","🤗","🤭","🤫","🤥","😶","😐","😑","😬","🙄","😯","😦","😧","😮","😲","😴","🤤","😪","😵")),
    StickerCategory("Animals", "🐱", listOf("🐶","🐱","🐭","🐹","🐰","🦊","🐻","🐼","🐻‍❄️","🐨","🐯","🦁","🐮","🐷","🐸","🐵","🐔","🐧","🐦","🐤","🐣","🐥","🦆","🦅","🦉","🦇","🐺","🐗","🐴","🦄","🐝","🐛","🦋","🐌","🐞","🐜","🦟","🦗","🕷","🦂","🐢","🐍","🦎","🦖","🦕","🐙","🐠","🐡","🐬","🐳","🐋","🦈","🐊","🐅","🐆","🦓","🦍","🦧","🐘","🦛","🦏","🐪","🐫","🦒","🦘","🐃","🐂","🐄","🐎","🐖","🐏","🐑","🦙","🐐","🦌")),
    StickerCategory("Food", "🍎", listOf("🍏","🍎","🍐","🍊","🍋","🍌","🍉","🍇","🍓","🫐","🍈","🍒","🍑","🥭","🍍","🥥","🥝","🍅","🍆","🥑","🥦","🥬","🥒","🌶","🫑","🌽","🥕","🫒","🧄","🧅","🥔","🍠","🥐","🍞","🥖","🥨","🧀","🥚","🍳","🧈","🥞","🧇","🥓","🥩","🍗","🍖","🦴","🌭","🍔","🍟","🍕","🫓","🥪","🥙","🧆","🌮","🌯","🫔","🥗","🥘","🫕","🥫","🍝","🍜","🍲","🍛","🍣","🍱","🥟","🦪","🍤","🍙","🍚","🍘","🍥")),
    StickerCategory("Activities", "⚽", listOf("⚽","🏀","🏈","⚾","🥎","🎾","🏐","🏉","🥏","🎱","🪀","🏓","🏸","🏒","🏑","🥍","🏏","🎿","⛷","🏂","🪃","🏹","🎣","🤿","🏊‍♀️","🏊","🛶","🚣","🏋️","🤸","🚴","🚵","🪂","🧘","🎮","🕹","🎰","🎲","🎳","🎯","♟","♠️","♥️","♦️","♣️","🃏","🀄")),
    StickerCategory("Symbols", "❤️", listOf("❤️","🧡","💛","💚","💙","💜","🖤","🤍","🤎","💔","❣️","💕","💞","💓","💗","💖","💘","💝","💟","☮","✝","☪","🕉","☸","✡","🔯","🕎","☯","☦","🛐","♈","♉","♊","♋","♌","♍","♎","♏","♐","♑","♒","♓","⛎","🔰","✅","❌","⚠️","🚸","⛔","🚫","💯","🔞","✴️","🉑","💮","💠","🔄","🔁","🔂","▶️","⏸")),
    StickerCategory("Flags", "🏁", listOf("🏁","🚩","🎌","🏴","🏳️","🏳️‍🌈","🏳️‍⚧️","🇺🇳","🇦🇺","🇧🇷","🇨🇦","🇩🇪","🇫🇷","🇮🇳","🇯🇵","🇰🇷","🇲🇾","🇳🇿","🇵🇭","🇸🇬","🇹🇭","🇬🇧","🇺🇸","🇻🇳","🇮🇹","🇪🇸","🇷🇺","🇿🇦","🇲🇽","🇦🇷","🇨🇱","🇨🇴","🇳🇬","🇰🇪","🇪🇬","🇸🇦","🇳🇱","🇧🇪","🇸🇪","🇳🇴","🇩🇰","🇫🇮","🇨🇭","🇦🇹","🇵🇱"))
)

@Composable
fun AdvancedStickerEditor(
    originalBitmap: Bitmap,
    isEditingExisting: Boolean,
    onSaveAsNew: (Bitmap) -> Unit,
    onReplaceExisting: (Bitmap) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    var photoEditor by remember { mutableStateOf<PhotoEditor?>(null) }

    var selectedTool by remember { mutableIntStateOf(0) }

    // --- POPUP MANAGEMENT ---
    var showColorPicker by remember { mutableStateOf(false) }
    var showStickerPicker by remember { mutableStateOf(false) }
    var showTextDialog by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }

    // --- TEXT TOOL VARIABLES ---
    var currentBrushColor by remember { mutableStateOf(AndroidColor.RED) }
    var inputText by remember { mutableStateOf("") }
    var textColor by remember { mutableStateOf(Color.White) }
    var textBgColor by remember { mutableStateOf(Color.Black) }
    var textBgShape by remember { mutableIntStateOf(0) } // 0: None, 1: Square, 2: Round, 3: Cloud

    // --- ZOOM/PAN STATE ---
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    val colorPalette = listOf(
        AndroidColor.RED, AndroidColor.BLUE, AndroidColor.GREEN, AndroidColor.YELLOW,
        AndroidColor.CYAN, AndroidColor.MAGENTA, AndroidColor.BLACK, AndroidColor.WHITE, AndroidColor.GRAY,
        AndroidColor.parseColor("#FF9800"), AndroidColor.parseColor("#9C27B0"), AndroidColor.parseColor("#795548")
    )

    fun triggerSave(onSuccess: (Bitmap) -> Unit) {
        scale = 1f
        offsetX = 0f
        offsetY = 0f

        photoEditor?.saveAsBitmap(object : OnSaveBitmap {
            override fun onBitmapReady(saveBitmap: Bitmap) {
                onSuccess(saveBitmap)
            }
        })
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // --- TOOL TAB ROW ---
        ScrollableTabRow(
            selectedTabIndex = selectedTool,
            edgePadding = 8.dp,
            modifier = Modifier.fillMaxWidth(),
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
        ) {
            Tab(
                selected = selectedTool == 0,
                onClick = {
                    selectedTool = 0
                    photoEditor?.setBrushDrawingMode(true)
                    photoEditor?.brushColor = currentBrushColor
                    showColorPicker = true
                },
                text = { Text("🖌️ Draw") }
            )

            Tab(
                selected = selectedTool == 1,
                onClick = {
                    selectedTool = 1
                    photoEditor?.setBrushDrawingMode(true)
                    photoEditor?.brushEraser()
                },
                text = { Text("🧹 Erase") }
            )

            Tab(
                selected = selectedTool == 2,
                onClick = {
                    selectedTool = 2
                    photoEditor?.setBrushDrawingMode(false)
                    inputText = ""
                    showTextDialog = true
                },
                text = { Text("🔤 Text") }
            )

            Tab(
                selected = selectedTool == 3,
                onClick = {
                    selectedTool = 3
                    photoEditor?.setBrushDrawingMode(false)
                    showStickerPicker = true
                },
                text = { Text("😀 Sticker") }
            )

            Tab(
                selected = false,
                onClick = { photoEditor?.undo() },
                text = { Text("↩️ Undo") }
            )
        }

        // --- CANVAS WITH ZOOM & PAN (only for Draw & Erase mode) ---
        val touchModifier = if (selectedTool == 0 || selectedTool == 1) {
            Modifier.pointerInput(selectedTool) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.size >= 2) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()

                            scale = (scale * zoomChange).coerceIn(1f, 5f)
                            offsetX += panChange.x * scale
                            offsetY += panChange.y * scale

                            event.changes.forEach { it.consume() }
                        }
                    }
                }
            }
        } else Modifier

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .background(Color.LightGray)
                .then(touchModifier)
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val photoEditorView = PhotoEditorView(ctx).apply {
                        source.setImageBitmap(originalBitmap)
                    }
                    photoEditor = PhotoEditor.Builder(ctx, photoEditorView)
                        .setPinchTextScalable(true)
                        .setClipSourceImage(true)
                        .build()

                    photoEditor?.setBrushDrawingMode(true)
                    photoEditor?.brushColor = AndroidColor.RED
                    photoEditorView
                },
                update = { view ->
                    view.scaleX = scale
                    view.scaleY = scale
                    view.translationX = offsetX
                    view.translationY = offsetY
                }
            )

            // Reset zoom button
            if (scale != 1f || offsetX != 0f || offsetY != 0f) {
                SmallFloatingActionButton(
                    onClick = {
                        scale = 1f
                        offsetX = 0f
                        offsetY = 0f
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp),
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                ) {
                    Text("↺ Reset", fontSize = 12.sp, modifier = Modifier.padding(horizontal = 8.dp))
                }
            }
        }

        // --- BOTTOM ACTION BAR ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            OutlinedButton(onClick = onCancel) { Text("Cancel") }
            Button(onClick = {
                if (isEditingExisting) showSaveDialog = true
                else triggerSave(onSaveAsNew)
            }) { Text("Save Sticker") }
        }
    }

    // ==========================================
    // POPUP: SAVE OPTIONS (for editing existing)
    // ==========================================
    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text("Save Options", fontWeight = FontWeight.Bold) },
            text = { Text("Do you want to overwrite the existing sticker or save as a new one?") },
            confirmButton = {
                Button(
                    onClick = {
                        showSaveDialog = false
                        triggerSave(onSaveAsNew)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) { Text("Save as New") }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        showSaveDialog = false
                        triggerSave(onReplaceExisting)
                    }
                ) { Text("Overwrite Old") }
            }
        )
    }

    // ==========================================
    // POPUP: ADD TEXT WITH BEAUTIFUL BACKGROUNDS
    // ==========================================
    if (showTextDialog) {
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Add Art Text", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        label = { Text("Enter text") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        )
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    // --- TEXT COLOR ---
                    Text("Text Color:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(colorPalette) { color ->
                            val composeColor = Color(color)
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(composeColor)
                                    .clickable { textColor = composeColor }
                            ) {
                                if (textColor == composeColor)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = 0.4f))
                                    )
                            }
                        }
                    }

                    Divider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)

                    // --- BACKGROUND STYLE ---
                    Text("Background Style:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(vertical = 8.dp)
                    ) {
                        item {
                            OutlinedButton(
                                onClick = { textBgShape = 0 },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (textBgShape == 0) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                                )
                            ) { Text("None") }
                        }
                        item {
                            OutlinedButton(
                                onClick = { textBgShape = 1 },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (textBgShape == 1) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                                )
                            ) { Text("Square") }
                        }
                        item {
                            OutlinedButton(
                                onClick = { textBgShape = 2 },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (textBgShape == 2) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                                )
                            ) { Text("Round") }
                        }
                        item {
                            OutlinedButton(
                                onClick = { textBgShape = 3 },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (textBgShape == 3) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
                                )
                            ) { Text("Cloud") }
                        }
                    }

                    // --- BACKGROUND COLOR (only if style != None) ---
                    if (textBgShape != 0) {
                        Text("Background Color:", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(colorPalette) { color ->
                                val composeColor = Color(color)
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(composeColor)
                                        .clickable { textBgColor = composeColor }
                                ) {
                                    if (textBgColor == composeColor)
                                        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (inputText.isNotBlank()) {
                            val styleBuilder = TextStyleBuilder()
                            styleBuilder.withTextColor(textColor.toArgb())

                            // Combine background with text
                            if (textBgShape != 0) {
                                when (textBgShape) {
                                    1 -> { // Square
                                        val gd = android.graphics.drawable.GradientDrawable()
                                        gd.setColor(textBgColor.toArgb())
                                        styleBuilder.withBackgroundDrawable(gd)
                                    }
                                    2 -> { // Round (Pill)
                                        val gd = android.graphics.drawable.GradientDrawable()
                                        gd.setColor(textBgColor.toArgb())
                                        gd.cornerRadius = 60f
                                        styleBuilder.withBackgroundDrawable(gd)
                                    }
                                    3 -> { // Cloud
                                        styleBuilder.withBackgroundDrawable(CloudBgDrawable(textBgColor.toArgb()))
                                    }
                                }
                            }
                            photoEditor?.addText(inputText, styleBuilder)
                        }
                        showTextDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showTextDialog = false }) { Text("Cancel") }
            }
        )
    }

    // ==========================================
    // POPUP: CHOOSE BRUSH COLOR
    // ==========================================
    if (showColorPicker) {
        AlertDialog(
            onDismissRequest = { showColorPicker = false },
            shape = RoundedCornerShape(20.dp),
            title = { Text("Choose Brush Color", fontWeight = FontWeight.Bold) },
            text = {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    gridItems(colorPalette) { color ->
                        val composeColor = Color(color)
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(composeColor)
                                .clickable {
                                    currentBrushColor = color
                                    photoEditor?.brushColor = color
                                    showColorPicker = false
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (currentBrushColor == color)
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.8f))
                                )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showColorPicker = false }) { Text("Close") }
            }
        )
    }

    // ==========================================
    // POPUP: STICKER LIBRARY
    // ==========================================
    if (showStickerPicker) {
        val categories = stickerLibrary
        var selectedCategoryIndex by remember { mutableIntStateOf(0) }

        AlertDialog(
            onDismissRequest = { showStickerPicker = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Sticker Library", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    ScrollableTabRow(
                        selectedTabIndex = selectedCategoryIndex,
                        modifier = Modifier.fillMaxWidth(),
                        edgePadding = 0.dp,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        categories.forEachIndexed { index, cat ->
                            Tab(
                                selected = selectedCategoryIndex == index,
                                onClick = { selectedCategoryIndex = index },
                                text = { Text("${cat.icon} ${cat.label}", fontSize = 12.sp) }
                            )
                        }
                    }

                    val currentStickers = categories[selectedCategoryIndex].entries
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(6),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 400.dp)
                    ) {
                        gridItems(currentStickers) { sticker ->
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable {
                                        photoEditor?.addEmoji(sticker)
                                        showStickerPicker = false
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = sticker,
                                    fontSize = 22.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStickerPicker = false }) { Text("Close") }
            }
        )
    }
}
