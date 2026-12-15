package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.engine.RelationshipEngine
import com.example.core.engine.RelationshipResult
import com.example.core.model.*
import com.example.core.util.ConnectivityObserver
import com.example.core.util.PreferencesManager
import com.example.data.local.PendingSyncOpEntity
import com.example.data.repository.AuthRepository
import com.example.data.repository.FamilyRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class JuthooriViewModel(
    private val currentUserId: String,
    private val authRepository: AuthRepository,
    private val familyRepository: FamilyRepository,
    private val preferencesManager: PreferencesManager,
    connectivityObserver: ConnectivityObserver
) : ViewModel() {

    val isOnline: StateFlow<Boolean> = connectivityObserver.isOnlineFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val pendingSyncOps: StateFlow<List<PendingSyncOpEntity>> = familyRepository.observePendingOps()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val userProfile: StateFlow<UserProfile?> = authRepository.observeUserProfile(currentUserId)
        .catch { error ->
            val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fe == null && error is CancellationException) throw error
            Log.w(TAG, "Profile error", fe ?: error)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val privateInfo: StateFlow<PrivateUserInfo?> = authRepository.observePrivateInfo(currentUserId)
        .catch { error ->
            val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fe == null && error is CancellationException) throw error
            Log.w(TAG, "Private info error", fe ?: error)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val familiesState: StateFlow<UiState<List<FamilyTree>>> = familyRepository.observeFamilies(currentUserId)
        .map<List<FamilyTree>, UiState<List<FamilyTree>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing families", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load family trees"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val selectedFamilyIdFlow = preferencesManager.selectedFamilyIdFlow

    val activeFamily: StateFlow<FamilyTree?> = combine(familiesState, selectedFamilyIdFlow) { state, savedId ->
        val list = (state as? UiState.Success)?.data ?: emptyList()
        list.firstOrNull { it.id == savedId } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    private val activeFamilyId: Flow<String?> = activeFamily.map { it?.id }.distinctUntilChanged()

    val membersState: StateFlow<UiState<List<FamilyMember>>> = activeFamilyId
        .flatMapLatest { fid ->
            if (fid.isNullOrBlank()) flowOf(UiState.Success(emptyList()))
            else familyRepository.observeMembers(fid, currentUserId)
                .map<List<FamilyMember>, UiState<List<FamilyMember>>> { UiState.Success(it) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    emit(UiState.Error((fe ?: error).message ?: "Failed to load members"))
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val relationships: StateFlow<List<FamilyRelationship>> = activeFamilyId
        .flatMapLatest { fid ->
            if (fid.isNullOrBlank()) flowOf(emptyList())
            else familyRepository.observeRelationships(fid, currentUserId)
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val branches: StateFlow<List<FamilyBranch>> = activeFamilyId
        .flatMapLatest { fid ->
            if (fid.isNullOrBlank()) flowOf(emptyList())
            else familyRepository.observeBranches(fid, currentUserId)
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val memories: StateFlow<List<FamilyMemory>> = activeFamilyId
        .flatMapLatest { fid ->
            if (fid.isNullOrBlank()) flowOf(emptyList())
            else familyRepository.observeMemories(fid, currentUserId)
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val events: StateFlow<List<FamilyEvent>> = activeFamilyId
        .flatMapLatest { fid ->
            if (fid.isNullOrBlank()) flowOf(emptyList())
            else familyRepository.observeEvents(fid, currentUserId)
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val approvals: StateFlow<List<PendingApproval>> = activeFamilyId
        .flatMapLatest { fid ->
            if (fid.isNullOrBlank()) flowOf(emptyList())
            else familyRepository.observeApprovals(fid, currentUserId)
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val activityLogs: StateFlow<List<ActivityLogEntry>> = activeFamilyId
        .flatMapLatest { fid ->
            if (fid.isNullOrBlank()) flowOf(emptyList())
            else familyRepository.observeActivityLogs(fid, currentUserId)
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val invitations: StateFlow<List<FamilyInvitation>> = familyRepository.observeInvitationsOwnedByUser(currentUserId)
        .catch { error ->
            val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fe == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val notifications: StateFlow<List<AppNotification>> = familyRepository.observeNotifications(currentUserId)
        .catch { error ->
            val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fe == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val supportRequests: StateFlow<List<SupportRequest>> = familyRepository.observeSupportRequests(currentUserId)
        .catch { error ->
            val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
            if (fe == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    init {
        viewModelScope.launch {
            authRepository.ensureUserProfile()
        }
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun selectFamily(familyId: String) {
        viewModelScope.launch {
            preferencesManager.setSelectedFamilyId(familyId)
        }
    }

    fun createFamilyTree(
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
        motto: String?,
        onSuccess: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = familyRepository.createFamilyTree(
                familyName, treeTitle, treeType, oldestAncestorName,
                ancestorGender, ancestorBirthYear, ancestorBirthPlace,
                ancestorDeathDate, ancestorDeceased, ancestorPhotoUrl, description, motto
            )
            _isBusy.value = false
            res.onSuccess { newId ->
                preferencesManager.setSelectedFamilyId(newId)
                onSuccess(newId)
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Failed to create family tree"
            }
        }
    }

    fun saveMember(
        member: FamilyMember,
        isEdit: Boolean,
        connectToMemberId: String? = null,
        relationFromNewToExisting: String? = null,
        onSuccess: () -> Unit
    ) {
        val family = activeFamily.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = if (isEdit) {
                familyRepository.updateMember(family, member).map { member.id }
            } else {
                familyRepository.addMember(family, member, connectToMemberId, relationFromNewToExisting)
            }
            _isBusy.value = false
            res.onSuccess { onSuccess() }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to save member" }
        }
    }

    fun deleteMember(member: FamilyMember, onSuccess: () -> Unit) {
        val family = activeFamily.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = familyRepository.deleteMemberSafely(family, member, relationships.value)
            _isBusy.value = false
            res.onSuccess { onSuccess() }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to delete member" }
        }
    }

    fun addRelationship(sourceId: String, targetId: String, type: RelationshipType, onDone: () -> Unit = {}) {
        val family = activeFamily.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = familyRepository.addRelationship(family, sourceId, targetId, type)
            _isBusy.value = false
            res.onSuccess { onDone() }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun addBranch(name: String, desc: String?, onDone: () -> Unit = {}) {
        val family = activeFamily.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = familyRepository.addBranch(family, name, desc)
            _isBusy.value = false
            res.onSuccess { onDone() }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun addMemory(memory: FamilyMemory, onDone: () -> Unit) {
        val family = activeFamily.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = familyRepository.addMemory(family, memory)
            _isBusy.value = false
            res.onSuccess { onDone() }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun addEvent(event: FamilyEvent, onDone: () -> Unit) {
        val family = activeFamily.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = familyRepository.addEvent(family, event)
            _isBusy.value = false
            res.onSuccess { onDone() }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun createInvitation(role: FamilyRole, expiresDays: Int = 7, onCreated: (FamilyInvitation) -> Unit = {}) {
        val family = activeFamily.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            val res = familyRepository.createInvitation(family, role, expiresDays)
            _isBusy.value = false
            res.onSuccess { onCreated(it) }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun acceptInvitation(code: String, onJoined: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = familyRepository.acceptInvitation(code)
            _isBusy.value = false
            res.onSuccess { famId ->
                preferencesManager.setSelectedFamilyId(famId)
                onJoined(famId)
            }.onFailure { _statusBanner.value = it.localizedMessage ?: "Invalid invitation" }
        }
    }

    fun revokeInvitation(code: String) {
        viewModelScope.launch {
            familyRepository.revokeInvitation(code)
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun reviewApproval(approval: PendingApproval, approve: Boolean) {
        val family = activeFamily.value ?: return
        viewModelScope.launch {
            familyRepository.reviewApproval(family, approval, approve)
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun updateMemberRole(targetUid: String, newRole: FamilyRole) {
        val family = activeFamily.value ?: return
        viewModelScope.launch {
            familyRepository.updateMemberRole(family, targetUid, newRole)
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch {
            familyRepository.markNotificationRead(id)
        }
    }

    fun updateUserProfile(
        displayName: String? = null,
        photoUrl: String? = null,
        preferredLanguage: String? = null,
        themeMode: String? = null,
        subscriptionTier: String? = null,
        notificationsEnabled: Boolean? = null,
        eventRemindersEnabled: Boolean? = null
    ) {
        viewModelScope.launch {
            authRepository.updateUserProfile(
                displayName, photoUrl, preferredLanguage, themeMode,
                subscriptionTier, notificationsEnabled, eventRemindersEnabled
            ).onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun updatePrivateInfo(
        phone: String? = null,
        country: String? = null,
        hideBirthDates: Boolean? = null,
        hideLocations: Boolean? = null,
        protectChildren: Boolean? = null
    ) {
        viewModelScope.launch {
            authRepository.updatePrivateInfo(phone, country, hideBirthDates, hideLocations, protectChildren)
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun submitSupportRequest(subject: String, message: String, onDone: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = familyRepository.submitSupportRequest(subject, message)
            _isBusy.value = false
            res.onSuccess { onDone() }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun exportBackupJson(): String? {
        val fam = activeFamily.value ?: return null
        val members = (membersState.value as? UiState.Success)?.data ?: emptyList()
        return familyRepository.buildBackupJson(fam, members, relationships.value, memories.value, events.value)
    }

    fun restoreBackupJson(json: String, onRestored: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = familyRepository.restoreBackupJson(json)
            _isBusy.value = false
            res.onSuccess { id ->
                preferencesManager.setSelectedFamilyId(id)
                onRestored(id)
            }.onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun calculateRelationship(sourceId: String, targetId: String): RelationshipResult {
        val members = (membersState.value as? UiState.Success)?.data ?: emptyList()
        return RelationshipEngine.calculate(sourceId, targetId, members, relationships.value)
    }

    fun signOut(context: Context) {
        val cm = CredentialManager.create(context)
        authRepository.signOut(cm, viewModelScope)
    }

    fun deleteAccount(context: Context, onDeleted: () -> Unit) {
        val cm = CredentialManager.create(context)
        viewModelScope.launch {
            _isBusy.value = true
            val res = authRepository.deleteAccountData(cm)
            _isBusy.value = false
            res.onSuccess { onDeleted() }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun currentUserEmail(): String? = authRepository.currentUser()?.email
    fun currentUserUid(): String = currentUserId

    private companion object {
        const val TAG = "JuthooriVM"
    }
}
