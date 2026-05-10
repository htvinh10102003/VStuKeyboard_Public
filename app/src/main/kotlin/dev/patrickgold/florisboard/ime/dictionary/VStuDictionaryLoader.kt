package dev.patrickgold.florisboard.ime.dictionary

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

object VStuDictionaryLoader {

    suspend fun initializeIfNeeded(context: Context, database: VStuDatabase) {
        withContext(Dispatchers.IO) {
            try {
                val currentWordCount = database.wordDao().getAllWords().size
                if (currentWordCount == 0) {

                    // 1. Đọc file
                    val inputStream = context.assets.open("vstu_dictionary.json")
                    val jsonString = inputStream.bufferedReader().use { it.readText() }

                    // 2. Decode
                    val jsonFormat = Json { ignoreUnknownKeys = true }
                    val wordsList = jsonFormat.decodeFromString<List<WordEntity>>(jsonString)

                    // 3. Insert vào Database
                    database.wordDao().insertAll(wordsList)
                } else {
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
