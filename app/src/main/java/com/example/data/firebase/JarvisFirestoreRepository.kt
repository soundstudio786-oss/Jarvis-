package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.domain.model.ApprovalActionType
import com.example.domain.model.ApprovalRequest
import com.example.domain.model.ApprovalStatus
import com.example.domain.model.ChatMessage
import com.example.domain.model.CorpReport
import com.example.domain.model.CorpTask
import com.example.domain.model.LanguageMode
import com.example.domain.model.MemoryCategory
import com.example.domain.model.MemoryItem
import com.example.domain.model.ModelCatalog
import com.example.domain.model.ReportCategory
import com.example.domain.model.TaskPriority
import com.example.domain.model.TaskStatus
import com.example.domain.model.UserSettings
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class JarvisFirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun <T> Flow<T>.logFirestoreErrors(
        uid: String,
        operationType: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    fun observeUserSettings(userId: String): Flow<UserSettings> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User ID mismatch" }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        UserSettings::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: UserSettings(userId = uid)
                }
                .logFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    suspend fun ensureUserSettingsInitialized(userId: String, defaultName: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val safeName = defaultName.ifBlank { "Boss" }.take(100)
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to safeName,
                    "languageMode" to LanguageMode.AUTO.name,
                    "autoSpeak" to true,
                    "autoRouting" to true,
                    "preferredModel" to ModelCatalog.MODEL_GENERAL,
                    "emergencyStopped" to false,
                    "monthlyTokenBudget" to 500_000L,
                    "tokensUsed" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserSettings(
        userId: String,
        updates: Map<String, Any>
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val docRef = db.collection("users").document(uid)
            val payload = updates.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeMessages(userId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/messages"
        emitAll(
            db.collection("users").document(uid).collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun addMessage(message: ChatMessage): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/messages"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("messages").document()
            path = docRef.path
            val safeText = message.text.trim().ifEmpty { "..." }.take(20000)
            val payload = mapOf(
                "userId" to uid,
                "role" to message.role,
                "text" to safeText,
                "modelUsed" to message.modelUsed.ifBlank { ModelCatalog.MODEL_GENERAL }.take(100),
                "department" to message.department.ifBlank { "PERSONAL" }.take(80),
                "thoughtSummary" to message.thoughtSummary?.takeIf { it.isNotBlank() }?.take(10000),
                "sources" to message.sources.take(20),
                "employeeName" to message.employeeName?.takeIf { it.isNotBlank() }?.take(100),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearMessages(userId: String): Result<Unit> {
        val path = "users/$userId/messages"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val docs = db.collection("users").document(uid).collection("messages").get().await()
            val batch = db.batch()
            docs.documents.forEach { batch.delete(it.reference) }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeMemories(userId: String): Flow<List<MemoryItem>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/memories"
        emitAll(
            db.collection("users").document(uid).collection("memories")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MemoryItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun saveMemory(
        category: MemoryCategory,
        title: String,
        content: String,
        existingId: String? = null,
        department: String = "PERSONAL"
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/memories"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(120)
            val cleanContent = content.trim().take(2000)
            val cleanDept = department.trim().ifBlank { "PERSONAL" }.take(80)
            require(cleanTitle.isNotEmpty() && cleanContent.isNotEmpty()) {
                "Memory title and content must not be empty."
            }
            val collection = db.collection("users").document(uid).collection("memories")
            if (existingId.isNullOrBlank()) {
                val docRef = collection.document()
                path = docRef.path
                val payload = mapOf(
                    "userId" to uid,
                    "category" to category.name,
                    "title" to cleanTitle,
                    "content" to cleanContent,
                    "department" to cleanDept,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                val docRef = collection.document(existingId)
                path = docRef.path
                docRef.update(
                    mapOf(
                        "category" to category.name,
                        "title" to cleanTitle,
                        "content" to cleanContent,
                        "department" to cleanDept,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(memoryId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/memories/$memoryId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("memories").document(memoryId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeTasks(userId: String): Flow<List<CorpTask>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/tasks"
        emitAll(
            db.collection("users").document(uid).collection("tasks")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CorpTask::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun createTask(
        title: String,
        description: String,
        employeeId: String,
        employeeName: String,
        department: String,
        modelUsed: String,
        priority: TaskPriority,
        initialLog: String,
        status: TaskStatus = TaskStatus.RUNNING
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/tasks"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("tasks").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to title.trim().ifEmpty { "Task" }.take(200),
                "description" to description.trim().ifEmpty { title }.take(4000),
                "employeeId" to employeeId.ifBlank { "boss_manual" }.take(80),
                "employeeName" to employeeName.ifBlank { "Boss" }.take(100),
                "department" to department.ifBlank { "Personal" }.take(80),
                "modelUsed" to modelUsed.ifBlank { "manual" }.take(100),
                "status" to status.name,
                "priority" to priority.name,
                "logs" to listOf(initialLog),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTaskDetails(
        taskId: String,
        updates: Map<String, Any>
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/tasks/$taskId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("tasks").document(taskId)
            path = docRef.path
            val payload = updates.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(taskId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/tasks/$taskId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("tasks").document(taskId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTaskProgress(
        taskId: String,
        status: TaskStatus,
        modelUsed: String,
        resultSummary: String?,
        logs: List<String>
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/tasks/$taskId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("tasks").document(taskId)
            path = docRef.path
            val payload = mutableMapOf<String, Any>(
                "status" to status.name,
                "modelUsed" to modelUsed.take(100),
                "logs" to logs.takeLast(30),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!resultSummary.isNullOrBlank()) {
                payload["resultSummary"] = resultSummary.take(15000)
            }
            docRef.update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeReports(userId: String): Flow<List<CorpReport>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/reports"
        emitAll(
            db.collection("users").document(uid).collection("reports")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CorpReport::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun createReport(
        title: String,
        category: ReportCategory,
        authorEmployee: String,
        modelUsed: String,
        summary: String,
        sources: List<String>
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/reports"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("reports").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to title.trim().ifEmpty { "Deliverable Report" }.take(200),
                "category" to category.name,
                "authorEmployee" to authorEmployee.take(100),
                "modelUsed" to modelUsed.take(100),
                "summary" to summary.trim().ifEmpty { "Empty report" }.take(20000),
                "sources" to sources.take(20),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeApprovals(userId: String): Flow<List<ApprovalRequest>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/approvals"
        emitAll(
            db.collection("users").document(uid).collection("approvals")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ApprovalRequest::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun createApproval(
        actionType: ApprovalActionType,
        recipient: String,
        payloadText: String
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/approvals"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("approvals").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "actionType" to actionType.name,
                "recipient" to recipient.trim().take(200),
                "payloadText" to payloadText.trim().ifEmpty { "Action" }.take(2000),
                "status" to ApprovalStatus.PENDING.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateApprovalStatus(
        approvalId: String,
        status: ApprovalStatus,
        recipient: String? = null,
        payloadText: String? = null
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauth"}/approvals/$approvalId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("approvals").document(approvalId)
            path = docRef.path
            val updates = mutableMapOf<String, Any>(
                "status" to status.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (recipient != null) updates["recipient"] = recipient.take(200)
            if (payloadText != null) updates["payloadText"] = payloadText.take(2000)
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
