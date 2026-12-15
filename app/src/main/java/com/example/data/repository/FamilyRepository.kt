package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.model.*
import com.example.core.util.OperationType
import com.example.core.util.handleFirestoreError
import com.example.data.local.CachedFamilyEntity
import com.example.data.local.CachedMemberEntity
import com.example.data.local.JuthooriDatabase
import com.example.data.local.PendingSyncOpEntity
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class FamilyRepository(
    private val db: FirebaseFirestore,
    private val localDb: JuthooriDatabase? = null,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        localDb = JuthooriDatabase.getInstance(context.applicationContext)
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun currentUserName(): String =
        auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
            ?: auth.currentUser?.email?.substringBefore("@")
            ?: "Family Member"

    private fun <T> Flow<T>.guardFirestoreErrors(uid: String, op: OperationType, path: String): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val toLog = firestoreError ?: (error as? Exception)
            if (toLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(toLog, op, path)
            }
            throw error
        }

    // --- Real-time Observers (All queries align 1:1 with firestore.rules) ---

    fun observeFamilies(uid: String): Flow<List<FamilyTree>> =
        db.collection("families")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                val list = snap.toObjects(FamilyTree::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                localDb?.cacheDao()?.upsertFamilies(
                    list.map {
                        CachedFamilyEntity(
                            id = it.id,
                            ownerId = it.ownerId,
                            familyName = it.familyName,
                            treeTitle = it.treeTitle,
                            treeType = it.treeType,
                            oldestAncestorName = it.oldestAncestorName,
                            memberCount = it.memberUids.size,
                            lastSyncedMillis = System.currentTimeMillis()
                        )
                    }
                )
                list
            }
            .guardFirestoreErrors(uid, OperationType.LIST, "families")

    fun observeMembers(familyId: String, uid: String): Flow<List<FamilyMember>> =
        db.collection("families").document(familyId).collection("members")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                val list = snap.toObjects(FamilyMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                localDb?.cacheDao()?.let { dao ->
                    dao.clearMembersForFamily(familyId)
                    dao.upsertMembers(
                        list.map {
                            CachedMemberEntity(
                                id = it.id,
                                familyId = it.familyId,
                                fullName = it.fullName,
                                gender = it.gender,
                                birthYear = it.birthYear,
                                birthPlace = it.birthPlace,
                                branchName = it.branchName,
                                deceased = it.deceased,
                                generationHint = it.generationHint
                            )
                        }
                    )
                }
                list
            }
            .guardFirestoreErrors(uid, OperationType.LIST, "families/$familyId/members")

    fun observeRelationships(familyId: String, uid: String): Flow<List<FamilyRelationship>> =
        db.collection("families").document(familyId).collection("relationships")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { it.toObjects(FamilyRelationship::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .guardFirestoreErrors(uid, OperationType.LIST, "families/$familyId/relationships")

    fun observeBranches(familyId: String, uid: String): Flow<List<FamilyBranch>> =
        db.collection("families").document(familyId).collection("branches")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { it.toObjects(FamilyBranch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .guardFirestoreErrors(uid, OperationType.LIST, "families/$familyId/branches")

    fun observeMemories(familyId: String, uid: String): Flow<List<FamilyMemory>> =
        db.collection("families").document(familyId).collection("memories")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { it.toObjects(FamilyMemory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .guardFirestoreErrors(uid, OperationType.LIST, "families/$familyId/memories")

    fun observeEvents(familyId: String, uid: String): Flow<List<FamilyEvent>> =
        db.collection("families").document(familyId).collection("events")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { it.toObjects(FamilyEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .guardFirestoreErrors(uid, OperationType.LIST, "families/$familyId/events")

    fun observeApprovals(familyId: String, uid: String): Flow<List<PendingApproval>> =
        db.collection("families").document(familyId).collection("approvals")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { it.toObjects(PendingApproval::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .guardFirestoreErrors(uid, OperationType.LIST, "families/$familyId/approvals")

    fun observeActivityLogs(familyId: String, uid: String): Flow<List<ActivityLogEntry>> =
        db.collection("families").document(familyId).collection("activity_logs")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { it.toObjects(ActivityLogEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .guardFirestoreErrors(uid, OperationType.LIST, "families/$familyId/activity_logs")

    fun observeInvitationsOwnedByUser(uid: String): Flow<List<FamilyInvitation>> =
        db.collection("invitations")
            .whereEqualTo("ownerId", uid)
            .snapshots()
            .map { it.toObjects(FamilyInvitation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .guardFirestoreErrors(uid, OperationType.LIST, "invitations")

    fun observeNotifications(uid: String): Flow<List<AppNotification>> =
        db.collection("notifications")
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { it.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .guardFirestoreErrors(uid, OperationType.LIST, "notifications")

    fun observeSupportRequests(uid: String): Flow<List<SupportRequest>> =
        db.collection("support_requests")
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { it.toObjects(SupportRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .guardFirestoreErrors(uid, OperationType.LIST, "support_requests")

    fun observeCachedFamilies() = localDb?.cacheDao()?.observeCachedFamilies() ?: flow { emit(emptyList()) }
    fun observePendingOps() = localDb?.cacheDao()?.observePendingOps() ?: flow { emit(emptyList()) }

    // --- Family Tree Creation with Root Ancestor ---

    suspend fun createFamilyTree(
        familyName: String,
        treeTitle: String,
        treeType: TreeType,
        oldestAncestorName: String,
        ancestorGender: MemberGender,
        ancestorBirthYear: Long?,
        ancestorBirthPlace: String?,
        ancestorDeathDate: String?,
        ancestorDeceased: Boolean,
        ancestorPhotoUrl: String?,
        description: String?,
        motto: String?
    ): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val familyRef = db.collection("families").document()
        val familyId = familyRef.id
        return try {
            require(familyName.isNotBlank()) { "Family name is required" }
            require(treeTitle.isNotBlank()) { "Tree title is required" }
            require(oldestAncestorName.isNotBlank()) { "Oldest ancestor name is required" }

            val tree = FamilyTree(
                ownerId = uid,
                familyName = familyName.trim(),
                treeTitle = treeTitle.trim(),
                treeType = treeType.name,
                description = description?.trim(),
                motto = motto?.trim(),
                oldestAncestorName = oldestAncestorName.trim(),
                privacyLevel = "PRIVATE",
                memberUids = listOf(uid),
                adminUids = listOf(uid),
                editorUids = listOf(uid),
                rolesMap = mapOf(uid to FamilyRole.OWNER.name)
            )
            familyRef.set(tree.toCreateMap()).await()

            val rootMember = FamilyMember(
                familyId = familyId,
                ownerId = uid,
                memberUids = listOf(uid),
                editorUids = listOf(uid),
                fullName = oldestAncestorName.trim(),
                gender = ancestorGender.name,
                birthYear = ancestorBirthYear,
                birthPlace = ancestorBirthPlace?.trim(),
                deathDate = ancestorDeathDate?.trim(),
                deceased = ancestorDeceased,
                photoUrl = ancestorPhotoUrl,
                biography = description?.trim(),
                branchName = familyName.trim(),
                generationHint = 0L,
                createdBy = uid
            )
            familyRef.collection("members").document().set(rootMember.toCreateMap()).await()

            logActivity(
                familyId = familyId,
                ownerId = uid,
                memberUids = listOf(uid),
                action = "CREATE_TREE",
                details = "${tree.treeTitle} (${rootMember.fullName})"
            )

            createNotification(
                familyId = familyId,
                title = tree.treeTitle,
                body = "${oldestAncestorName.trim()} — Root ancestor created",
                category = "TREE"
            )

            Result.success(familyId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            localDb?.cacheDao()?.insertPendingOp(
                PendingSyncOpEntity(familyId = familyId, opType = "CREATE_TREE", summary = familyName, createdAtMillis = System.currentTimeMillis())
            )
            handleFirestoreError(e, OperationType.CREATE, familyRef.path)
            Result.failure(e)
        }
    }

    // --- Member & Relationship Operations ---

    suspend fun addMember(
        family: FamilyTree,
        member: FamilyMember,
        connectToMemberId: String? = null,
        relationFromNewToExisting: String? = null // "PARENT", "CHILD", "SPOUSE", "SIBLING"
    ): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val memberRef = db.collection("families").document(family.id).collection("members").document()
        return try {
            require(member.fullName.isNotBlank()) { "Member full name is required" }

            // If user is Contributor (not Editor), route through Approval Queue!
            if (!family.canEdit(uid)) {
                val approvalRef = db.collection("families").document(family.id).collection("approvals").document()
                val approval = PendingApproval(
                    familyId = family.id,
                    ownerId = family.ownerId,
                    memberUids = family.memberUids,
                    adminUids = family.adminUids,
                    submittedBy = uid,
                    submittedByName = currentUserName(),
                    actionType = "ADD_MEMBER",
                    targetSummary = member.fullName.trim(),
                    targetName = member.fullName.trim(),
                    targetGender = member.gender
                )
                approvalRef.set(approval.toCreateMap()).await()
                return Result.success(approvalRef.id)
            }

            val normalized = member.copy(
                familyId = family.id,
                ownerId = family.ownerId,
                memberUids = family.memberUids,
                editorUids = family.editorUids,
                createdBy = uid
            )
            memberRef.set(normalized.toCreateMap()).await()

            if (!connectToMemberId.isNullOrBlank() && !relationFromNewToExisting.isNullOrBlank()) {
                val rel = when (relationFromNewToExisting) {
                    "PARENT" -> FamilyRelationship(
                        familyId = family.id,
                        ownerId = family.ownerId,
                        memberUids = family.memberUids,
                        editorUids = family.editorUids,
                        sourceMemberId = memberRef.id,
                        targetMemberId = connectToMemberId,
                        relationshipType = RelationshipType.PARENT_CHILD.name,
                        createdBy = uid
                    )
                    "CHILD" -> FamilyRelationship(
                        familyId = family.id,
                        ownerId = family.ownerId,
                        memberUids = family.memberUids,
                        editorUids = family.editorUids,
                        sourceMemberId = connectToMemberId,
                        targetMemberId = memberRef.id,
                        relationshipType = RelationshipType.PARENT_CHILD.name,
                        createdBy = uid
                    )
                    "SPOUSE" -> FamilyRelationship(
                        familyId = family.id,
                        ownerId = family.ownerId,
                        memberUids = family.memberUids,
                        editorUids = family.editorUids,
                        sourceMemberId = connectToMemberId,
                        targetMemberId = memberRef.id,
                        relationshipType = RelationshipType.SPOUSE.name,
                        createdBy = uid
                    )
                    "SIBLING" -> FamilyRelationship(
                        familyId = family.id,
                        ownerId = family.ownerId,
                        memberUids = family.memberUids,
                        editorUids = family.editorUids,
                        sourceMemberId = connectToMemberId,
                        targetMemberId = memberRef.id,
                        relationshipType = RelationshipType.SIBLING.name,
                        createdBy = uid
                    )
                    else -> null
                }
                if (rel != null) {
                    db.collection("families").document(family.id)
                        .collection("relationships").document()
                        .set(rel.toCreateMap())
                        .await()
                }
            }

            logActivity(family.id, family.ownerId, family.memberUids, "ADD_MEMBER", member.fullName.trim())
            Result.success(memberRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            localDb?.cacheDao()?.insertPendingOp(
                PendingSyncOpEntity(familyId = family.id, opType = "ADD_MEMBER", summary = member.fullName, createdAtMillis = System.currentTimeMillis())
            )
            handleFirestoreError(e, OperationType.CREATE, memberRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateMember(family: FamilyTree, member: FamilyMember): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val docRef = db.collection("families").document(family.id).collection("members").document(member.id)
        return try {
            require(member.id.isNotBlank()) { "Member ID required" }
            require(member.fullName.isNotBlank()) { "Full name required" }

            val updates = buildMap<String, Any> {
                put("fullName", member.fullName.trim().take(160))
                member.fatherName?.trim()?.takeIf { it.isNotEmpty() }?.let { put("fatherName", it.take(120)) }
                member.motherName?.trim()?.takeIf { it.isNotEmpty() }?.let { put("motherName", it.take(120)) }
                member.grandfatherName?.trim()?.takeIf { it.isNotEmpty() }?.let { put("grandfatherName", it.take(120)) }
                put("gender", MemberGender.safe(member.gender).name)
                member.birthDate?.trim()?.takeIf { it.isNotEmpty() }?.let { put("birthDate", it.take(40)) }
                member.birthYear?.takeIf { it in 0L..2200L }?.let { put("birthYear", it) }
                member.birthPlace?.trim()?.takeIf { it.isNotEmpty() }?.let { put("birthPlace", it.take(160)) }
                member.deathDate?.trim()?.takeIf { it.isNotEmpty() }?.let { put("deathDate", it.take(40)) }
                put("deceased", member.deceased)
                member.maritalStatus?.trim()?.takeIf { it.isNotEmpty() }?.let { put("maritalStatus", it.take(60)) }
                member.biography?.trim()?.takeIf { it.isNotEmpty() }?.let { put("biography", it.take(2500)) }
                member.branchName?.trim()?.takeIf { it.isNotEmpty() }?.let { put("branchName", it.take(120)) }
                member.photoUrl?.takeIf { it.isNotBlank() }?.let { put("photoUrl", it.take(150000)) }
                put("childProtected", member.childProtected)
                put("hideBirthDate", member.hideBirthDate)
                put("hideLocation", member.hideLocation)
                put("generationHint", member.generationHint.coerceIn(-20L, 30L))
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(updates).await()
            logActivity(family.id, family.ownerId, family.memberUids, "UPDATE_MEMBER", member.fullName.trim())
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteMemberSafely(
        family: FamilyTree,
        member: FamilyMember,
        relationships: List<FamilyRelationship>
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val memberRef = db.collection("families").document(family.id).collection("members").document(member.id)
        return try {
            require(family.canEdit(uid)) { "Editor permission required" }
            // Remove only relationship links referencing the deleted member; never delete other family members
            val linkedRels = relationships.filter {
                it.sourceMemberId == member.id || it.targetMemberId == member.id
            }
            for (rel in linkedRels) {
                db.collection("families").document(family.id)
                    .collection("relationships").document(rel.id).delete().await()
            }
            memberRef.delete().await()
            logActivity(family.id, family.ownerId, family.memberUids, "DELETE_MEMBER", member.fullName)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, memberRef.path)
            Result.failure(e)
        }
    }

    suspend fun addRelationship(
        family: FamilyTree,
        sourceMemberId: String,
        targetMemberId: String,
        type: RelationshipType
    ): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val relRef = db.collection("families").document(family.id).collection("relationships").document()
        return try {
            require(sourceMemberId != targetMemberId) { "Cannot link a member to themselves" }
            val rel = FamilyRelationship(
                familyId = family.id,
                ownerId = family.ownerId,
                memberUids = family.memberUids,
                editorUids = family.editorUids,
                sourceMemberId = sourceMemberId,
                targetMemberId = targetMemberId,
                relationshipType = type.name,
                createdBy = uid
            )
            relRef.set(rel.toCreateMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, relRef.path)
            Result.failure(e)
        }
    }

    // --- Branches ---

    suspend fun addBranch(family: FamilyTree, branchName: String, description: String?): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val ref = db.collection("families").document(family.id).collection("branches").document()
        return try {
            require(branchName.isNotBlank()) { "Branch name required" }
            val branch = FamilyBranch(
                familyId = family.id,
                ownerId = family.ownerId,
                memberUids = family.memberUids,
                editorUids = family.editorUids,
                branchName = branchName.trim(),
                description = description?.trim()
            )
            ref.set(branch.toCreateMap()).await()
            logActivity(family.id, family.ownerId, family.memberUids, "ADD_BRANCH", branchName.trim())
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    // --- Memories ---

    suspend fun addMemory(family: FamilyTree, memory: FamilyMemory): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val ref = db.collection("families").document(family.id).collection("memories").document()
        return try {
            require(memory.title.isNotBlank()) { "Memory title required" }
            val normalized = memory.copy(
                familyId = family.id,
                ownerId = family.ownerId,
                memberUids = family.memberUids,
                editorUids = family.editorUids,
                createdBy = uid,
                createdByName = currentUserName()
            )
            ref.set(normalized.toCreateMap()).await()
            logActivity(family.id, family.ownerId, family.memberUids, "ADD_MEMORY", memory.title.trim())
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    // --- Events ---

    suspend fun addEvent(family: FamilyTree, event: FamilyEvent): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val ref = db.collection("families").document(family.id).collection("events").document()
        return try {
            require(event.title.isNotBlank()) { "Event title required" }
            require(event.eventDate.isNotBlank()) { "Event date required" }
            val normalized = event.copy(
                familyId = family.id,
                ownerId = family.ownerId,
                memberUids = family.memberUids,
                editorUids = family.editorUids,
                createdBy = uid
            )
            ref.set(normalized.toCreateMap()).await()
            logActivity(family.id, family.ownerId, family.memberUids, "ADD_EVENT", event.title.trim())
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    // --- Invitations & Permissions ---

    suspend fun createInvitation(
        family: FamilyTree,
        assignedRole: FamilyRole,
        expiresInDays: Int = 7
    ): Result<FamilyInvitation> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val safeRole = if (assignedRole == FamilyRole.OWNER) FamilyRole.FAMILY_ADMIN else assignedRole
        val code = "JTH_${UUID.randomUUID().toString().replace("-", "").take(8).uppercase()}"
        val ref = db.collection("invitations").document(code)
        return try {
            val inv = FamilyInvitation(
                familyId = family.id,
                familyName = family.familyName,
                ownerId = family.ownerId,
                inviterId = uid,
                inviterName = currentUserName(),
                invitationCode = code,
                assignedRole = safeRole.name,
                status = "PENDING",
                expiresAtMillis = System.currentTimeMillis() + expiresInDays * 86_400_000L
            )
            ref.set(inv.toCreateMap()).await()
            logActivity(family.id, family.ownerId, family.memberUids, "CREATE_INVITE", "$code (${safeRole.name})")
            Result.success(inv.copy(id = code))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun revokeInvitation(code: String): Result<Unit> {
        val ref = db.collection("invitations").document(code)
        return try {
            requireUserId()
            ref.update(
                mapOf(
                    "status" to "REVOKED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun acceptInvitation(rawCode: String): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val code = rawCode.trim().uppercase()
        if (code.isBlank()) return Result.failure(IllegalArgumentException("Empty code"))
        val invRef = db.collection("invitations").document(code)
        return try {
            val snap = invRef.get().await()
            if (!snap.exists()) return Result.failure(IllegalStateException("Invitation not found"))
            val inv = snap.toObject(FamilyInvitation::class.java)
                ?: return Result.failure(IllegalStateException("Invalid invitation"))
            if (inv.status != "PENDING") return Result.failure(IllegalStateException("Invitation is ${inv.status}"))
            if (inv.isExpired()) return Result.failure(IllegalStateException("Invitation expired"))

            invRef.update(
                mapOf(
                    "status" to "ACCEPTED",
                    "acceptedByUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val famRef = db.collection("families").document(inv.familyId)
            val famSnap = famRef.get().await()
            val role = FamilyRole.safe(inv.assignedRole)

            val updates = buildMap<String, Any> {
                put("memberUids", FieldValue.arrayUnion(uid))
                if (role in listOf(FamilyRole.FAMILY_ADMIN, FamilyRole.BRANCH_ADMIN)) {
                    put("adminUids", FieldValue.arrayUnion(uid))
                    put("editorUids", FieldValue.arrayUnion(uid))
                } else if (role == FamilyRole.EDITOR) {
                    put("editorUids", FieldValue.arrayUnion(uid))
                }
                put("rolesMap.$uid", role.name)
                put("pendingInviteCode", code)
                put("updatedAt", FieldValue.serverTimestamp())
            }
            if (!famSnap.exists()) {
                return Result.failure(IllegalStateException("Family tree no longer exists"))
            }
            famRef.update(updates).await()

            createNotification(
                familyId = inv.familyId,
                title = inv.familyName,
                body = "Joined family tree with role ${role.name}",
                category = "INVITATION"
            )
            Result.success(inv.familyId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, invRef.path)
            Result.failure(e)
        }
    }

    suspend fun reviewApproval(family: FamilyTree, approval: PendingApproval, approve: Boolean): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val ref = db.collection("families").document(family.id).collection("approvals").document(approval.id)
        return try {
            ref.update(
                mapOf(
                    "status" to if (approve) "APPROVED" else "REJECTED",
                    "reviewedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (approve && approval.actionType == "ADD_MEMBER" && !approval.targetName.isNullOrBlank()) {
                val member = FamilyMember(
                    familyId = family.id,
                    ownerId = family.ownerId,
                    memberUids = family.memberUids,
                    editorUids = family.editorUids,
                    fullName = approval.targetName,
                    gender = approval.targetGender ?: MemberGender.MALE.name,
                    createdBy = uid
                )
                db.collection("families").document(family.id).collection("members").document()
                    .set(member.toCreateMap()).await()
            }
            logActivity(
                family.id,
                family.ownerId,
                family.memberUids,
                if (approve) "APPROVE_SUBMISSION" else "REJECT_SUBMISSION",
                approval.targetSummary
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun updateMemberRole(family: FamilyTree, targetUid: String, newRole: FamilyRole): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val famRef = db.collection("families").document(family.id)
        return try {
            require(family.isAdmin(uid)) { "Admin permissions required" }
            val newRoles = family.rolesMap.toMutableMap().apply { put(targetUid, newRole.name) }
            val newAdmins = family.adminUids.toMutableSet().apply {
                if (newRole in listOf(FamilyRole.OWNER, FamilyRole.FAMILY_ADMIN, FamilyRole.BRANCH_ADMIN)) add(targetUid)
                else if (targetUid != family.ownerId) remove(targetUid)
            }.toList()
            val newEditors = family.editorUids.toMutableSet().apply {
                if (newRole in listOf(FamilyRole.OWNER, FamilyRole.FAMILY_ADMIN, FamilyRole.BRANCH_ADMIN, FamilyRole.EDITOR)) add(targetUid)
                else if (targetUid != family.ownerId) remove(targetUid)
            }.toList()

            famRef.update(
                mapOf(
                    "rolesMap" to newRoles,
                    "adminUids" to newAdmins,
                    "editorUids" to newEditors,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logActivity(family.id, family.ownerId, family.memberUids, "UPDATE_ROLE", "$targetUid -> ${newRole.name}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, famRef.path)
            Result.failure(e)
        }
    }

    // --- Notifications & Support ---

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        val ref = db.collection("notifications").document(notificationId)
        return try {
            requireUserId()
            ref.update(
                mapOf(
                    "readFlag" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            Result.failure(e)
        }
    }

    suspend fun submitSupportRequest(subject: String, message: String): Result<Unit> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        val ref = db.collection("support_requests").document()
        return try {
            require(subject.isNotBlank() && message.isNotBlank()) { "Subject and message required" }
            val req = SupportRequest(
                userId = uid,
                userEmail = auth.currentUser?.email,
                subject = subject.trim(),
                message = message.trim()
            )
            ref.set(req.toCreateMap()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            Result.failure(e)
        }
    }

    private suspend fun createNotification(familyId: String?, title: String, body: String, category: String) {
        val uid = auth.currentUser?.uid ?: return
        try {
            val n = AppNotification(
                userId = uid,
                familyId = familyId,
                title = title,
                body = body,
                category = category,
                readFlag = false
            )
            db.collection("notifications").document().set(n.toCreateMap()).await()
        } catch (_: Exception) {
        }
    }

    private suspend fun logActivity(
        familyId: String,
        ownerId: String,
        memberUids: List<String>,
        action: String,
        details: String
    ) {
        val uid = auth.currentUser?.uid ?: return
        try {
            val log = ActivityLogEntry(
                familyId = familyId,
                ownerId = ownerId,
                memberUids = memberUids,
                actorId = uid,
                actorName = currentUserName(),
                action = action,
                details = details
            )
            db.collection("families").document(familyId).collection("activity_logs").document()
                .set(log.toCreateMap()).await()
        } catch (_: Exception) {
        }
    }

    // --- Backup & Restore (JSON Export / Import) ---

    fun buildBackupJson(
        family: FamilyTree,
        members: List<FamilyMember>,
        relationships: List<FamilyRelationship>,
        memories: List<FamilyMemory>,
        events: List<FamilyEvent>
    ): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("exportedAtMillis", System.currentTimeMillis())
        root.put("familyName", family.familyName)
        root.put("treeTitle", family.treeTitle)
        root.put("treeType", family.treeType)
        root.put("oldestAncestorName", family.oldestAncestorName ?: "")
        root.put("description", family.description ?: "")
        root.put("motto", family.motto ?: "")

        val membersArr = JSONArray()
        for (m in members) {
            membersArr.put(JSONObject().apply {
                put("id", m.id)
                put("fullName", m.fullName)
                put("fatherName", m.fatherName ?: "")
                put("motherName", m.motherName ?: "")
                put("grandfatherName", m.grandfatherName ?: "")
                put("gender", m.gender)
                put("birthDate", m.birthDate ?: "")
                put("birthYear", m.birthYear ?: -1)
                put("birthPlace", m.birthPlace ?: "")
                put("deathDate", m.deathDate ?: "")
                put("deceased", m.deceased)
                put("biography", m.biography ?: "")
                put("branchName", m.branchName ?: "")
                put("generationHint", m.generationHint)
            })
        }
        root.put("members", membersArr)

        val relsArr = JSONArray()
        for (r in relationships) {
            relsArr.put(JSONObject().apply {
                put("sourceMemberId", r.sourceMemberId)
                put("targetMemberId", r.targetMemberId)
                put("relationshipType", r.relationshipType)
            })
        }
        root.put("relationships", relsArr)

        val memArr = JSONArray()
        for (mem in memories) {
            memArr.put(JSONObject().apply {
                put("title", mem.title)
                put("description", mem.description ?: "")
                put("category", mem.category)
                put("memoryDate", mem.memoryDate ?: "")
            })
        }
        root.put("memories", memArr)

        val evArr = JSONArray()
        for (ev in events) {
            evArr.put(JSONObject().apply {
                put("title", ev.title)
                put("eventType", ev.eventType)
                put("eventDate", ev.eventDate)
                put("location", ev.location ?: "")
            })
        }
        root.put("events", evArr)

        return root.toString(2)
    }

    suspend fun restoreBackupJson(jsonString: String): Result<String> {
        val uid = try { requireUserId() } catch (e: Exception) { return Result.failure(e) }
        return try {
            val root = JSONObject(jsonString)
            val familyName = root.optString("familyName").ifBlank { "Restored Family" }
            val treeTitle = root.optString("treeTitle").ifBlank { familyName }
            val treeType = TreeType.safe(root.optString("treeType"))
            val oldest = root.optString("oldestAncestorName").ifBlank { familyName }

            val famRef = db.collection("families").document()
            val familyId = famRef.id
            val tree = FamilyTree(
                ownerId = uid,
                familyName = familyName,
                treeTitle = treeTitle,
                treeType = treeType.name,
                description = root.optString("description").takeIf { it.isNotBlank() },
                motto = root.optString("motto").takeIf { it.isNotBlank() },
                oldestAncestorName = oldest,
                memberUids = listOf(uid),
                adminUids = listOf(uid),
                editorUids = listOf(uid),
                rolesMap = mapOf(uid to FamilyRole.OWNER.name)
            )
            famRef.set(tree.toCreateMap()).await()

            val oldToNewId = mutableMapOf<String, String>()
            val membersArr = root.optJSONArray("members") ?: JSONArray()
            for (i in 0 until membersArr.length()) {
                val obj = membersArr.getJSONObject(i)
                val oldId = obj.optString("id")
                val mRef = famRef.collection("members").document()
                if (oldId.isNotBlank()) oldToNewId[oldId] = mRef.id
                val by = obj.optLong("birthYear", -1L)
                val member = FamilyMember(
                    familyId = familyId,
                    ownerId = uid,
                    memberUids = listOf(uid),
                    editorUids = listOf(uid),
                    fullName = obj.optString("fullName").ifBlank { "Member ${i + 1}" },
                    fatherName = obj.optString("fatherName").takeIf { it.isNotBlank() },
                    motherName = obj.optString("motherName").takeIf { it.isNotBlank() },
                    grandfatherName = obj.optString("grandfatherName").takeIf { it.isNotBlank() },
                    gender = MemberGender.safe(obj.optString("gender")).name,
                    birthDate = obj.optString("birthDate").takeIf { it.isNotBlank() },
                    birthYear = by.takeIf { it in 0L..2200L },
                    birthPlace = obj.optString("birthPlace").takeIf { it.isNotBlank() },
                    deathDate = obj.optString("deathDate").takeIf { it.isNotBlank() },
                    deceased = obj.optBoolean("deceased", false),
                    biography = obj.optString("biography").takeIf { it.isNotBlank() },
                    branchName = obj.optString("branchName").takeIf { it.isNotBlank() },
                    generationHint = obj.optLong("generationHint", 0L),
                    createdBy = uid
                )
                mRef.set(member.toCreateMap()).await()
            }

            val relsArr = root.optJSONArray("relationships") ?: JSONArray()
            for (i in 0 until relsArr.length()) {
                val obj = relsArr.getJSONObject(i)
                val newSrc = oldToNewId[obj.optString("sourceMemberId")] ?: continue
                val newTgt = oldToNewId[obj.optString("targetMemberId")] ?: continue
                if (newSrc == newTgt) continue
                val rel = FamilyRelationship(
                    familyId = familyId,
                    ownerId = uid,
                    memberUids = listOf(uid),
                    editorUids = listOf(uid),
                    sourceMemberId = newSrc,
                    targetMemberId = newTgt,
                    relationshipType = RelationshipType.safe(obj.optString("relationshipType")).name,
                    createdBy = uid
                )
                famRef.collection("relationships").document().set(rel.toCreateMap()).await()
            }
            Result.success(familyId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "families")
            Result.failure(e)
        }
    }
}
