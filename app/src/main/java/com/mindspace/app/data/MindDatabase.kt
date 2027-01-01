package com.mindspace.app.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "notes")
data class Note(
    @PrimaryKey val id: String,
    val title: String,
    val body: String,
    val category: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "chats", indices = [Index("updatedAt")])
data class Chat(
    @PrimaryKey val id: String,
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "messages", indices = [Index("chatId")])
data class ChatMessage(
    @PrimaryKey val id: String,
    val chatId: String,
    val role: String,
    val content: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface MindDao {
    @Query("SELECT * FROM notes ORDER BY createdAt DESC")
    fun notes(): Flow<List<Note>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveNote(note: Note)
    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteNote(id: String)

    @Query("SELECT * FROM chats ORDER BY updatedAt DESC")
    fun chats(): Flow<List<Chat>>
    @Query("SELECT * FROM messages WHERE chatId = :chatId ORDER BY createdAt ASC")
    fun messages(chatId: String): Flow<List<ChatMessage>>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveChat(chat: Chat)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveMessage(message: ChatMessage)
    @Query("UPDATE chats SET updatedAt = :time WHERE id = :id")
    suspend fun touchChat(id: String, time: Long)
    @Query("DELETE FROM messages WHERE chatId = :id")
    suspend fun deleteChatMessages(id: String)
    @Query("DELETE FROM chats WHERE id = :id")
    suspend fun deleteChat(id: String)
    @Query("SELECT * FROM notes ORDER BY createdAt DESC")
    suspend fun allNotes(): List<Note>
    @Query("SELECT * FROM chats ORDER BY updatedAt DESC")
    suspend fun allChats(): List<Chat>
    @Query("SELECT * FROM messages ORDER BY createdAt ASC")
    suspend fun allMessages(): List<ChatMessage>
}

@Database(entities = [Note::class, Chat::class, ChatMessage::class], version = 1, exportSchema = true)
abstract class MindDatabase : RoomDatabase() {
    abstract fun dao(): MindDao
    companion object {
        @Volatile private var instance: MindDatabase? = null
        fun get(context: Context): MindDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, MindDatabase::class.java, "mind.db")
                .build().also { instance = it }
        }
    }
}
