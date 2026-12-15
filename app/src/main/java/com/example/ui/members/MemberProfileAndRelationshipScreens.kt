package com.example.ui.members

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import com.example.core.engine.RelationshipEngine
import com.example.core.i18n.LocalStrings
import com.example.core.model.*
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.JuthooriTopBar
import com.example.ui.components.MemberAvatar
import com.example.ui.theme.SoftGold

@Composable
fun MemberProfileScreen(
    member: FamilyMember?,
    allMembers: List<FamilyMember>,
    relationships: List<FamilyRelationship>,
    memories: List<FamilyMemory>,
    canEdit: Boolean,
    isAdmin: Boolean,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onViewInTree: () -> Unit,
    onAddChild: () -> Unit,
    onAddSpouse: () -> Unit,
    onAddMemory: () -> Unit,
    onOpenRelativeProfile: (String) -> Unit,
    onHowAmIRelated: () -> Unit
) {
    BackHandler(onBack = onBack)
    val s = LocalStrings.current
    val context = LocalContext.current

    if (member == null) {
        Scaffold(topBar = { JuthooriTopBar(title = s.navMembers, onBack = onBack) }) { p ->
            Box(Modifier.fillMaxSize().padding(p), contentAlignment = Alignment.Center) {
                Text(s.relationshipIncomplete)
            }
        }
        return
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    val memberById = remember(allMembers) { allMembers.associateBy { it.id } }

    val parents = remember(relationships, member.id) {
        relationships.filter { it.typeEnum() == RelationshipType.PARENT_CHILD && it.targetMemberId == member.id }
            .mapNotNull { memberById[it.sourceMemberId] }
    }
    val children = remember(relationships, member.id) {
        relationships.filter { it.typeEnum() == RelationshipType.PARENT_CHILD && it.sourceMemberId == member.id }
            .mapNotNull { memberById[it.targetMemberId] }
    }
    val spouses = remember(relationships, member.id) {
        relationships.filter {
            it.typeEnum() == RelationshipType.SPOUSE &&
                (it.sourceMemberId == member.id || it.targetMemberId == member.id)
        }.mapNotNull {
            val otherId = if (it.sourceMemberId == member.id) it.targetMemberId else it.sourceMemberId
            memberById[otherId]
        }
    }
    val siblings = remember(relationships, member.id, parents) {
        val explicit = relationships.filter {
            it.typeEnum() == RelationshipType.SIBLING &&
                (it.sourceMemberId == member.id || it.targetMemberId == member.id)
        }.mapNotNull {
            val otherId = if (it.sourceMemberId == member.id) it.targetMemberId else it.sourceMemberId
            memberById[otherId]
        }
        val parentIds = parents.map { it.id }.toSet()
        val inferred = relationships.filter {
            it.typeEnum() == RelationshipType.PARENT_CHILD && it.sourceMemberId in parentIds && it.targetMemberId != member.id
        }.mapNotNull { memberById[it.targetMemberId] }
        (explicit + inferred).distinctBy { it.id }
    }

    val relatedMemories = remember(memories, member.id) {
        memories.filter { member.id in it.relatedMemberIds }
    }

    Scaffold(
        topBar = {
            JuthooriTopBar(
                title = member.fullName,
                subtitle = member.branchName,
                onBack = onBack,
                actions = {
                    if (!member.childProtected) {
                        IconButton(
                            onClick = {
                                val text = "${member.fullName}\n${member.biography ?: ""}".trim()
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, text)
                                }
                                context.startActivity(Intent.createChooser(intent, s.shareProfile))
                            }
                        ) {
                            Icon(Icons.Default.Share, contentDescription = s.shareProfile)
                        }
                    }
                    if (canEdit) {
                        IconButton(onClick = onEdit, modifier = Modifier.testTag("edit_member_button")) {
                            Icon(Icons.Default.Edit, contentDescription = s.edit)
                        }
                        IconButton(onClick = { showDeleteDialog = true }, modifier = Modifier.testTag("delete_member_button")) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = s.delete)
                        }
                    }
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Profile Header Card
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        MemberAvatar(member.fullName, member.photoUrl, member.genderEnum(), size = 68.dp, deceased = member.deceased)
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(member.fullName, style = MaterialTheme.typography.headlineSmall)
                            if (member.childProtected) {
                                AssistChip(
                                    onClick = {},
                                    label = { Text(s.protectChildrenLabel, style = MaterialTheme.typography.labelSmall) },
                                    leadingIcon = { Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                )
                            }
                            if (!member.hideBirthDate || isAdmin) {
                                val birth = listOfNotNull(member.birthDate, member.birthYear?.toString()).firstOrNull()
                                if (!birth.isNullOrBlank()) {
                                    Text("${s.birthDate}: $birth", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if ((!member.hideLocation || isAdmin) && !member.birthPlace.isNullOrBlank()) {
                                Text("${s.birthPlace}: ${member.birthPlace}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    // Primary Profile Action Buttons
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(onClick = onViewInTree, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.AccountTree, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(s.viewInTree)
                        }
                        OutlinedButton(onClick = onHowAmIRelated, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Hub, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(s.howAmIRelated)
                        }
                    }
                    if (canEdit) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            FilledTonalButton(onClick = onAddChild, modifier = Modifier.weight(1f)) {
                                Text(s.addChild)
                            }
                            FilledTonalButton(onClick = onAddSpouse, modifier = Modifier.weight(1f)) {
                                Text(s.addSpouse)
                            }
                            FilledTonalButton(onClick = onAddMemory, modifier = Modifier.weight(1f)) {
                                Text(s.addMemory)
                            }
                        }
                    }
                }
            }

            // 5 Profile Tabs: Information, Family Relationships, Photos, Memories, Documents
            val tabs = listOf(s.tabInfo, s.tabRelationships, s.tabPhotos, s.tabMemories, s.tabDocuments)
            ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 16.dp) {
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(title) }
                    )
                }
            }

            when (selectedTab) {
                0 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ProfileInfoRow(s.fatherName, member.fatherName)
                        ProfileInfoRow(s.motherName, member.motherName)
                        ProfileInfoRow(s.grandfatherName, member.grandfatherName)
                        ProfileInfoRow(s.maritalStatus, member.maritalStatus)
                        ProfileInfoRow(s.branchName, member.branchName)
                        if (member.deceased) {
                            ProfileInfoRow(s.deathDate, member.deathDate ?: s.deceasedLabel)
                        }
                        if (!member.biography.isNullOrBlank()) {
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(s.biography, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                                    Text(member.biography, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
                1 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (parents.isNotEmpty()) {
                            item { Text(s.relParent, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
                            items(parents, key = { "p_${it.id}" }) { relMember ->
                                RelativeCardRow(relMember) { onOpenRelativeProfile(relMember.id) }
                            }
                        }
                        if (spouses.isNotEmpty()) {
                            item { Text(s.relSpouse, style = MaterialTheme.typography.titleSmall, color = SoftGold) }
                            items(spouses, key = { "sp_${it.id}" }) { relMember ->
                                RelativeCardRow(relMember) { onOpenRelativeProfile(relMember.id) }
                            }
                        }
                        if (siblings.isNotEmpty()) {
                            item { Text(s.relSibling, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
                            items(siblings, key = { "sib_${it.id}" }) { relMember ->
                                RelativeCardRow(relMember) { onOpenRelativeProfile(relMember.id) }
                            }
                        }
                        if (children.isNotEmpty()) {
                            item { Text(s.relChild, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
                            items(children, key = { "ch_${it.id}" }) { relMember ->
                                RelativeCardRow(relMember) { onOpenRelativeProfile(relMember.id) }
                            }
                        }
                        if (parents.isEmpty() && spouses.isEmpty() && siblings.isEmpty() && children.isEmpty()) {
                            item {
                                EmptyStateCard(
                                    icon = Icons.Default.Hub,
                                    title = s.tabRelationships,
                                    subtitle = s.relationshipIncomplete
                                )
                            }
                        }
                    }
                }
                2 -> {
                    val photos = relatedMemories.filter { it.mediaTypeEnum() == MediaType.IMAGE || it.categoryEnum() == MemoryCategory.HISTORICAL_PHOTO }
                    MemoryListTab(photos, s.tabPhotos, s.addMemory, onAddMemory)
                }
                3 -> {
                    MemoryListTab(relatedMemories, s.tabMemories, s.addMemory, onAddMemory)
                }
                4 -> {
                    val docs = relatedMemories.filter { it.mediaTypeEnum() == MediaType.DOCUMENT || it.categoryEnum() == MemoryCategory.DOCUMENT }
                    MemoryListTab(docs, s.tabDocuments, s.addMemory, onAddMemory)
                }
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(s.confirmDelete) },
            text = { Text(s.deleteMemberWarning) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(s.delete)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text(s.cancel) }
            }
        )
    }
}

@Composable
private fun ProfileInfoRow(label: String, value: String?) {
    if (value.isNullOrBlank()) return
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun RelativeCardRow(member: FamilyMember, onClick: () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MemberAvatar(member.fullName, member.photoUrl, member.genderEnum(), size = 44.dp, deceased = member.deceased)
            Column(modifier = Modifier.weight(1f)) {
                Text(member.fullName, style = MaterialTheme.typography.titleMedium)
                member.birthYear?.let {
                    Text(it.toString(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null)
        }
    }
}

@Composable
private fun MemoryListTab(
    items: List<FamilyMemory>,
    title: String,
    actionLabel: String,
    onAdd: () -> Unit
) {
    if (items.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            EmptyStateCard(
                icon = Icons.Default.CollectionsBookmark,
                title = title,
                subtitle = "",
                actionLabel = actionLabel,
                onAction = onAdd
            )
        }
    } else {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(items, key = { it.id }) { mem ->
                Card(
                    shape = MaterialTheme.shapes.medium,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(mem.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        if (!mem.description.isNullOrBlank()) {
                            Text(mem.description, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (!mem.memoryDate.isNullOrBlank()) {
                            Text(mem.memoryDate, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RelationshipCalculatorScreen(
    members: List<FamilyMember>,
    relationships: List<FamilyRelationship>,
    initialTargetMemberId: String?,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val s = LocalStrings.current

    var sourceId by remember(members) { mutableStateOf(members.firstOrNull()?.id ?: "") }
    var targetId by remember(members, initialTargetMemberId) {
        mutableStateOf(
            initialTargetMemberId
                ?: members.getOrNull(1)?.id
                ?: members.firstOrNull()?.id
                ?: ""
        )
    }

    var showSourceMenu by remember { mutableStateOf(false) }
    var showTargetMenu by remember { mutableStateOf(false) }

    val result = remember(sourceId, targetId, members, relationships) {
        RelationshipEngine.calculate(sourceId, targetId, members, relationships)
    }

    Scaffold(
        topBar = { JuthooriTopBar(title = s.relationshipCalculatorTitle, onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val sourceMember = members.firstOrNull { it.id == sourceId }
            val targetMember = members.firstOrNull { it.id == targetId }

            Box {
                OutlinedButton(
                    onClick = { showSourceMenu = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("${s.selectFirstPerson}: ${sourceMember?.fullName ?: "—"}")
                }
                DropdownMenu(expanded = showSourceMenu, onDismissRequest = { showSourceMenu = false }) {
                    members.forEach { m ->
                        DropdownMenuItem(
                            text = { Text(m.fullName) },
                            onClick = { sourceId = m.id; showSourceMenu = false }
                        )
                    }
                }
            }

            Box {
                OutlinedButton(
                    onClick = { showTargetMenu = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("${s.selectSecondPerson}: ${targetMember?.fullName ?: "—"}")
                }
                DropdownMenu(expanded = showTargetMenu, onDismissRequest = { showTargetMenu = false }) {
                    members.forEach { m ->
                        DropdownMenuItem(
                            text = { Text(m.fullName) },
                            onClick = { targetId = m.id; showTargetMenu = false }
                        )
                    }
                }
            }

            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(
                    containerColor = if (result.isIncomplete) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer
                ),
                border = BorderStroke(1.dp, SoftGold.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("relationship_result_card")
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = if (result.isIncomplete) Icons.Default.HelpOutline else Icons.Default.Verified,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp)
                    )
                    Text(
                        text = if (s.isArabic) result.arabicTitle else result.englishTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (s.isArabic) result.arabicExplanation else result.englishExplanation,
                        style = MaterialTheme.typography.bodyLarge
                    )
                    if (result.pathNames.isNotEmpty()) {
                        HorizontalDivider()
                        Text(
                            text = result.pathNames.joinToString("  ←  "),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
