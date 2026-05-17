package dev.patrickgold.florisboard.ime.nlp

import android.content.Context
import android.os.SystemClock
import android.util.LruCache
import dev.patrickgold.florisboard.app.FlorisPreferenceStore
import dev.patrickgold.florisboard.clipboardManager
import dev.patrickgold.florisboard.editorInstance
import dev.patrickgold.florisboard.ime.clipboard.provider.ClipboardItem
import dev.patrickgold.florisboard.ime.clipboard.provider.ItemType
import dev.patrickgold.florisboard.ime.core.Subtype
import dev.patrickgold.florisboard.ime.editor.EditorContent
import dev.patrickgold.florisboard.ime.editor.EditorRange
import dev.patrickgold.florisboard.ime.media.emoji.EmojiSuggestionProvider
import dev.patrickgold.florisboard.ime.nlp.han.HanShapeBasedLanguageProvider
import dev.patrickgold.florisboard.ime.nlp.latin.LatinLanguageProvider
import dev.patrickgold.florisboard.keyboardManager
import dev.patrickgold.florisboard.lib.util.NetworkUtils
import dev.patrickgold.florisboard.subtypeManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.florisboard.lib.kotlin.guardedByLock
import org.florisboard.lib.kotlin.collectLatestIn
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.properties.Delegates

private const val BLANK_STR_PATTERN = "^\\s*$"

class NlpManager(private val context: Context) {
    private val blankStrRegex = Regex(BLANK_STR_PATTERN)
    private var lastWordCommitted: String? = null

    // 🔥 KHỞI TẠO ROOM DATABASE SIÊU TỐC
    private val florisDictDao by lazy {
        androidx.room.Room.databaseBuilder(
            context.applicationContext,
            dev.patrickgold.florisboard.ime.dictionary.FlorisUserDictionaryDatabase::class.java,
            dev.patrickgold.florisboard.ime.dictionary.FlorisUserDictionaryDatabase.DB_FILE_NAME
        ).fallbackToDestructiveMigration().build().userDictionaryDao()
    }

    private val prefs by FlorisPreferenceStore
    private val clipboardManager by context.clipboardManager()
    private val editorInstance by context.editorInstance()
    private val keyboardManager by context.keyboardManager()
    private val subtypeManager by context.subtypeManager()

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val clipboardSuggestionProvider = ClipboardSuggestionProvider(context)
    private val emojiSuggestionProvider = EmojiSuggestionProvider(context)
    private val providers = guardedByLock {
        mapOf(
            LatinLanguageProvider.ProviderId to ProviderInstanceWrapper(LatinLanguageProvider(context)),
            HanShapeBasedLanguageProvider.ProviderId to ProviderInstanceWrapper(HanShapeBasedLanguageProvider(context)),
        )
    }
    private val providersForceSuggestionOn = mutableMapOf<String, Boolean>()

    private val internalSuggestionsGuard = Mutex()
    private var internalSuggestions by Delegates.observable(SystemClock.uptimeMillis() to listOf<SuggestionCandidate>()) { _, _, _ ->
        scope.launch { assembleCandidates() }
    }

    private val _activeCandidatesFlow = MutableStateFlow(listOf<SuggestionCandidate>())
    val activeCandidatesFlow = _activeCandidatesFlow.asStateFlow()
    inline var activeCandidates
        get() = activeCandidatesFlow.value
        private set(v) {
            _activeCandidatesFlow.value = v
        }

    val debugOverlaySuggestionsInfos = LruCache<Long, Pair<String, SpellingResult>>(10)
    var debugOverlayVersion = MutableStateFlow(0)

    init {
        clipboardManager.primaryClipFlow.collectLatestIn(scope) { assembleCandidates() }
        prefs.suggestion.enabled.asFlow().collectLatestIn(scope) { assembleCandidates() }
        prefs.clipboard.suggestionEnabled.asFlow().collectLatestIn(scope) { assembleCandidates() }
        prefs.emoji.suggestionEnabled.asFlow().collectLatestIn(scope) { assembleCandidates() }
        subtypeManager.activeSubtypeFlow.collectLatestIn(scope) { subtype -> preload(subtype) }
    }

    fun learnWordAndCombo(currentWord: String) {
        if (currentWord.isBlank() || keyboardManager.activeState.isIncognitoMode) return
        scope.launch(Dispatchers.IO) {
            try {
                florisDictDao.boostWord(currentWord)
                lastWordCommitted?.let { prev ->
                    florisDictDao.learnBigram(prev, currentWord)
                }
                lastWordCommitted = currentWord
            } catch (e: Exception) { e.printStackTrace() }
        }
    }

    fun updateCompetitiveFrequencies(winner: SuggestionCandidate, losers: List<SuggestionCandidate>) {
        scope.launch(Dispatchers.IO) {
            try {
                val winnerWord = winner.text.toString()
                if (winnerWord.isNotBlank()) florisDictDao.boostWord(winnerWord)
                val loserWords = losers.map { it.text.toString() }.filter { it.isNotBlank() }
                if (loserWords.isNotEmpty()) florisDictDao.penalizeWords(loserWords)
            } catch (e: Exception) { e.printStackTrace() }
        }
    }

    fun suggest(subtype: Subtype, content: EditorContent) {
        val reqTime = SystemClock.uptimeMillis()
        scope.launch {
            try {
                val emojiSuggestions = if (prefs.emoji.suggestionEnabled.get()) {
                    emojiSuggestionProvider.suggest(subtype, content, prefs.emoji.suggestionCandidateMaxCount.get(), !prefs.suggestion.blockPossiblyOffensive.get(), keyboardManager.activeState.isIncognitoMode)
                } else emptyList()

                // 🔥 VSTU FIX LỚP 1: Bọc try-catch riêng cho nativeSuggestions
                // Để nếu cỗ máy gốc của Florisboard chết vì Icon Zalo, nó không kéo sập cả hàm!
                val nativeSuggestions = try {
                    getSuggestionProvider(subtype).suggest(
                        subtype, content, 8, !prefs.suggestion.blockPossiblyOffensive.get(), keyboardManager.activeState.isIncognitoMode
                    )
                } catch (e: Exception) {
                    emptyList()
                }

                val suggestions = when {
                    emojiSuggestions.isNotEmpty() && prefs.emoji.suggestionType.get().prefix.isNotEmpty() -> emptyList()

                    subtype.primaryLocale.language == "vi" -> {
                        // 🔥 VSTU FIX LỚP 2: Lột sạch Icon Zalo (tàng hình) thành Dấu Cách ngay lúc đọc Text
                        val rawText = content.textBeforeSelection?.toString() ?: ""
                        val safeTextBefore = rawText.replace('\uFFFC', ' ')

                        val isTypingNewWord = safeTextBefore.isNotEmpty() && !safeTextBefore.last().isLetterOrDigit()

                        if (isTypingNewWord) {
                            val words = safeTextBefore.split(Regex("[^\\p{L}\\p{Nd}]+")).filter { it.isNotBlank() }
                            if (words.isNotEmpty()) {
                                val lastWord = words.last()
                                val nextWordResults = florisDictDao.getNextWords(lastWord, 5).map { word ->
                                    WordSuggestionCandidate(
                                        text = word,
                                        secondaryText = "",
                                        confidence = 1.0,
                                        isEligibleForAutoCommit = false,
                                        sourceProvider = null
                                    )
                                }
                                (nextWordResults + nativeSuggestions).distinctBy { it.text.toString() }.take(8)
                            } else nativeSuggestions
                        } else {
                            nativeSuggestions
                        }
                    }
                    else -> nativeSuggestions
                }

                internalSuggestionsGuard.withLock {
                    if (internalSuggestions.first < reqTime) {
                        internalSuggestions = reqTime to buildList {
                            addAll(emojiSuggestions)
                            addAll(suggestions)
                        }
                    }
                }
            } catch (e: Exception) {
                // 🔥 VSTU FIX LỚP 3: Phên dậu cuối cùng, bất kể lỗi gì thì Coroutine này vẫn SỐNG!
                android.util.Log.e("VSTU_BUG", "Cỗ máy NLP được cứu khỏi Crash: ${e.message}")
            }
        }
    }

    // --- CÁC HÀM CƠ BẢN CỦA FLORISBOARD (ĐÃ SỬA LỖI TRUYỀN THAM SỐ) ---
    fun getActivePunctuationRule(): PunctuationRule = getPunctuationRule(subtypeManager.activeSubtype)
    fun getPunctuationRule(subtype: Subtype): PunctuationRule = keyboardManager.resources.punctuationRules.value[subtype.punctuationRule] ?: PunctuationRule.Fallback
    private suspend fun getSpellingProvider(subtype: Subtype): SpellingProvider = providers.withLock { it[subtype.nlpProviders.spelling] }?.provider as? SpellingProvider ?: FallbackNlpProvider
    private suspend fun getSuggestionProvider(subtype: Subtype): SuggestionProvider = providers.withLock { it[subtype.nlpProviders.suggestion] }?.provider as? SuggestionProvider ?: FallbackNlpProvider
    fun preload(subtype: Subtype) { scope.launch { emojiSuggestionProvider.preload(subtype); providers.withLock { providers -> subtype.nlpProviders.forEach { _, providerId -> providers[providerId]?.let { it.createIfNecessary(); it.preload(subtype) } } } } }
    suspend fun spell(subtype: Subtype, word: String, precedingWords: List<String>, followingWords: List<String>, maxSuggestionCount: Int): SpellingResult = getSpellingProvider(subtype).spell(subtype, word, precedingWords, followingWords, maxSuggestionCount, !prefs.suggestion.blockPossiblyOffensive.get(), keyboardManager.activeState.isIncognitoMode)

    // 🔥 FIX LỖI Ở ĐÂY: Đã truyền đủ 4 tham số (subtypeManager.activeSubtype, textBeforeSelection, breakIterators, localLastCommitPosition)
    suspend fun determineLocalComposing(textBeforeSelection: CharSequence, breakIterators: BreakIteratorGroup, localLastCommitPosition: Int): EditorRange =
        getSuggestionProvider(subtypeManager.activeSubtype).determineLocalComposing(subtypeManager.activeSubtype, textBeforeSelection, breakIterators, localLastCommitPosition)

    fun providerForcesSuggestionOn(subtype: Subtype): Boolean = providersForceSuggestionOn.getOrPut(subtype.nlpProviders.suggestion) { runBlocking { getSuggestionProvider(subtype).forcesSuggestionOn } }
    fun isSuggestionOn(): Boolean = prefs.suggestion.enabled.get() || prefs.emoji.suggestionEnabled.get() || providerForcesSuggestionOn(subtypeManager.activeSubtype)
    fun suggestDirectly(suggestions: List<SuggestionCandidate>) { val reqTime = SystemClock.uptimeMillis(); runBlocking { internalSuggestions = reqTime to suggestions } }
    fun clearSuggestions() { val reqTime = SystemClock.uptimeMillis(); runBlocking { internalSuggestions = reqTime to emptyList() } }
    fun getAutoCommitCandidate(): SuggestionCandidate? = activeCandidates.firstOrNull { it.isEligibleForAutoCommit }
    fun removeSuggestion(subtype: Subtype, candidate: SuggestionCandidate): Boolean = runBlocking { candidate.sourceProvider?.removeSuggestion(subtype, candidate) == true }.also { result -> if (result) { scope.launch { if (candidate is ClipboardSuggestionCandidate) assembleCandidates() else suggest(subtypeManager.activeSubtype, editorInstance.activeContent) } } }
    fun getListOfWords(subtype: Subtype): List<String> = runBlocking { getSuggestionProvider(subtype).getListOfWords(subtype) }
    fun getFrequencyForWord(subtype: Subtype, word: String): Double = runBlocking { getSuggestionProvider(subtype).getFrequencyForWord(subtype, word) }
    private fun assembleCandidates() { runBlocking { val candidates = when { isSuggestionOn() -> { clipboardSuggestionProvider.suggest(Subtype.DEFAULT, editorInstance.activeContent, 8, !prefs.suggestion.blockPossiblyOffensive.get(), keyboardManager.activeState.isIncognitoMode).ifEmpty { buildList { internalSuggestionsGuard.withLock { addAll(internalSuggestions.second) } } } } else -> emptyList() }; activeCandidates = candidates; autoExpandCollapseSmartbarActions(candidates, NlpInlineAutofill.suggestions.value) } }
    fun autoExpandCollapseSmartbarActions(list1: List<*>?, list2: List<*>?) { if (!prefs.smartbar.enabled.get()) return; val isSelection = editorInstance.activeContent.selection.isSelectionMode; val isExpanded = list1.isNullOrEmpty() && list2.isNullOrEmpty() || isSelection; scope.launch { prefs.smartbar.sharedActionsExpandWithAnimation.set(false); prefs.smartbar.sharedActionsExpanded.set(isExpanded) } }
    fun addToDebugOverlay(word: String, info: SpellingResult) { debugOverlaySuggestionsInfos.put(System.currentTimeMillis(), word to info); debugOverlayVersion.update { it + 1 } }
    fun clearDebugOverlay() { debugOverlaySuggestionsInfos.evictAll(); debugOverlayVersion.update { it + 1 } }

    private class ProviderInstanceWrapper(val provider: NlpProvider) {
        private var isInstanceAlive = AtomicBoolean(false)
        suspend fun createIfNecessary() { if (!isInstanceAlive.getAndSet(true)) provider.create() }
        suspend fun preload(subtype: Subtype) { provider.preload(subtype) }
        suspend fun destroyIfNecessary() { if (isInstanceAlive.getAndSet(true)) provider.destroy() }
    }

    inner class ClipboardSuggestionProvider internal constructor(private val context: Context) : SuggestionProvider {
        private var lastClipboardItemId: Long = -1
        override val providerId = "org.florisboard.nlp.providers.clipboard"
        override suspend fun create() { }
        override suspend fun preload(subtype: Subtype) { }
        override suspend fun suggest(subtype: Subtype, content: EditorContent, maxCandidateCount: Int, allowPossiblyOffensive: Boolean, isPrivateSession: Boolean): List<SuggestionCandidate> { if (!prefs.clipboard.suggestionEnabled.get()) return emptyList(); val currentItem = validateClipboardItem(clipboardManager.primaryClip, lastClipboardItemId, content.text) ?: return emptyList(); return buildList { val now = System.currentTimeMillis(); if ((now - currentItem.creationTimestampMs) < prefs.clipboard.suggestionTimeout.get() * 1000) { add(ClipboardSuggestionCandidate(currentItem, sourceProvider = this@ClipboardSuggestionProvider, context = context)); if (currentItem.isSensitive) return@buildList; if (currentItem.type == ItemType.TEXT) { val text = currentItem.stringRepresentation(); val matches = buildList { addAll(NetworkUtils.getEmailAddresses(text)); addAll(NetworkUtils.getUrls(text)); addAll(NetworkUtils.getPhoneNumbers(text)) }; matches.forEachIndexed { i, match -> val isUniqueMatch = matches.subList(0, i).all { prevMatch -> prevMatch.value != match.value && prevMatch.range.intersect(match.range).isEmpty() }; if (match.value != text && isUniqueMatch) { add(ClipboardSuggestionCandidate(clipboardItem = currentItem.copy(text = if (match.value.startsWith("(") && match.value.endsWith(")")) match.value.substring(1, match.value.length - 1) else match.value), sourceProvider = this@ClipboardSuggestionProvider, context = context)) } } } } } }
        override suspend fun notifySuggestionAccepted(subtype: Subtype, candidate: SuggestionCandidate) { if (candidate is ClipboardSuggestionCandidate) lastClipboardItemId = candidate.clipboardItem.id }
        override suspend fun notifySuggestionReverted(subtype: Subtype, candidate: SuggestionCandidate) { }
        override suspend fun removeSuggestion(subtype: Subtype, candidate: SuggestionCandidate): Boolean { if (candidate is ClipboardSuggestionCandidate) { lastClipboardItemId = candidate.clipboardItem.id; return true }; return false }
        override suspend fun getListOfWords(subtype: Subtype): List<String> = emptyList()
        override suspend fun getFrequencyForWord(subtype: Subtype, word: String): Double = 0.0
        override suspend fun destroy() { }
        private fun validateClipboardItem(currentItem: ClipboardItem?, lastItemId: Long, contentText: String) = currentItem?.takeIf { it.id != lastItemId && contentText.isBlank() && !currentItem.text.isNullOrBlank() && !blankStrRegex.matches(currentItem.text) }
    }
}
