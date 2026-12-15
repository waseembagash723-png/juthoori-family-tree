package com.example.core.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class TreeType {
    PATERNAL, MATERNAL, EXTENDED, CUSTOM;
    companion object {
        fun safe(raw: String?): TreeType = entries.firstOrNull { it.name == raw } ?: PATERNAL
    }
}

enum class MemberGender {
    MALE, FEMALE;
    companion object {
        fun safe(raw: String?): MemberGender = entries.firstOrNull { it.name == raw } ?: MALE
    }
}

enum class RelationshipType {
    PARENT_CHILD, SPOUSE, SIBLING;
    companion object {
        fun safe(raw: String?): RelationshipType = entries.firstOrNull { it.name == raw } ?: PARENT_CHILD
    }
}

enum class FamilyRole {
    OWNER, FAMILY_ADMIN, BRANCH_ADMIN, EDITOR, CONTRIBUTOR, VIEWER;
    companion object {
        fun safe(raw: String?): FamilyRole = entries.firstOrNull { it.name == raw } ?: VIEWER
    }
}

enum class MemoryCategory {
    HISTORICAL_PHOTO, FAMILY_STORY, VIDEO, AUDIO, DOCUMENT, IMPORTANT_EVENT;
    companion object {
        fun safe(raw: String?): MemoryCategory = entries.firstOrNull { it.name == raw } ?: FAMILY_STORY
    }
}

enum class MediaType {
    IMAGE, VIDEO, AUDIO, DOCUMENT, TEXT;
    companion object {
        fun safe(raw: String?): MediaType = entries.firstOrNull { it.name == raw } ?: TEXT
    }
}

enum class MemoryVisibility {
    FAMILY, ADMINS_ONLY, PRIVATE;
    companion object {
        fun safe(raw: String?): MemoryVisibility = entries.firstOrNull { it.name == raw } ?: FAMILY
    }
}

enum class EventType {
    BIRTHDAY, WEDDING, ANNIVERSARY, REUNION, MEMORIAL, OCCASION, CUSTOM;
    companion object {
        fun safe(raw: String?): EventType = entries.firstOrNull { it.name == raw } ?: CUSTOM
    }
}

enum class SubscriptionTier {
    FREE, PREMIUM, FAMILY;
    companion object {
        fun safe(raw: String?): SubscriptionTier = entries.firstOrNull { it.name == raw } ?: FREE
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val preferredLanguage: String = "ar",
    val themeMode: String = "system",
    val subscriptionTier: String = SubscriptionTier.FREE.name,
    val notificationsEnabled: Boolean = true,
    val eventRemindersEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("userId", userId)
        put("displayName", displayName.ifBlank { "Member" }.take(120))
        photoUrl?.take(150000)?.let { put("photoUrl", it) }
        put("preferredLanguage", if (preferredLanguage == "en") "en" else "ar")
        put("themeMode", themeMode.takeIf { it in listOf("system", "light", "dark") } ?: "system")
        put("subscriptionTier", SubscriptionTier.safe(subscriptionTier).name)
        put("notificationsEnabled", notificationsEnabled)
        put("eventRemindersEnabled", eventRemindersEnabled)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class PrivateUserInfo(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String? = null,
    val phone: String? = null,
    val country: String? = null,
    val privacyHideBirthDates: Boolean = false,
    val privacyHideLocations: Boolean = false,
    val privacyProtectChildren: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("userId", userId)
        email?.take(254)?.let { put("email", it) }
        phone?.take(40)?.let { put("phone", it) }
        country?.take(100)?.let { put("country", it) }
        put("privacyHideBirthDates", privacyHideBirthDates)
        put("privacyHideLocations", privacyHideLocations)
        put("privacyProtectChildren", privacyProtectChildren)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class FamilyTree(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val familyName: String = "",
    val treeTitle: String = "",
    val treeType: String = TreeType.PATERNAL.name,
    val description: String? = null,
    val motto: String? = null,
    val oldestAncestorName: String? = null,
    val privacyLevel: String = "PRIVATE",
    val memberUids: List<String> = emptyList(),
    val adminUids: List<String> = emptyList(),
    val editorUids: List<String> = emptyList(),
    val rolesMap: Map<String, String> = emptyMap(),
    val pendingInviteCode: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun roleFor(uid: String): FamilyRole = FamilyRole.safe(rolesMap[uid])
    fun canEdit(uid: String): Boolean = uid in editorUids || uid == ownerId
    fun isAdmin(uid: String): Boolean = uid in adminUids || uid == ownerId

    fun toCreateMap(): Map<String, Any> = buildMap {
        put("ownerId", ownerId)
        put("familyName", familyName.trim().take(120))
        put("treeTitle", treeTitle.trim().take(160))
        put("treeType", TreeType.safe(treeType).name)
        description?.takeIf { it.isNotBlank() }?.let { put("description", it.take(1000)) }
        motto?.takeIf { it.isNotBlank() }?.let { put("motto", it.take(240)) }
        oldestAncestorName?.takeIf { it.isNotBlank() }?.let { put("oldestAncestorName", it.take(160)) }
        put("privacyLevel", if (privacyLevel == "INVITED_ONLY") "INVITED_ONLY" else "PRIVATE")
        put("memberUids", memberUids.ifEmpty { listOf(ownerId) })
        put("adminUids", adminUids.ifEmpty { listOf(ownerId) })
        put("editorUids", editorUids.ifEmpty { listOf(ownerId) })
        put("rolesMap", rolesMap.ifEmpty { mapOf(ownerId to FamilyRole.OWNER.name) })
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class FamilyMember(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val editorUids: List<String> = emptyList(),
    val fullName: String = "",
    val fatherName: String? = null,
    val motherName: String? = null,
    val grandfatherName: String? = null,
    val gender: String = MemberGender.MALE.name,
    val birthDate: String? = null,
    val birthYear: Long? = null,
    val birthPlace: String? = null,
    val deathDate: String? = null,
    val deceased: Boolean = false,
    val maritalStatus: String? = null,
    val biography: String? = null,
    val branchId: String? = null,
    val branchName: String? = null,
    val photoUrl: String? = null,
    val childProtected: Boolean = false,
    val hideBirthDate: Boolean = false,
    val hideLocation: Boolean = false,
    val generationHint: Long = 0L,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun genderEnum(): MemberGender = MemberGender.safe(gender)

    fun toCreateMap(): Map<String, Any> = buildMap {
        put("familyId", familyId)
        put("ownerId", ownerId)
        put("memberUids", memberUids)
        put("editorUids", editorUids)
        put("fullName", fullName.trim().take(160))
        fatherName?.takeIf { it.isNotBlank() }?.let { put("fatherName", it.take(120)) }
        motherName?.takeIf { it.isNotBlank() }?.let { put("motherName", it.take(120)) }
        grandfatherName?.takeIf { it.isNotBlank() }?.let { put("grandfatherName", it.take(120)) }
        put("gender", MemberGender.safe(gender).name)
        birthDate?.takeIf { it.isNotBlank() }?.let { put("birthDate", it.take(40)) }
        birthYear?.takeIf { it in 0L..2200L }?.let { put("birthYear", it) }
        birthPlace?.takeIf { it.isNotBlank() }?.let { put("birthPlace", it.take(160)) }
        deathDate?.takeIf { it.isNotBlank() }?.let { put("deathDate", it.take(40)) }
        put("deceased", deceased)
        maritalStatus?.takeIf { it.isNotBlank() }?.let { put("maritalStatus", it.take(60)) }
        biography?.takeIf { it.isNotBlank() }?.let { put("biography", it.take(2500)) }
        branchId?.takeIf { it.isNotBlank() }?.let { put("branchId", it.take(128)) }
        branchName?.takeIf { it.isNotBlank() }?.let { put("branchName", it.take(120)) }
        photoUrl?.takeIf { it.isNotBlank() }?.let { put("photoUrl", it.take(150000)) }
        put("childProtected", childProtected)
        put("hideBirthDate", hideBirthDate)
        put("hideLocation", hideLocation)
        put("generationHint", generationHint.coerceIn(-20L, 30L))
        put("createdBy", createdBy)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class FamilyRelationship(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val editorUids: List<String> = emptyList(),
    val sourceMemberId: String = "", // For PARENT_CHILD: source is PARENT, target is CHILD
    val targetMemberId: String = "",
    val relationshipType: String = RelationshipType.PARENT_CHILD.name,
    val notes: String? = null,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun typeEnum(): RelationshipType = RelationshipType.safe(relationshipType)

    fun toCreateMap(): Map<String, Any> = buildMap {
        put("familyId", familyId)
        put("ownerId", ownerId)
        put("memberUids", memberUids)
        put("editorUids", editorUids)
        put("sourceMemberId", sourceMemberId)
        put("targetMemberId", targetMemberId)
        put("relationshipType", RelationshipType.safe(relationshipType).name)
        notes?.takeIf { it.isNotBlank() }?.let { put("notes", it.take(300)) }
        put("createdBy", createdBy)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class FamilyBranch(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val editorUids: List<String> = emptyList(),
    val branchName: String = "",
    val rootMemberId: String? = null,
    val description: String? = null,
    val colorHex: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("familyId", familyId)
        put("ownerId", ownerId)
        put("memberUids", memberUids)
        put("editorUids", editorUids)
        put("branchName", branchName.trim().take(120))
        rootMemberId?.takeIf { it.isNotBlank() }?.let { put("rootMemberId", it) }
        description?.takeIf { it.isNotBlank() }?.let { put("description", it.take(600)) }
        colorHex?.takeIf { it.isNotBlank() }?.let { put("colorHex", it.take(16)) }
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class FamilyMemory(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val editorUids: List<String> = emptyList(),
    val title: String = "",
    val description: String? = null,
    val category: String = MemoryCategory.FAMILY_STORY.name,
    val mediaData: String? = null,
    val mediaType: String = MediaType.TEXT.name,
    val location: String? = null,
    val memoryDate: String? = null,
    val visibility: String = MemoryVisibility.FAMILY.name,
    val relatedMemberIds: List<String> = emptyList(),
    val createdBy: String = "",
    val createdByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun categoryEnum(): MemoryCategory = MemoryCategory.safe(category)
    fun mediaTypeEnum(): MediaType = MediaType.safe(mediaType)
    fun visibilityEnum(): MemoryVisibility = MemoryVisibility.safe(visibility)

    fun toCreateMap(): Map<String, Any> = buildMap {
        put("familyId", familyId)
        put("ownerId", ownerId)
        put("memberUids", memberUids)
        put("editorUids", editorUids)
        put("title", title.trim().take(180))
        description?.takeIf { it.isNotBlank() }?.let { put("description", it.take(3000)) }
        put("category", MemoryCategory.safe(category).name)
        mediaData?.takeIf { it.isNotBlank() }?.let { put("mediaData", it.take(200000)) }
        put("mediaType", MediaType.safe(mediaType).name)
        location?.takeIf { it.isNotBlank() }?.let { put("location", it.take(160)) }
        memoryDate?.takeIf { it.isNotBlank() }?.let { put("memoryDate", it.take(40)) }
        put("visibility", MemoryVisibility.safe(visibility).name)
        put("relatedMemberIds", relatedMemberIds.take(25))
        put("createdBy", createdBy)
        put("createdByName", createdByName.ifBlank { "Family Member" }.take(120))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class FamilyEvent(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val editorUids: List<String> = emptyList(),
    val title: String = "",
    val eventType: String = EventType.OCCASION.name,
    val eventDate: String = "",
    val eventTime: String? = null,
    val location: String? = null,
    val description: String? = null,
    val relatedMemberIds: List<String> = emptyList(),
    val reminderEnabled: Boolean = true,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun eventTypeEnum(): EventType = EventType.safe(eventType)

    fun toCreateMap(): Map<String, Any> = buildMap {
        put("familyId", familyId)
        put("ownerId", ownerId)
        put("memberUids", memberUids)
        put("editorUids", editorUids)
        put("title", title.trim().take(160))
        put("eventType", EventType.safe(eventType).name)
        put("eventDate", eventDate.trim().take(40))
        eventTime?.takeIf { it.isNotBlank() }?.let { put("eventTime", it.take(24)) }
        location?.takeIf { it.isNotBlank() }?.let { put("location", it.take(160)) }
        description?.takeIf { it.isNotBlank() }?.let { put("description", it.take(1500)) }
        put("relatedMemberIds", relatedMemberIds.take(25))
        put("reminderEnabled", reminderEnabled)
        put("createdBy", createdBy)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class FamilyInvitation(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val familyName: String = "",
    val ownerId: String = "",
    val inviterId: String = "",
    val inviterName: String = "",
    val invitationCode: String = "",
    val assignedRole: String = FamilyRole.VIEWER.name,
    val status: String = "PENDING",
    val expiresAtMillis: Long = 0L,
    val acceptedByUid: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean = expiresAtMillis in 1..nowMillis

    fun toCreateMap(): Map<String, Any> = buildMap {
        put("familyId", familyId)
        put("familyName", familyName.take(120))
        put("ownerId", ownerId)
        put("inviterId", inviterId)
        put("inviterName", inviterName.ifBlank { "Admin" }.take(120))
        put("invitationCode", invitationCode)
        put("assignedRole", assignedRole)
        put("status", "PENDING")
        put("expiresAtMillis", expiresAtMillis)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class PendingApproval(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val adminUids: List<String> = emptyList(),
    val submittedBy: String = "",
    val submittedByName: String = "",
    val actionType: String = "ADD_MEMBER",
    val targetSummary: String = "",
    val targetName: String? = null,
    val targetGender: String? = null,
    val status: String = "PENDING",
    val reviewedBy: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("familyId", familyId)
        put("ownerId", ownerId)
        put("memberUids", memberUids)
        put("adminUids", adminUids)
        put("submittedBy", submittedBy)
        put("submittedByName", submittedByName.ifBlank { "Member" }.take(120))
        put("actionType", actionType)
        put("targetSummary", targetSummary.take(400))
        targetName?.takeIf { it.isNotBlank() }?.let { put("targetName", it.take(160)) }
        targetGender?.takeIf { it.isNotBlank() }?.let { put("targetGender", it.take(16)) }
        put("status", "PENDING")
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class ActivityLogEntry(
    @DocumentId val id: String = "",
    val familyId: String = "",
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val actorId: String = "",
    val actorName: String = "",
    val action: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "familyId" to familyId,
        "ownerId" to ownerId,
        "memberUids" to memberUids,
        "actorId" to actorId,
        "actorName" to actorName.ifBlank { "User" }.take(120),
        "action" to action.take(80),
        "details" to details.take(400),
        "createdAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val familyId: String? = null,
    val title: String = "",
    val body: String = "",
    val category: String = "GENERAL",
    val readFlag: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("userId", userId)
        familyId?.takeIf { it.isNotBlank() }?.let { put("familyId", it) }
        put("title", title.take(160))
        put("body", body.take(500))
        put("category", category.take(40))
        put("readFlag", readFlag)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class SupportRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userEmail: String? = null,
    val subject: String = "",
    val message: String = "",
    val status: String = "OPEN",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("userId", userId)
        userEmail?.takeIf { it.isNotBlank() }?.let { put("userEmail", it.take(254)) }
        put("subject", subject.take(160))
        put("message", message.take(2000))
        put("status", "OPEN")
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
