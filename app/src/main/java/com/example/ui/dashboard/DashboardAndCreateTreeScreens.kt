package com.example.ui.dashboard

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.engine.TreeLayoutEngine
import com.example.core.i18n.LocalStrings
import com.example.core.model.*
import com.example.core.util.ImageCompressor
import com.example.ui.components.*
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.SoftGold
import kotlinx.coroutines.launch

@Composable
fun DashboardScreen(
    userProfile: UserProfile?,
    familiesState: UiState<List<FamilyTree>>,
    activeFamily: FamilyTree?,
    membersState: UiState<List<FamilyMember>>,
    branches: List<FamilyBranch>,
    memories: List<FamilyMemory>,
    events: List<FamilyEvent>,
    activityLogs: List<ActivityLogEntry>,
    unreadNotificationsCount: Int,
    isOnline: Boolean = true,
    showSponsoredAd: Boolean = true,
    onAdImpression: () -> Unit = {},
    onSelectFamily: (String) -> Unit,
    onOpenCreateTree: () -> Unit,
    onOpenJoinInvite: () -> Unit,
    onOpenTree: () -> Unit,
    onOpenMembers: () -> Unit,
    onOpenAddMember: () -> Unit,
    onOpenAncestors: () -> Unit,
    onOpenMemories: () -> Unit,
    onOpenPhotos: () -> Unit,
    onOpenEvents: () -> Unit,
    onOpenInvitations: () -> Unit,
    onOpenSmartSearch: () -> Unit,
    onOpenFamilyCard: () -> Unit,
    onOpenExportTree: () -> Unit,
    onOpenBranchesRoles: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit
) {
    val s = LocalStrings.current
    val families = (familiesState as? UiState.Success)?.data ?: emptyList()
    val members = (membersState as? UiState.Success)?.data ?: emptyList()

    val layoutSummary = remember(members) {
        if (members.isEmpty()) 0 else TreeLayoutEngine.computeLayout(members, emptyList()).maxGeneration + 1
    }

    var showJoinDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("dashboard_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header: User Greeting + Notifications
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onOpenProfile)
                ) {
                    MemberAvatar(
                        fullName = userProfile?.displayName ?: s.appName,
                        photoUrl = userProfile?.photoUrl,
                        gender = MemberGender.MALE,
                        size = 50.dp
                    )
                    Column {
                        Text(
                            text = "${s.welcomeBack}، ${userProfile?.displayName ?: ""}".trimEnd('،', ' '),
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = activeFamily?.treeTitle ?: s.appTagline,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = onOpenSmartSearch,
                        modifier = Modifier.testTag("dashboard_search_button")
                    ) {
                        Icon(Icons.Default.Search, contentDescription = s.smartSearch)
                    }
                    BadgedBox(
                        badge = {
                            if (unreadNotificationsCount > 0) {
                                Badge { Text(unreadNotificationsCount.toString()) }
                            }
                        }
                    ) {
                        IconButton(
                            onClick = onOpenNotifications,
                            modifier = Modifier.testTag("dashboard_notifications_button")
                        ) {
                            Icon(Icons.Default.Notifications, contentDescription = s.notificationsTitle)
                        }
                    }
                }
            }
        }

        // Family Tree Selector Strip
        if (families.isNotEmpty()) {
            item {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(families, key = { it.id }) { fam ->
                        val selected = fam.id == activeFamily?.id
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectFamily(fam.id) },
                            label = { Text(fam.familyName) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.AccountTree,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                    item {
                        AssistChip(
                            onClick = onOpenCreateTree,
                            label = { Text(s.createNewTree) },
                            leadingIcon = { Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("chip_create_tree")
                        )
                    }
                    item {
                        AssistChip(
                            onClick = onOpenJoinInvite,
                            label = { Text(s.joinWithInvite) },
                            leadingIcon = { Icon(Icons.Default.QrCode, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                }
            }
        }

        // Loading / Empty / Active Family Overview
        when (familiesState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
            is UiState.Error -> {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.ErrorOutline,
                        title = s.appName,
                        subtitle = familiesState.message,
                        actionLabel = s.createNewTree,
                        onAction = onOpenCreateTree
                    )
                }
            }
            is UiState.Success -> {
                if (families.isEmpty() || activeFamily == null) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Default.AccountTree,
                            title = s.noTreeTitle,
                            subtitle = s.noTreeSubtitle,
                            actionLabel = s.createNewTree,
                            onAction = onOpenCreateTree,
                            modifier = Modifier.testTag("empty_create_tree_card")
                        )
                    }
                    item {
                        OutlinedButton(
                            onClick = onOpenJoinInvite,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("join_invite_button")
                        ) {
                            Icon(Icons.Default.QrCode, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(s.joinWithInvite)
                        }
                    }
                    if (showSponsoredAd) {
                        item {
                            SponsoredAdCard(
                                slotTag = "home_empty",
                                isOnline = isOnline,
                                onImpression = onAdImpression
                            )
                        }
                    }
                } else {
                    // Hero Family Tree Preview Card
                    item {
                        Card(
                            shape = MaterialTheme.shapes.extraLarge,
                            colors = CardDefaults.cardColors(containerColor = ForestGreen),
                            border = BorderStroke(1.dp, SoftGold.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenTree)
                                .testTag("hero_tree_preview_card")
                        ) {
                            Box {
                                Image(
                                    painter = painterResource(id = R.drawable.img_heritage_banner),
                                    contentDescription = activeFamily.treeTitle,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(175.dp),
                                    contentScale = ContentScale.Crop,
                                    alpha = 0.24f
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = activeFamily.treeTitle,
                                            style = MaterialTheme.typography.headlineMedium,
                                            color = Color.White,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Surface(
                                            shape = CircleShape,
                                            color = SoftGold,
                                            contentColor = Color(0xFF2B2005)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.OpenInFull,
                                                contentDescription = s.navTree,
                                                modifier = Modifier
                                                    .padding(8.dp)
                                                    .size(18.dp)
                                            )
                                        }
                                    }

                                    if (!activeFamily.oldestAncestorName.isNullOrBlank()) {
                                        Text(
                                            text = "${s.oldestAncestor}: ${activeFamily.oldestAncestorName}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = SoftGold
                                        )
                                    }

                                    if (!activeFamily.motto.isNullOrBlank()) {
                                        Text(
                                            text = "“${activeFamily.motto}”",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.85f),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    Spacer(Modifier.height(4.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Button(
                                            onClick = onOpenTree,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = SoftGold,
                                                contentColor = Color(0xFF2B2005)
                                            ),
                                            modifier = Modifier.testTag("open_interactive_tree_btn")
                                        ) {
                                            Icon(Icons.Default.AccountTree, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(s.navTree)
                                        }
                                        OutlinedButton(
                                            onClick = onOpenAddMember,
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
                                            modifier = Modifier.testTag("dashboard_add_member_btn")
                                        ) {
                                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(s.addMember)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Real Statistics Grid (4 KPI tiles)
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DashboardStatTile(
                                label = s.totalMembers,
                                value = members.size.toString(),
                                icon = Icons.Default.People,
                                modifier = Modifier.weight(1f),
                                onClick = onOpenMembers
                            )
                            DashboardStatTile(
                                label = s.totalBranches,
                                value = maxOf(1, branches.size).toString(),
                                icon = Icons.Default.CallSplit,
                                modifier = Modifier.weight(1f),
                                onClick = onOpenBranchesRoles
                            )
                            DashboardStatTile(
                                label = s.generationsCount,
                                value = layoutSummary.toString(),
                                icon = Icons.Default.Layers,
                                modifier = Modifier.weight(1f),
                                onClick = onOpenTree
                            )
                            DashboardStatTile(
                                label = s.memoriesCount,
                                value = memories.size.toString(),
                                icon = Icons.Default.PhotoLibrary,
                                modifier = Modifier.weight(1f),
                                onClick = onOpenMemories
                            )
                        }
                    }

                    // Quick Actions (Covers all 10 Dashboard modules cleanly)
                    item {
                        Text(
                            text = s.quickActions,
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }

                    item {
                        val actions = listOf(
                            Triple(s.navTree, Icons.Default.AccountTree, onOpenTree),
                            Triple(s.navMembers, Icons.Default.Groups, onOpenMembers),
                            Triple(s.addMember, Icons.Default.PersonAdd, onOpenAddMember),
                            Triple(s.myAncestors, Icons.Default.HistoryEdu, onOpenAncestors),
                            Triple(s.navMemories, Icons.Default.CollectionsBookmark, onOpenMemories),
                            Triple(s.familyPhotos, Icons.Default.Photo, onOpenPhotos),
                            Triple(s.familyEvents, Icons.Default.Event, onOpenEvents),
                            Triple(s.inviteFamily, Icons.Default.Share, onOpenInvitations),
                            Triple(s.smartSearch, Icons.Default.ManageSearch, onOpenSmartSearch),
                            Triple(s.familyCard, Icons.Default.Badge, onOpenFamilyCard),
                            Triple(s.exportTree, Icons.Default.PictureAsPdf, onOpenExportTree),
                            Triple(s.branchesAndRoles, Icons.Default.AdminPanelSettings, onOpenBranchesRoles),
                            Triple(s.navSettings, Icons.Default.Settings, onOpenSettings)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            actions.chunked(3).forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowItems.forEach { (title, icon, click) ->
                                        QuickActionCard(
                                            title = title,
                                            icon = icon,
                                            onClick = click,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    repeat(3 - rowItems.size) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    // Upcoming Events
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = s.upcomingEvents, style = MaterialTheme.typography.titleLarge)
                            TextButton(onClick = onOpenEvents) { Text(s.familyEvents) }
                        }
                    }
                    if (events.isEmpty()) {
                        item {
                            OutlinedCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onOpenEvents),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(Icons.Default.EventAvailable, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text(s.addEvent, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    } else {
                        items(events.take(3), key = { it.id }) { ev ->
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onOpenEvents)
                            ) {
                                ListItem(
                                    headlineContent = { Text(ev.title, fontWeight = FontWeight.SemiBold) },
                                    supportingContent = { Text("${ev.eventDate} ${ev.location ?: ""}".trim()) },
                                    leadingContent = {
                                        Icon(Icons.Default.Celebration, contentDescription = null, tint = SoftGold)
                                    }
                                )
                            }
                        }
                    }

                    // Recent Activity
                    if (activityLogs.isNotEmpty()) {
                        item {
                            Text(text = s.recentActivity, style = MaterialTheme.typography.titleLarge)
                        }
                        items(activityLogs.take(4), key = { it.id }) { log ->
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(Icons.Default.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(log.details, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                        Text("${log.actorName} • ${log.action}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }

                    if (showSponsoredAd) {
                        item {
                            SponsoredAdCard(
                                slotTag = "home_active",
                                isOnline = isOnline,
                                onImpression = onAdImpression
                            )
                        }
                    }
                }
            }
        }
    }

    if (showJoinDialog) {
        onOpenJoinInvite()
        showJoinDialog = false
    }
}

@Composable
private fun DashboardStatTile(
    label: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickActionCard(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .height(92.dp)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun CreateFamilyTreeScreen(
    isBusy: Boolean,
    onBack: () -> Unit,
    onCreate: (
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
    ) -> Unit
) {
    BackHandler(onBack = onBack)
    val s = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var familyName by remember { mutableStateOf("") }
    var treeTitle by remember { mutableStateOf("") }
    var treeType by remember { mutableStateOf(TreeType.PATERNAL) }
    var oldestAncestor by remember { mutableStateOf("") }
    var ancestorGender by remember { mutableStateOf(MemberGender.MALE) }
    var birthYearText by remember { mutableStateOf("") }
    var birthPlace by remember { mutableStateOf("") }
    var deceased by remember { mutableStateOf(false) }
    var deathDate by remember { mutableStateOf("") }
    var motto by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var photoDataUrl by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                photoDataUrl = ImageCompressor.compressUriToDataUrl(context, uri)
            }
        }
    }

    Scaffold(
        topBar = { JuthooriTopBar(title = s.createNewTree, onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            OutlinedTextField(
                value = familyName,
                onValueChange = {
                    familyName = it
                    if (treeTitle.isBlank()) treeTitle = if (s.isArabic) "شجرة عائلة $it" else "$it Family Tree"
                },
                label = { Text(s.familyName) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("create_tree_family_name")
            )

            OutlinedTextField(
                value = treeTitle,
                onValueChange = { treeTitle = it },
                label = { Text(s.treeTitle) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("create_tree_title")
            )

            Text(s.treeType, style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val types = listOf(
                    TreeType.PATERNAL to s.typePaternal,
                    TreeType.MATERNAL to s.typeMaternal,
                    TreeType.EXTENDED to s.typeExtended,
                    TreeType.CUSTOM to s.typeCustom
                )
                items(types) { (t, label) ->
                    FilterChip(
                        selected = treeType == t,
                        onClick = { treeType = t },
                        label = { Text(label) }
                    )
                }
            }

            HorizontalDivider()

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                MemberAvatar(
                    fullName = oldestAncestor.ifBlank { "A" },
                    photoUrl = photoDataUrl,
                    gender = ancestorGender,
                    size = 64.dp
                )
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
                value = oldestAncestor,
                onValueChange = { oldestAncestor = it },
                label = { Text(s.oldestAncestor) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("create_tree_ancestor_name")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = ancestorGender == MemberGender.MALE,
                    onClick = { ancestorGender = MemberGender.MALE },
                    label = { Text(s.male) }
                )
                FilterChip(
                    selected = ancestorGender == MemberGender.FEMALE,
                    onClick = { ancestorGender = MemberGender.FEMALE },
                    label = { Text(s.female) }
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = birthYearText,
                    onValueChange = { birthYearText = it.filter { ch -> ch.isDigit() }.take(4) },
                    label = { Text(s.birthYear) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = birthPlace,
                    onValueChange = { birthPlace = it },
                    label = { Text(s.birthPlace) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(s.deceasedLabel, style = MaterialTheme.typography.bodyLarge)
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
                value = motto,
                onValueChange = { motto = it },
                label = { Text(s.motto) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text(s.description) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )

            if (!errorMsg.isNullOrBlank()) {
                Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = {
                    if (familyName.isBlank() || treeTitle.isBlank() || oldestAncestor.isBlank()) {
                        errorMsg = s.validationRequiredName
                    } else {
                        errorMsg = null
                        onCreate(
                            familyName,
                            treeTitle,
                            treeType,
                            oldestAncestor,
                            ancestorGender,
                            birthYearText.toLongOrNull(),
                            birthPlace.takeIf { it.isNotBlank() },
                            deathDate.takeIf { deceased && it.isNotBlank() },
                            deceased,
                            photoDataUrl,
                            description.takeIf { it.isNotBlank() },
                            motto.takeIf { it.isNotBlank() }
                        )
                    }
                },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("submit_create_tree_button")
            ) {
                if (isBusy) CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
                else Text(s.save)
            }
        }
    }
}

@Composable
fun SmartSearchScreen(
    members: List<FamilyMember>,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onViewInTree: (String) -> Unit,
    onCalculateRelationship: (String) -> Unit
) {
    BackHandler(onBack = onBack)
    val s = LocalStrings.current
    var query by remember { mutableStateOf("") }

    val results = remember(query, members) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) members
        else members.filter { m ->
            m.fullName.lowercase().contains(q) ||
                (m.fatherName?.lowercase()?.contains(q) == true) ||
                (m.grandfatherName?.lowercase()?.contains(q) == true) ||
                (m.branchName?.lowercase()?.contains(q) == true) ||
                (m.birthPlace?.lowercase()?.contains(q) == true)
        }
    }

    Scaffold(
        topBar = { JuthooriTopBar(title = s.smartSearch, onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(s.directorySearchHint) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = s.cancel)
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("smart_search_input")
            )

            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(results, key = { it.id }) { m ->
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                MemberAvatar(m.fullName, m.photoUrl, m.genderEnum(), size = 48.dp, deceased = m.deceased)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.fullName, style = MaterialTheme.typography.titleMedium)
                                    val meta = listOfNotNull(
                                        m.branchName,
                                        m.fatherName?.let { "${s.fatherName}: $it" },
                                        if (!m.hideBirthDate) m.birthYear?.toString() else null
                                    ).joinToString(" • ")
                                    if (meta.isNotBlank()) {
                                        Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AssistChip(
                                    onClick = { onOpenProfile(m.id) },
                                    label = { Text(s.viewProfile) }
                                )
                                AssistChip(
                                    onClick = { onViewInTree(m.id) },
                                    label = { Text(s.viewInTree) }
                                )
                                AssistChip(
                                    onClick = { onCalculateRelationship(m.id) },
                                    label = { Text(s.howAmIRelated) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
