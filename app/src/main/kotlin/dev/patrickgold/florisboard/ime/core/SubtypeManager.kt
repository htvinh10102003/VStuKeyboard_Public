package dev.patrickgold.florisboard.ime.core

import android.content.Context
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.ime.keyboard.CurrencySet
import dev.patrickgold.florisboard.keyboardManager
import dev.patrickgold.florisboard.lib.FlorisLocale
import dev.patrickgold.florisboard.lib.ext.ExtensionComponentName
import dev.patrickgold.florisboard.lib.devtools.flogDebug
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.florisboard.lib.kotlin.collectLatestIn

val SubtypeJsonConfig = Json {
    encodeDefaults = true
    ignoreUnknownKeys = true
    isLenient = false
}

/**
 * Class which acts as a high level helper for the raw implementation of subtypes in the prefs. Additionally provides
 * helper methods for the in-keyboard language switch process.
 */
class SubtypeManager(context: Context) {
    private val prefs by FlorisPreferenceStore
    private val keyboardManager by context.keyboardManager()
    private val scope = CoroutineScope(Dispatchers.Default)

    val subtypesFlow: StateFlow<List<Subtype>>
        field = MutableStateFlow(listOf())
    inline var subtypes
        get() = subtypesFlow.value
        private set(v) { subtypesFlow.value = v }

    val activeSubtypeFlow: StateFlow<Subtype>
        field = MutableStateFlow(Subtype.DEFAULT)
    inline var activeSubtype
        get() = activeSubtypeFlow.value
        private set(v) { activeSubtypeFlow.value = v }

    init {
        prefs.localization.subtypes.asFlow().collectLatestIn(scope) { listRaw ->
            flogDebug { listRaw }

            var list: List<Subtype>
            try {
                list = if (listRaw.isNotBlank()) {
                    val decodedList = SubtypeJsonConfig.decodeFromString<List<Subtype>>(listRaw)
                    if (decodedList.isEmpty()) {
                        getVStuDefaultSubtypes()
                    } else {
                        decodedList
                    }
                } else {
                    getVStuDefaultSubtypes()
                }
                persistNewSubtypeList(list)
            } catch (e: Exception) {
                android.util.Log.e("VSTU_BUG", "🔥 LỖI PHÂN TÍCH SUBTYPE: ${e.message}, TỰ ĐỘNG KHÔI PHỤC HƯỚNG ĐỐI TƯỢNG!", e)
                val defaultList = getVStuDefaultSubtypes()
                list = defaultList
                persistNewSubtypeList(defaultList)
            }

            subtypes = list
            evaluateActiveSubtype(list)
        }
    }

    // =================================================================
    // 🔥 VSTU FIX: KHỞI TẠO SONG SONG EN & VI BẰNG ĐỐI TƯỢNG KHÔNG DÙNG JSON STRING
    // Tránh hoàn toàn mọi lỗi MissingFieldException hoặc Null Layout Map!
    // =================================================================
    private fun getVStuDefaultSubtypes(): List<Subtype> {
        return listOf(
//            // 1. Bàn phím Tiếng Anh Mặc Định
//            Subtype(
//                id = 1,
//                primaryLocale = FlorisLocale.from("en", "US"),
//                secondaryLocales = emptyList(),
//                nlpProviders = SubtypeNlpProviderMap(),
//                composer = ExtensionComponentName.from("org.florisboard.extensions.default:appender"),
//                currencySet = ExtensionComponentName.from("org.florisboard.extensions.default:dollar"),
//                punctuationRule = ExtensionComponentName.from("org.florisboard.extensions.default:default"),
//                popupMapping = ExtensionComponentName.from("org.florisboard.extensions.default:default"),
//                layoutMap = SubtypeLayoutMap() // Tự động nạp cấu hình QWERTY gốc, không bị Null
//            ),
            // 2. Bàn phím Tiếng Việt Telex Mặc Định
            Subtype(
                id = 2,
                primaryLocale = FlorisLocale.from("vi", "VN"),
                secondaryLocales = emptyList(),
                nlpProviders = SubtypeNlpProviderMap(),
                composer = ExtensionComponentName.from("org.florisboard.extensions.default:telex"),
                currencySet = ExtensionComponentName.from("org.florisboard.extensions.default:vietnamese"),
                punctuationRule = ExtensionComponentName.from("org.florisboard.extensions.default:default"),
                popupMapping = ExtensionComponentName.from("org.florisboard.extensions.default:vietnamese"),
                layoutMap = SubtypeLayoutMap() // Tự động nạp cấu hình QWERTY gốc, không bị Null
            )
        )
    }

    private fun persistNewSubtypeList(list: List<Subtype>) = scope.launch {
        try {
            val listRaw = SubtypeJsonConfig.encodeToString(list)
            prefs.localization.subtypes.set(listRaw)
        } catch (e: Exception) {
            android.util.Log.e("VSTU_BUG", "Lỗi encode Subtype: ${e.message}")
        }
    }

    private fun evaluateActiveSubtype(list: List<Subtype>) = scope.launch {
        val activeSubtypeId = prefs.localization.activeSubtypeId.get()

        var subtype = list.find { it.id == activeSubtypeId }

        if (subtype == null) {
            subtype = list.find { it.primaryLocale.languageTag() == "vi-VN" || it.primaryLocale.language == "vi" }
        }

        if (subtype == null) {
            subtype = list.firstOrNull() ?: Subtype.DEFAULT
        }

        if (subtype.id != activeSubtypeId) {
            prefs.localization.activeSubtypeId.set(subtype.id)
        }

        activeSubtype = subtype
    }

    fun addSubtype(subtype: Subtype): Boolean {
        val subtypeToAdd = subtype.copy(id = System.currentTimeMillis())
        val subtypeList = subtypes
        if (subtypeList.find { it.equalsExcludingId(subtype) } != null) {
            return false
        }
        val newSubtypeList = subtypeList + subtypeToAdd
        persistNewSubtypeList(newSubtypeList)
        return true
    }

    fun getCurrencySet(subtypeToSearch: Subtype): CurrencySet {
        return keyboardManager.resources.currencySets.value[subtypeToSearch.currencySet] ?: CurrencySet.Fallback
    }

    fun getSubtypeById(id: Long): Subtype? {
        val subtypeList = subtypes
        return subtypeList.find { it.id == id }
    }

    fun getSubtypePresetForLocale(locale: FlorisLocale): SubtypePreset? {
        val presets = keyboardManager.resources.subtypePresets.value
        return presets.find { it.locale == locale } ?: presets.find { it.locale.language == locale.language }
    }

    fun modifySubtypeWithSameId(subtypeToModify: Subtype) {
        val subtypeList = subtypes
        val index = subtypeList.indexOfFirst { subtypeToModify.id == it.id }
        if (index >= 0 && index < subtypeList.size) {
            val newSubtypeList = subtypeList.mapIndexed { n, subtype ->
                if (n == index) {
                    subtypeToModify
                } else {
                    subtype
                }
            }
            persistNewSubtypeList(newSubtypeList)
        }
    }

    fun removeSubtype(subtypeToRemove: Subtype) {
        val subtypeList = subtypes
        val indexToRemove = subtypeList.indexOf(subtypeToRemove)
        if (indexToRemove in subtypeList.indices) {
            val newSubtypeList = subtypeList.mapIndexedNotNull { n, subtype ->
                if (n != indexToRemove) {
                    subtype
                } else {
                    null
                }
            }
            persistNewSubtypeList(newSubtypeList)
            evaluateActiveSubtype(newSubtypeList)
        }
    }

    fun switchToPrevSubtype() = scope.launch {
        val subtypeList = subtypes
        if (subtypeList.size <= 1) return@launch

        val cachedActiveSubtype = activeSubtype
        var triggerNextSubtype = false
        var newActiveSubtype: Subtype = Subtype.DEFAULT
        for (subtype in subtypeList.asReversed()) {
            if (triggerNextSubtype) {
                triggerNextSubtype = false
                newActiveSubtype = subtype
            } else if (subtype == cachedActiveSubtype) {
                triggerNextSubtype = true
            }
        }
        if (triggerNextSubtype) {
            newActiveSubtype = subtypeList.last()
        }
        prefs.localization.activeSubtypeId.set(newActiveSubtype.id)
        activeSubtype = newActiveSubtype
    }

    fun switchToNextSubtype() = scope.launch {
        val subtypeList = subtypes
        if (subtypeList.size <= 1) return@launch

        val cachedActiveSubtype = activeSubtype
        var triggerNextSubtype = false
        var newActiveSubtype: Subtype = Subtype.DEFAULT
        for (subtype in subtypeList) {
            if (triggerNextSubtype) {
                triggerNextSubtype = false
                newActiveSubtype = subtype
            } else if (subtype == cachedActiveSubtype) {
                triggerNextSubtype = true
            }
        }
        if (triggerNextSubtype) {
            newActiveSubtype = subtypeList.first()
        }
        prefs.localization.activeSubtypeId.set(newActiveSubtype.id)
        activeSubtype = newActiveSubtype
    }

    fun switchToSubtypeById(id: Long) = scope.launch {
        if (subtypes.any { it.id == id }) {
            activeSubtype = getSubtypeById(id)!!
            prefs.localization.activeSubtypeId.set(id)
        }
    }
}
