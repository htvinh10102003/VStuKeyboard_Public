package dev.patrickgold.florisboard.ime.dictionary

import androidx.room.*
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "vstu_dictionary")
data class WordEntity(
    @PrimaryKey val word: String,
    @ColumnInfo(name = "baseScore") val baseScore: Int,
    @ColumnInfo(name = "user_score") var userScore: Int = 0
)

@Dao
interface WordDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(words: List<WordEntity>)

    @Query("SELECT * FROM vstu_dictionary")
    suspend fun getAllWords(): List<WordEntity>

    @Query("SELECT * FROM vstu_dictionary WHERE word = :word LIMIT 1")
    suspend fun queryExact(word: String): List<WordEntity>


    // Cập nhật điểm User cày được
    @Query("UPDATE vstu_dictionary SET user_score = user_score + :scoreToAdd WHERE word = :word")
    suspend fun addScoreToWord(word: String, scoreToAdd: Int)
}

@Database(entities = [WordEntity::class], version = 1, exportSchema = false)
abstract class VStuDatabase : RoomDatabase() {
    abstract fun wordDao(): WordDao

    companion object {
        @Volatile
        private var INSTANCE: VStuDatabase? = null

        fun getDatabase(context: android.content.Context): VStuDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    VStuDatabase::class.java,
                    "vstu_smart_dict.db"
                ).build()
                INSTANCE = instance
                instance
            }
        }
    }
}
