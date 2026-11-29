package com.example.data.remote

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import com.example.R
import com.example.data.local.AiProviderEntity
import com.example.data.local.ConversationEntity
import com.example.data.local.MessageEntity
import com.example.data.local.UsageRecordEntity
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
  CREATE("create"),
  UPDATE("update"),
  DELETE("delete"),
  LIST("list"),
  GET("get"),
  WRITE("write"),
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
  val causes = generateSequence(exception) { it.cause }
  val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
    ?: causes.firstOrNull { it !is CancellationException }
    ?: exception

  val currentUser = Firebase.auth.currentUser
  val providerInfoList = currentUser?.providerData?.map { provider ->
    JSONObject().apply {
      put("providerId", provider.providerId)
      put("email", provider.email)
    }
  } ?: emptyList()

  val authInfoJson = JSONObject().apply {
    put("userId", currentUser?.uid)
    put("email", currentUser?.email)
    put("emailVerified", currentUser?.isEmailVerified)
    put("tenantId", currentUser?.tenantId)
    put("providerInfo", JSONArray(providerInfoList))
  }

  val errorInfoJson = JSONObject().apply {
    put("error", rootError.message ?: rootError.toString())
    put("operationType", operationType.value)
    put("path", path)
    put("authInfo", authInfoJson)
  }

  val jsonString = errorInfoJson.toString()
  Log.e("FirestoreError", "Firestore Error: $jsonString")
  return jsonString
}

@Keep
@IgnoreExtraProperties
data class FsConversation(
  val userId: String = "",
  val title: String = "",
  val activeModelId: String = "",
  val lastMessagePreview: String = "",
  val pinned: Boolean = false,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FsMessage(
  val userId: String = "",
  val conversationId: String = "",
  val role: String = "USER",
  val content: String = "",
  val modelId: String = "",
  val providerName: String = "",
  val routingReason: String = "",
  val status: String = "COMPLETE",
  val attachmentIdsCsv: String = "",
  val edited: Boolean = false,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

private fun resolveFirestoreDatabaseId(context: Context): String {
  val resId = context.resources.getIdentifier("firestore_database_id", "string", context.packageName)
  if (resId != 0) {
    val value = context.getString(resId)
    if (value.isNotBlank()) return value
  }
  return "(default)"
}

class FirestoreSyncRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      resolveFirestoreDatabaseId(context.applicationContext)
    )
  )

  private fun requireUserId(): String {
    return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
      ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
  }

  suspend fun ensureUserProfile(displayName: String, preferredLanguage: String): Result<Unit> {
    var docPath = "users/unauthenticated"
    return try {
      val uid = requireUserId()
      val docRef = db.collection("users").document(uid)
      docPath = docRef.path
      val existing = docRef.get().await()
      if (!existing.exists()) {
        docRef.set(
          mapOf(
            "userId" to uid,
            "displayName" to displayName.trim().ifBlank { "NOVA User" }.take(60),
            "role" to "USER",
            "preferredLanguage" to if (preferredLanguage == "MS") "MS" else "EN",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      } else {
        docRef.update(
          mapOf(
            "displayName" to displayName.trim().ifBlank { "NOVA User" }.take(60),
            "preferredLanguage" to if (preferredLanguage == "MS") "MS" else "EN",
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  fun observeUserConversations(userId: String): Flow<List<ConversationEntity>> = flow {
    if (userId.isBlank() || auth.currentUser?.uid != userId) return@flow
    val path = "users/$userId/conversations"
    emitAll(
      db.collection("users").document(userId).collection("conversations")
        .orderBy("updatedAt", Query.Direction.DESCENDING)
        .snapshots()
        .map { snapshot ->
          snapshot.documents.mapNotNull { doc ->
            val fs = doc.toObject(FsConversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
              ?: return@mapNotNull null
            ConversationEntity(
              id = doc.id,
              userId = fs.userId,
              title = fs.title,
              activeModelId = fs.activeModelId,
              lastMessagePreview = fs.lastMessagePreview,
              isPinned = fs.pinned,
              createdAt = fs.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
              updatedAt = fs.updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
            )
          }
        }
        .catch { error ->
          val fsErr = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (fsErr == null && error is CancellationException) throw error
          val ex = fsErr ?: (error as? Exception)
          if (ex != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(ex, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun syncConversation(conv: ConversationEntity): Result<Unit> {
    var docPath = "users/unauthenticated/conversations/${conv.id}"
    return try {
      val uid = requireUserId()
      val docRef = db.collection("users").document(uid)
        .collection("conversations").document(conv.id)
      docPath = docRef.path
      val existing = docRef.get().await()
      if (!existing.exists()) {
        docRef.set(
          mapOf(
            "userId" to uid,
            "title" to conv.title.take(120).ifBlank { "New conversation" },
            "activeModelId" to conv.activeModelId.take(120),
            "lastMessagePreview" to conv.lastMessagePreview.take(300),
            "pinned" to conv.isPinned,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      } else {
        docRef.update(
          mapOf(
            "title" to conv.title.take(120).ifBlank { "New conversation" },
            "activeModelId" to conv.activeModelId.take(120),
            "lastMessagePreview" to conv.lastMessagePreview.take(300),
            "pinned" to conv.isPinned,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  suspend fun deleteConversation(conversationId: String): Result<Unit> {
    var docPath = "users/unauthenticated/conversations/$conversationId"
    return try {
      val uid = requireUserId()
      val docRef = db.collection("users").document(uid)
        .collection("conversations").document(conversationId)
      docPath = docRef.path
      docRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }

  suspend fun syncMessage(message: MessageEntity): Result<Unit> {
    var docPath = "users/unauthenticated/conversations/${message.conversationId}/messages/${message.id}"
    return try {
      val uid = requireUserId()
      val docRef = db.collection("users").document(uid)
        .collection("conversations").document(message.conversationId)
        .collection("messages").document(message.id)
      docPath = docRef.path
      val safeStatus = when (message.status) {
        "STOPPED", "ERROR" -> message.status
        else -> "COMPLETE"
      }
      val existing = docRef.get().await()
      if (!existing.exists()) {
        docRef.set(
          mapOf(
            "userId" to uid,
            "conversationId" to message.conversationId,
            "role" to if (message.role == "USER") "USER" else "ASSISTANT",
            "content" to message.content.take(100000),
            "modelId" to message.modelId.take(120),
            "providerName" to message.providerName.take(120),
            "routingReason" to message.routingReason.take(200),
            "status" to safeStatus,
            "attachmentIdsCsv" to message.attachmentIdsCsv.take(2000),
            "edited" to message.isEdited,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      } else {
        docRef.update(
          mapOf(
            "content" to message.content.take(100000),
            "edited" to message.isEdited,
            "status" to safeStatus,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  suspend fun syncProvider(provider: AiProviderEntity): Result<Unit> {
    if (provider.isBuiltIn || provider.format != "OPENAI_COMPATIBLE") return Result.success(Unit)
    var docPath = "users/unauthenticated/providers/${provider.id}"
    return try {
      val uid = requireUserId()
      val docRef = db.collection("users").document(uid)
        .collection("providers").document(provider.id)
      docPath = docRef.path
      val existing = docRef.get().await()
      if (!existing.exists()) {
        docRef.set(
          mapOf(
            "userId" to uid,
            "name" to provider.name.take(100),
            "format" to "OPENAI_COMPATIBLE",
            "endpointUrl" to provider.endpointUrl.take(300),
            "hasApiKey" to provider.hasApiKey,
            "apiKeyMask" to provider.apiKeyMask.take(32),
            "enabled" to provider.isEnabled,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      } else {
        docRef.update(
          mapOf(
            "name" to provider.name.take(100),
            "endpointUrl" to provider.endpointUrl.take(300),
            "hasApiKey" to provider.hasApiKey,
            "apiKeyMask" to provider.apiKeyMask.take(32),
            "enabled" to provider.isEnabled,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  suspend fun syncUsageRecord(record: UsageRecordEntity): Result<Unit> {
    var docPath = "users/unauthenticated/usageRecords/${record.id}"
    return try {
      val uid = requireUserId()
      val docRef = db.collection("users").document(uid)
        .collection("usageRecords").document(record.id)
      docPath = docRef.path
      docRef.set(
        mapOf(
          "userId" to uid,
          "providerName" to record.providerName.take(120),
          "modelId" to record.modelId.take(120),
          "taskType" to record.taskType,
          "promptChars" to record.promptChars.coerceAtLeast(0),
          "responseChars" to record.responseChars.coerceAtLeast(0),
          "latencyMs" to record.latencyMs.coerceAtLeast(0L),
          "succeeded" to record.succeeded,
          "errorMessage" to record.errorMessage.take(1000),
          "createdAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }
}
