package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AiProviderEntity
import com.example.data.local.MessageEntity
import com.example.data.local.NovaDatabase
import com.example.data.repository.ChatRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("NOVA AI Studio", appName)
  }

  @Test
  fun `saving messages does not delete conversation messages via cascade`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder(context, NovaDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    try {
      val dao = db.novaDao()
      val repo = ChatRepository(dao, null)

      val conv = repo.createConversation("Test Chat", "custom-model")
      val userMsg = MessageEntity(
        id = "msg-user-1",
        conversationId = conv.id,
        role = "USER",
        content = "Hello NOVA",
        modelId = "custom-model",
        providerName = "Custom AI",
      )
      repo.saveMessage(userMsg)

      val assistantMsg = MessageEntity(
        id = "msg-assistant-1",
        conversationId = conv.id,
        role = "ASSISTANT",
        content = "Hi! How can I help?",
        modelId = "custom-model",
        providerName = "Custom AI",
      )
      repo.saveMessage(assistantMsg)

      val persisted = repo.getMessages(conv.id)
      assertEquals(2, persisted.size)
      assertEquals("Hello NOVA", persisted[0].content)
      assertEquals("Hi! How can I help?", persisted[1].content)
    } finally {
      db.close()
    }
  }

  @Test
  fun `ensureSeeded removes built-in providers leaving custom AI only`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = Room.inMemoryDatabaseBuilder(context, NovaDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    try {
      val dao = db.novaDao()
      dao.upsertProvider(
        AiProviderEntity(
          id = "provider_gemini_builtin",
          name = "Google Gemini",
          format = "BUILT_IN_GEMINI",
          endpointUrl = "firebase://ai-logic",
          isBuiltIn = true,
        )
      )
      NovaDatabase.ensureSeeded(dao)
      assertTrue(dao.getProviders().isEmpty())
    } finally {
      db.close()
    }
  }
}
