package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "offline_lessons")
data class OfflineLessonEntity(
    @PrimaryKey val lessonId: String,
    val title: String,
    val category: String,
    val cefrLevel: String,
    val introduction: String,
    val explanation: String,
    val bengaliNote: String,
    val examplesJoined: String,
    val vocabularyJoined: String,
    val speakingPrompt: String,
    val downloadedAtMillis: Long = System.currentTimeMillis()
)

@Dao
interface OfflineLessonDao {
    @Query("SELECT * FROM offline_lessons ORDER BY downloadedAtMillis DESC")
    fun observeDownloadedLessons(): Flow<List<OfflineLessonEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveLesson(lesson: OfflineLessonEntity)

    @Query("DELETE FROM offline_lessons WHERE lessonId = :lessonId")
    suspend fun deleteLesson(lessonId: String)

    @Query("SELECT lessonId FROM offline_lessons")
    fun observeDownloadedIds(): Flow<List<String>>
}

@Database(entities = [OfflineLessonEntity::class], version = 1, exportSchema = false)
abstract class SpeakMateOfflineDb : RoomDatabase() {
    abstract fun offlineLessonDao(): OfflineLessonDao

    companion object {
        @Volatile
        private var instance: SpeakMateOfflineDb? = null

        fun getInstance(context: Context): SpeakMateOfflineDb {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    SpeakMateOfflineDb::class.java,
                    "speakmate_offline.db"
                ).build().also { instance = it }
            }
        }
    }
}
