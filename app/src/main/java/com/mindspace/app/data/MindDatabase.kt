package com.mindspace.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "entries", indices = [Index("createdAt"), Index("category"), Index("kind")])
data class MindEntry(
    @PrimaryKey val id: String,
    val title: String,
    val body: String,
    val kind: String,
    val category: String,
    val status: String = "Exploring",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "conversations", indices = [Index("updatedAt")])
data class Conversation(
    @PrimaryKey val id: String,
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "messages", indices = [Index("conversationId"), Index("createdAt")])
data class ChatMessage(
    @PrimaryKey val id: String,
    val conversationId: String,
    val role: String,
    val content: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface MindDao {
    @Query("SELECT * FROM entries ORDER BY createdAt DESC")
    fun observeEntries(): Flow<List<MindEntry>>

    @Query("SELECT * FROM entries ORDER BY createdAt DESC")
    suspend fun allEntries(): List<MindEntry>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveEntry(entry: MindEntry)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveEntries(entries: List<MindEntry>)

    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun deleteEntry(id: String)

    @Query("DELETE FROM entries")
    suspend fun clearEntries()

    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
    fun observeConversations(): Flow<List<Conversation>>

    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
    suspend fun allConversations(): List<Conversation>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveConversation(conversation: Conversation)

    @Query("UPDATE conversations SET updatedAt = :updatedAt WHERE id = :id")
    suspend fun touchConversation(id: String, updatedAt: Long)

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC")
    fun observeMessages(conversationId: String): Flow<List<ChatMessage>>

    @Query("SELECT * FROM messages ORDER BY createdAt ASC")
    suspend fun allMessages(): List<ChatMessage>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveMessage(message: ChatMessage)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveMessages(messages: List<ChatMessage>)

    @Query("DELETE FROM messages")
    suspend fun clearMessages()

    @Query("DELETE FROM conversations")
    suspend fun clearConversations()
}

@Database(
    entities = [MindEntry::class, Conversation::class, ChatMessage::class],
    version = 1,
    exportSchema = true
)
abstract class MindDatabase : RoomDatabase() {
    abstract fun dao(): MindDao

    companion object {
        @Volatile private var INSTANCE: MindDatabase? = null

        fun get(context: Context): MindDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MindDatabase::class.java,
                    "mind_local.db"
                ).build().also { INSTANCE = it }
            }
    }
}
