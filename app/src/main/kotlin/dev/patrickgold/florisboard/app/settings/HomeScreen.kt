package dev.patrickgold.florisboard.app.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.SentimentSatisfiedAlt
import androidx.compose.material.icons.filled.SmartButton
import androidx.compose.material.icons.filled.Spellcheck
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.app.LocalNavController
import dev.patrickgold.florisboard.app.Routes
import dev.patrickgold.florisboard.lib.compose.FlorisScreen
import dev.patrickgold.florisboard.lib.util.InputMethodUtils
import dev.patrickgold.jetpref.datastore.model.collectAsState
import dev.patrickgold.jetpref.datastore.ui.Preference
import kotlinx.coroutines.launch
import org.florisboard.lib.compose.FlorisErrorCard
import org.florisboard.lib.compose.FlorisWarningCard
import org.florisboard.lib.compose.stringRes

@Composable
fun HomeScreen() = FlorisScreen {
    title = stringRes(R.string.settings__home__title)
    navigationIconVisible = false
    previewFieldVisible = true

    val navController = LocalNavController.current
    val context = LocalContext.current

    // Biến trạng thái hiển thị Popup
    var showAppLanguageDialog by remember { mutableStateOf(false) }

    content {
        val isFlorisBoardEnabled by InputMethodUtils.observeIsFlorisboardEnabled(foregroundOnly = true)
        val isFlorisBoardSelected by InputMethodUtils.observeIsFlorisboardSelected(foregroundOnly = true)

        // Móc thẳng vào hệ thống lưu trữ ngôn ngữ của FlorisBoard
        val appLangPref = prefs.other.settingsLanguage
        val currentLang by appLangPref.collectAsState()

        if (!isFlorisBoardEnabled) {
            FlorisErrorCard(
                modifier = Modifier.padding(8.dp),
                showIcon = false,
                text = stringRes(R.string.settings__home__ime_not_enabled),
                onClick = { InputMethodUtils.showImeEnablerActivity(context) },
            )
        } else if (!isFlorisBoardSelected) {
            FlorisWarningCard(
                modifier = Modifier.padding(8.dp),
                showIcon = false,
                text = stringRes(R.string.settings__home__ime_not_selected),
                onClick = { InputMethodUtils.showImePicker(context) },
            )
        }

        // 🔥 1. CHÈN THẺ ĐĂNG NHẬP (USER PROFILE CARD) VÀO ĐÂY
        UserProfileCard(onNavigateToSub = { navController.navigate(Routes.Settings.Subscription) })
        Preference(
            icon = Icons.Default.Translate,
            title = stringRes(R.string.pref__other__settings_language__label),
            onClick = { showAppLanguageDialog = true },
        )

        // 🔥 2. ĐÃ PHỤC HỒI LẠI TOÀN BỘ CÁC NÚT CÀI ĐẶT CỦA ÔNG
        Preference(
            icon = Icons.Default.Language,
            title = stringRes(R.string.settings__localization__title),
            onClick = { navController.navigate(Routes.Settings.Localization) },
        )
        Preference(
            icon = Icons.Outlined.Palette,
            title = stringRes(R.string.settings__theme__title),
            onClick = { navController.navigate(Routes.Settings.Theme) },
        )
        Preference(
            icon = Icons.Outlined.Keyboard,
            title = stringRes(R.string.settings__keyboard__title),
            onClick = { navController.navigate(Routes.Settings.Keyboard) },
        )
        Preference(
            icon = Icons.Default.SmartButton,
            title = stringRes(R.string.settings__smartbar__title),
            onClick = { navController.navigate(Routes.Settings.Smartbar) },
        )
        Preference(
            icon = Icons.Default.Spellcheck,
            title = stringRes(R.string.settings__typing__title),
            onClick = { navController.navigate(Routes.Settings.Typing) },
        )
        Preference(
            icon = Icons.Default.Gesture,
            title = stringRes(R.string.settings__gestures__title),
            onClick = { navController.navigate(Routes.Settings.Gestures) },
        )
        Preference(
            icon = Icons.AutoMirrored.Outlined.Assignment,
            title = stringRes(R.string.settings__clipboard__title),
            onClick = { navController.navigate(Routes.Settings.Clipboard) },
        )
        Preference(
            icon = Icons.Default.SentimentSatisfiedAlt,
            title = stringRes(R.string.settings__media__title),
            onClick = { navController.navigate(Routes.Settings.Media) },
        )
        Preference(
            icon = Icons.Outlined.PhotoLibrary,
            title = stringRes(R.string.sticker_manager__title),
            onClick = { navController.navigate(Routes.Settings.StickerManager) },
        )
        Preference(
            icon = Icons.Outlined.Build,
            title = stringRes(R.string.settings__other__title),
            onClick = { navController.navigate(Routes.Settings.Other) },
        )
        Preference(
            icon = Icons.Outlined.Info,
            title = stringRes(R.string.about__title),
            onClick = { navController.navigate(Routes.Settings.About) },
        )

        // ===============================================
        // HỘP THOẠI ĐỔI NGÔN NGỮ (ĐÃ FIX HARDCODE THÀNH STRINGRES)
        // ===============================================
        if (showAppLanguageDialog) {
            val coroutineScope = rememberCoroutineScope()

            AlertDialog(
                onDismissRequest = { showAppLanguageDialog = false },
                title = { Text(stringRes(R.string.settings__home__language_dialog_title), fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        // Tên ngôn ngữ giữ nguyên tên gốc (tiếng Anh/Việt) cho user dễ chọn
                        LanguageOption("Auto", currentLang == "auto") {
                            coroutineScope.launch { appLangPref.set("auto") }
                            showAppLanguageDialog = false
                        }
                        LanguageOption("English", currentLang == "en") {
                            coroutineScope.launch { appLangPref.set("en") }
                            showAppLanguageDialog = false
                        }
                        LanguageOption("Tiếng Việt", currentLang == "vi") {
                            coroutineScope.launch { appLangPref.set("vi") }
                            showAppLanguageDialog = false
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showAppLanguageDialog = false }) {
                        Text(stringRes(R.string.settings__home__language_dialog_close))
                    }
                }
            )
        }
    }
}

@Composable
fun LanguageOption(text: String, isSelected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp)
    ) {
        RadioButton(selected = isSelected, onClick = onClick)
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = text, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
    }
}
