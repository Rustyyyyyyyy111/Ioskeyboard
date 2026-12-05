package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        ClipboardEntry::class,
        QuickTextSnippet::class,
        LearnedWord::class,
        EmojiUsage::class
    ],
    version = 2,
    exportSchema = false
)
abstract class KeyboardDatabase : RoomDatabase() {
    abstract fun clipboardDao(): ClipboardDao
    abstract fun quickTextDao(): QuickTextDao
    abstract fun learnedWordDao(): LearnedWordDao
    abstract fun emojiUsageDao(): EmojiUsageDao

    companion object {
        const val DB_NAME = "ios_keyboard.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `emoji_usage` (
                        `emoji` TEXT NOT NULL,
                        `count` INTEGER NOT NULL,
                        `lastUsedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`emoji`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun create(context: Context): KeyboardDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                KeyboardDatabase::class.java,
                DB_NAME
            )
                .addMigrations(MIGRATION_1_2)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        CoroutineScope(Dispatchers.IO).launch {
                            seedStarterQuickTexts(db)
                        }
                    }
                })
                .build()
        }

        private fun seedStarterQuickTexts(db: SupportSQLiteDatabase) {
            val now = System.currentTimeMillis()
            val samples = listOf(
                Triple("Lời chào", "Chào bạn, chúc bạn một ngày tốt lành!", "Chào hỏi"),
                Triple("Đang trên đường", "Mình đang trên đường tới, khoảng 10 phút nữa nhé.", "Phản hồi"),
                Triple("Cảm ơn", "Cảm ơn bạn rất nhiều! Có gì cần thêm cứ nhắn mình nhé.", "Mẫu câu")
            )
            for ((title, content, category) in samples) {
                db.execSQL(
                    "INSERT INTO quick_text_snippets (title, content, category, updatedAt) VALUES (?, ?, ?, ?)",
                    arrayOf<Any>(title, content, category, now)
                )
            }
        }
    }
}
