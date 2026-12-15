package com.example.ui.members

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.engine.TreeLayoutEngine
import com.example.core.i18n.LocalStrings
import com.example.core.model.*
import com.example.core.util.ImageCompressor
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.JuthooriTopBar
import com.example.ui.components.MemberAvatar
import kotlinx.coroutines.launch

@Composable
fun MembersDirectoryScreen(
    activeFamily: FamilyTree?,
    members: List<FamilyMember>,
    relationships: List<FamilyRelationship>,
    ancestorsOnlyInit: Boolean = false,
    onCreateTree: () -> Unit,
    onAddMember: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenInTree: (String) -> Unit,
    onOpenRelCalc: () -> Unit
) {
    val s = LocalStrings.current
    if (activeFamily == null) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            EmptyStateCard(
                icon = Icons.Default.Groups,
                title = s.noTreeTitle,
                subtitle = s.noTreeSubtitle,
                actionLabel = s.createNewTree,
                onAction = onCreateTree
            )
        }
        return
    }

    var searchQuery by remember { mutableStateOf("") }
    var genderFilter by remember { mutableStateOf<MemberGender?>(null) }
    var sortAlpha by remember { mutableStateOf(true) }
    var ancestorsOnly by remember { mutableStateOf(ancestorsOnlyInit) }

    val generationById = remember(members, relationships) {
        TreeLayoutEngine.computeLayout(members, relationships).nodes.associate { it.member.id to it.generation }
    }

    val filtered = remember(members, searchQuery, genderFilter, sortAlpha, ancestorsOnly, generationById) {
        val q = searchQuery.trim().lowercase()
        members.filter { m ->
            val matchesQuery = q.isEmpty() ||
                m.fullName.lowercase().contains(q) ||
                (m.fatherName?.lowercase()?.contains(q) == true) ||
                (m.branchName?.lowercase()?.contains(q) == true)
            val matchesGender = genderFilter == null || m.genderEnum() == genderFilter
            val matchesAncestor = !ancestorsOnly || (generationById[m.id] ?: 0) <= 1 || m.deceased
            matchesQuery && matchesGender && matchesAncestor
        }.let { list ->
            if (sortAlpha) list.sortedBy { it.fullName }
            else list.sortedByDescending { it.createdAt?.seconds ?: 0L }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (ancestorsOnly) s.myAncestors else s.navMembers,
                    style = MaterialTheme.typography.headlineMedium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilledTonalButton(onClick = onOpenRelCalc) {
                        Icon(Icons.Default.Hub, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(s.howAmIRelated)
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(s.directorySearchHint) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("directory_search_input")
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = genderFilter == null && !ancestorsOnly,
                        onClick = { genderFilter = null; ancestorsOnly = false },
                        label = { Text(s.filterAll) }
                    )
                }
                item {
                    FilterChip(
                        selected = ancestorsOnly,
                        onClick = { ancestorsOnly = !ancestorsOnly },
                        label = { Text(s.myAncestors) }
                    )
                }
                item {
                    FilterChip(
                        selected = genderFilter == MemberGender.MALE,
                        onClick = { genderFilter = if (genderFilter == MemberGender.MALE) null else MemberGender.MALE },
                        label = { Text(s.male) }
                    )
                }
                item {
                    FilterChip(
                        selected = genderFilter == MemberGender.FEMALE,
                        onClick = { genderFilter = if (genderFilter == MemberGender.FEMALE) null else MemberGender.FEMALE },
                        label = { Text(s.female) }
                    )
                }
                item {
                    AssistChip(
                        onClick = { sortAlpha = !sortAlpha },
                        label = { Text(if (sortAlpha) s.sortAlphabetical else s.sortRecent) },
                        leadingIcon = { Icon(Icons.Default.SortByAlpha, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                EmptyStateCard(
                    icon = Icons.Default.PersonSearch,
                    title = s.navMembers,
                    subtitle = s.directorySearchHint,
                    actionLabel = s.addMember,
                    onAction = onAddMember
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { m ->
                    val gen = (generationById[m.id] ?: 0) + 1
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenProfile(m.id) }
                            .testTag("member_card_${m.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            MemberAvatar(m.fullName, m.photoUrl, m.genderEnum(), size = 50.dp, deceased = m.deceased)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(m.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                val sub = listOfNotNull(
                                    if (s.isArabic) "الجيل $gen" else "Gen $gen",
                                    m.branchName,
                                    if (!m.hideBirthDate) m.birthYear?.toString() else null
                                ).joinToString(" • ")
                                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = { onOpenInTree(m.id) }) {
                                Icon(Icons.Default.AccountTree, contentDescription = s.viewInTree, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MemberFormScreen(
    existingMember: FamilyMember?,
    allMembers: List<FamilyMember>,
    initialConnectMemberId: String?,
    initialRelationType: String?,
    isBusy: Boolean,
    onBack: () -> Unit,
    onSave: (
        member: FamilyMember,
        isEdit: Boolean,
        connectToId: String?,
        relationType: String?
    ) -> Unit
) {
    BackHandler(onBack = onBack)
    val s = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isEdit = existingMember != null

    var fullName by remember(existingMember) { mutableStateOf(existingMember?.fullName ?: "") }
    var fatherName by remember(existingMember) { mutableStateOf(existingMember?.fatherName ?: "") }
    var motherName by remember(existingMember) { mutableStateOf(existingMember?.motherName ?: "") }
    var grandfatherName by remember(existingMember) { mutableStateOf(existingMember?.grandfatherName ?: "") }
    var gender by remember(existingMember) { mutableStateOf(existingMember?.genderEnum() ?: MemberGender.MALE) }
    var birthDate by remember(existingMember) { mutableStateOf(existingMember?.birthDate ?: "") }
    var birthYearText by remember(existingMember) { mutableStateOf(existingMember?.birthYear?.toString() ?: "") }
    var birthPlace by remember(existingMember) { mutableStateOf(existingMember?.birthPlace ?: "") }
    var deceased by remember(existingMember) { mutableStateOf(existingMember?.deceased ?: false) }
    var deathDate by remember(existingMember) { mutableStateOf(existingMember?.deathDate ?: "") }
    var maritalStatus by remember(existingMember) { mutableStateOf(existingMember?.maritalStatus ?: "") }
    var branchName by remember(existingMember) { mutableStateOf(existingMember?.branchName ?: "") }
    var biography by remember(existingMember) { mutableStateOf(existingMember?.biography ?: "") }
    var photoUrl by remember(existingMember) { mutableStateOf(existingMember?.photoUrl) }
    var childProtected by remember(existingMember) { mutableStateOf(existingMember?.childProtected ?: false) }
    var hideBirthDate by remember(existingMember) { mutableStateOf(existingMember?.hideBirthDate ?: false) }
    var hideLocation by remember(existingMember) { mutableStateOf(existingMember?.hideLocation ?: false) }

    var connectMemberId by remember { mutableStateOf(initialConnectMemberId ?: allMembers.firstOrNull()?.id) }
    var relationType by remember { mutableStateOf(initialRelationType ?: if (allMembers.isNotEmpty()) "CHILD" else "NONE") }
    var showMemberDropdown by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val duplicateMatch = remember(fullName, allMembers, existingMember) {
        val norm = fullName.trim().lowercase()
        norm.isNotEmpty() && allMembers.any {
            it.id != existingMember?.id && it.fullName.trim().lowercase() == norm
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                photoUrl = ImageCompressor.compressUriToDataUrl(context, uri)
            }
        }
    }

    Scaffold(
        topBar = { JuthooriTopBar(title = if (isEdit) s.editMember else s.addMember, onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MemberAvatar(fullName.ifBlank { "?" }, photoUrl, gender, size = 64.dp, deceased = deceased)
                OutlinedButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                ) {
                    Icon(Icons.Default.AddAPhoto, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(s.selectPhoto)
                }
            }

            OutlinedTextField(
                value = fullName,
                onValueChange = { fullName = it },
                label = { Text(s.fullName) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("member_full_name_input")
            )

            if (duplicateMatch) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                        Text(s.duplicateMemberWarning, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = gender == MemberGender.MALE,
                    onClick = { gender = MemberGender.MALE },
                    label = { Text(s.male) }
                )
                FilterChip(
                    selected = gender == MemberGender.FEMALE,
                    onClick = { gender = MemberGender.FEMALE },
                    label = { Text(s.female) }
                )
            }

            if (!isEdit && allMembers.isNotEmpty()) {
                HorizontalDivider()
                Text(s.relationshipToTree, style = MaterialTheme.typography.titleMedium)

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val relOpts = listOf(
                        "CHILD" to s.relChild,
                        "SPOUSE" to s.relSpouse,
                        "PARENT" to s.relParent,
                        "SIBLING" to s.relSibling,
                        "NONE" to s.relNone
                    )
                    items(relOpts) { (key, label) ->
                        FilterChip(
                            selected = relationType == key,
                            onClick = { relationType = key },
                            label = { Text(label) }
                        )
                    }
                }

                if (relationType != "NONE") {
                    val selectedTarget = allMembers.firstOrNull { it.id == connectMemberId }
                    Box {
                        OutlinedButton(
                            onClick = { showMemberDropdown = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("${s.connectToMember}: ${selectedTarget?.fullName ?: ""}")
                        }
                        DropdownMenu(
                            expanded = showMemberDropdown,
                            onDismissRequest = { showMemberDropdown = false }
                        ) {
                            allMembers.forEach { candidate ->
                                DropdownMenuItem(
                                    text = { Text(candidate.fullName) },
                                    onClick = {
                                        connectMemberId = candidate.id
                                        showMemberDropdown = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = fatherName,
                    onValueChange = { fatherName = it },
                    label = { Text(s.fatherName) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = motherName,
                    onValueChange = { motherName = it },
                    label = { Text(s.motherName) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = grandfatherName,
                    onValueChange = { grandfatherName = it },
                    label = { Text(s.grandfatherName) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = branchName,
                    onValueChange = { branchName = it },
                    label = { Text(s.branchName) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = birthYearText,
                    onValueChange = { birthYearText = it.filter { c -> c.isDigit() }.take(4) },
                    label = { Text(s.birthYear) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = birthDate,
                    onValueChange = { birthDate = it },
                    label = { Text(s.birthDate) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = birthPlace,
                    onValueChange = { birthPlace = it },
                    label = { Text(s.birthPlace) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = maritalStatus,
                    onValueChange = { maritalStatus = it },
                    label = { Text(s.maritalStatus) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(s.deceasedLabel)
                Switch(checked = deceased, onCheckedChange = { deceased = it })
            }

            if (deceased) {
                OutlinedTextField(
                    value = deathDate,
                    onValueChange = { deathDate = it },
                    label = { Text(s.deathDate) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OutlinedTextField(
                value = biography,
                onValueChange = { biography = it },
                label = { Text(s.biography) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            // Privacy Controls per Member
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(s.protectChildrenLabel, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Switch(checked = childProtected, onCheckedChange = { childProtected = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(s.hideBirthDatesLabel, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Switch(checked = hideBirthDate, onCheckedChange = { hideBirthDate = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(s.hideLocationsLabel, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Switch(checked = hideLocation, onCheckedChange = { hideLocation = it })
                    }
                }
            }

            if (!errorMsg.isNullOrBlank()) {
                Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = {
                    if (fullName.isBlank()) {
                        errorMsg = s.validationRequiredName
                    } else {
                        errorMsg = null
                        val model = (existingMember ?: FamilyMember()).copy(
                            fullName = fullName.trim(),
                            fatherName = fatherName.trim().takeIf { it.isNotEmpty() },
                            motherName = motherName.trim().takeIf { it.isNotEmpty() },
                            grandfatherName = grandfatherName.trim().takeIf { it.isNotEmpty() },
                            gender = gender.name,
                            birthDate = birthDate.trim().takeIf { it.isNotEmpty() },
                            birthYear = birthYearText.toLongOrNull(),
                            birthPlace = birthPlace.trim().takeIf { it.isNotEmpty() },
                            deathDate = if (deceased) deathDate.trim().takeIf { it.isNotEmpty() } else null,
                            deceased = deceased,
                            maritalStatus = maritalStatus.trim().takeIf { it.isNotEmpty() },
                            branchName = branchName.trim().takeIf { it.isNotEmpty() },
                            biography = biography.trim().takeIf { it.isNotEmpty() },
                            photoUrl = photoUrl,
                            childProtected = childProtected,
                            hideBirthDate = hideBirthDate,
                            hideLocation = hideLocation
                        )
                        onSave(
                            model,
                            isEdit,
                            if (!isEdit && relationType != "NONE") connectMemberId else null,
                            if (!isEdit && relationType != "NONE") relationType else null
                        )
                    }
                },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_member_button")
            ) {
                if (isBusy) CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
                else Text(s.save)
            }
        }
    }
}
