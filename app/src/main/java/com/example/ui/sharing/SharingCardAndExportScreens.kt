package com.example.ui.sharing

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.engine.*
import com.example.core.i18n.LocalStrings
import com.example.core.model.*
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.JuthooriTopBar
import com.example.ui.components.RoleBadge
import com.example.ui.components.roleDisplayName
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.SoftGold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun InvitationsScreen(
    activeFamily: FamilyTree?,
    invitations: List<FamilyInvitation>,
    isAdmin: Boolean,
    initialInviteCode: String? = null,
    isBusy: Boolean,
    onBack: () -> Unit,
    onCreateInvitation: (FamilyRole, Int, (FamilyInvitation) -> Unit) -> Unit,
    onAcceptInvitation: (String) -> Unit,
    onRevokeInvitation: (String) -> Unit
) {
    BackHandler(onBack = onBack)
    val s = LocalStrings.current
    val context = LocalContext.current

    var selectedRole by remember { mutableStateOf(FamilyRole.EDITOR) }
    var joinCodeInput by remember(initialInviteCode) { mutableStateOf(initialInviteCode ?: "") }
    var latestInvite by remember { mutableStateOf<FamilyInvitation?>(null) }

    val qrTargetCode = latestInvite?.invitationCode
        ?: invitations.firstOrNull { it.status == "PENDING" }?.invitationCode
    val qrBitmap = remember(qrTargetCode) {
        qrTargetCode?.let {
            QrCodeGenerator.generateQrBitmap("juthoori://invite?code=$it", sizePx = 420)
        }
    }

    Scaffold(
        topBar = { JuthooriTopBar(title = s.invitationsTitle, subtitle = activeFamily?.treeTitle, onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Join by Code Section
            item {
                ElevatedCard(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(s.joinWithInvite, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = joinCodeInput,
                            onValueChange = { joinCodeInput = it.uppercase() },
                            label = { Text(s.enterInviteCode) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("invite_code_input")
                        )
                        Button(
                            onClick = { onAcceptInvitation(joinCodeInput) },
                            enabled = !isBusy && joinCodeInput.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("accept_invite_button")
                        ) {
                            Icon(Icons.Default.GroupAdd, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(s.acceptInvite)
                        }
                    }
                }
            }

            // Create Invitation Section (Admin only)
            if (activeFamily != null && isAdmin) {
                item {
                    ElevatedCard(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(s.createInvitation, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val roles = listOf(
                                    FamilyRole.FAMILY_ADMIN,
                                    FamilyRole.BRANCH_ADMIN,
                                    FamilyRole.EDITOR,
                                    FamilyRole.CONTRIBUTOR,
                                    FamilyRole.VIEWER
                                )
                                items(roles) { role ->
                                    FilterChip(
                                        selected = selectedRole == role,
                                        onClick = { selectedRole = role },
                                        label = { Text(roleDisplayName(role, s)) }
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    onCreateInvitation(selectedRole, 7) { created ->
                                        latestInvite = created
                                    }
                                },
                                enabled = !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("create_invitation_button")
                            ) {
                                Icon(Icons.Default.QrCode2, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(s.createInvitation)
                            }
                        }
                    }
                }
            }

            // Active QR Display
            if (qrTargetCode != null && qrBitmap != null) {
                item {
                    ElevatedCard(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(s.qrCodeTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = s.qrCodeTitle,
                                modifier = Modifier
                                    .size(200.dp)
                                    .clip(MaterialTheme.shapes.medium)
                            )
                            Text(
                                text = qrTargetCode,
                                style = MaterialTheme.typography.titleLarge,
                                color = ForestGreen,
                                fontWeight = FontWeight.Bold
                            )
                            val shareText = if (s.isArabic) {
                                "انضم إلى شجرة عائلتنا في تطبيق جذوري باستخدام الرمز: $qrTargetCode\nالرابط: juthoori://invite?code=$qrTargetCode"
                            } else {
                                "Join our family tree in Juthoori with invite code: $qrTargetCode\nLink: juthoori://invite?code=$qrTargetCode"
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val wa = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            setPackage("com.whatsapp")
                                            putExtra(Intent.EXTRA_TEXT, shareText)
                                        }
                                        try {
                                            context.startActivity(wa)
                                        } catch (_: Exception) {
                                            val chooser = Intent.createChooser(
                                                Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                                },
                                                s.shareWhatsApp
                                            )
                                            context.startActivity(chooser)
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(s.shareWhatsApp)
                                }
                                Button(
                                    onClick = {
                                        val send = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, shareText)
                                        }
                                        context.startActivity(Intent.createChooser(send, s.shareLink))
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(s.shareLink)
                                }
                            }
                        }
                    }
                }
            }

            // List of Created Invitations
            items(invitations, key = { it.invitationCode }) { inv ->
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(inv.invitationCode, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                text = "${inv.familyName} • ${roleDisplayName(FamilyRole.safe(inv.assignedRole), s)} • ${inv.status}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (inv.status == "PENDING") {
                            TextButton(onClick = { onRevokeInvitation(inv.invitationCode) }) {
                                Text(s.revoke, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BranchesAndRolesScreen(
    activeFamily: FamilyTree?,
    branches: List<FamilyBranch>,
    approvals: List<PendingApproval>,
    activityLogs: List<ActivityLogEntry>,
    currentUid: String,
    onBack: () -> Unit,
    onAddBranch: (String, String?) -> Unit,
    onUpdateRole: (String, FamilyRole) -> Unit,
    onReviewApproval: (PendingApproval, Boolean) -> Unit
) {
    BackHandler(onBack = onBack)
    val s = LocalStrings.current
    var showAddBranch by remember { mutableStateOf(false) }
    var newBranchName by remember { mutableStateOf("") }
    var newBranchDesc by remember { mutableStateOf("") }

    val isAdmin = activeFamily?.isAdmin(currentUid) == true

    Scaffold(
        topBar = { JuthooriTopBar(title = s.branchesAndRoles, subtitle = activeFamily?.treeTitle, onBack = onBack) },
        floatingActionButton = {
            if (activeFamily?.canEdit(currentUid) == true) {
                FloatingActionButton(
                    onClick = { showAddBranch = true },
                    containerColor = ForestGreen,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("add_branch_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = s.totalBranches)
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        if (activeFamily == null) {
            Box(Modifier.fillMaxSize().padding(innerPadding).padding(24.dp), contentAlignment = Alignment.Center) {
                EmptyStateCard(icon = Icons.Default.AdminPanelSettings, title = s.noTreeTitle, subtitle = s.noTreeSubtitle)
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Branches
            item {
                Text(s.totalBranches, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            if (branches.isEmpty()) {
                item {
                    Text(
                        text = if (s.isArabic) "لا توجد فروع مخصصة بعد. استخدم زر + لإضافة فرع جديد."
                        else "No custom branches yet. Tap + to create a family branch.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(branches, key = { it.id }) { branch ->
                    ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
                        Column(Modifier.padding(14.dp)) {
                            Text(branch.branchName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            if (!branch.description.isNullOrBlank()) {
                                Text(branch.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // Collaborator Roles
            item {
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Text(s.branchesAndRoles, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            items(activeFamily.memberUids) { uid ->
                val role = activeFamily.roleFor(uid)
                ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (uid == currentUid) (if (s.isArabic) "أنت ($uid)" else "You ($uid)") else uid.take(12),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            RoleBadge(role = role)
                        }
                        if (isAdmin && uid != activeFamily.ownerId) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val assignable = listOf(
                                    FamilyRole.FAMILY_ADMIN,
                                    FamilyRole.BRANCH_ADMIN,
                                    FamilyRole.EDITOR,
                                    FamilyRole.CONTRIBUTOR,
                                    FamilyRole.VIEWER
                                )
                                items(assignable) { candidate ->
                                    FilterChip(
                                        selected = role == candidate,
                                        onClick = { onUpdateRole(uid, candidate) },
                                        label = { Text(roleDisplayName(candidate, s)) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Approvals Queue
            val pending = approvals.filter { it.status == "PENDING" }
            item {
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Text("${s.approvalsTitle} (${pending.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            items(pending, key = { it.id }) { app ->
                ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(app.targetSummary, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("${app.submittedByName} • ${app.actionType}", style = MaterialTheme.typography.bodySmall)
                        if (isAdmin) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onReviewApproval(app, true) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(s.approve)
                                }
                                OutlinedButton(
                                    onClick = { onReviewApproval(app, false) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(s.reject)
                                }
                            }
                        }
                    }
                }
            }

            // Activity History
            item {
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Text(s.activityLogTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            items(activityLogs.take(20), key = { it.id }) { log ->
                ListItem(
                    headlineContent = { Text(log.details) },
                    supportingContent = { Text("${log.actorName} • ${log.action}") },
                    leadingContent = { Icon(Icons.Default.History, contentDescription = null) }
                )
            }
        }
    }

    if (showAddBranch) {
        AlertDialog(
            onDismissRequest = { showAddBranch = false },
            title = { Text(s.totalBranches) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newBranchName,
                        onValueChange = { newBranchName = it },
                        label = { Text(s.branchName) },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newBranchDesc,
                        onValueChange = { newBranchDesc = it },
                        label = { Text(s.description) }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newBranchName.isNotBlank()) {
                            onAddBranch(newBranchName.trim(), newBranchDesc.trim().takeIf { it.isNotEmpty() })
                            newBranchName = ""
                            newBranchDesc = ""
                            showAddBranch = false
                        }
                    }
                ) { Text(s.save) }
            },
            dismissButton = {
                TextButton(onClick = { showAddBranch = false }) { Text(s.cancel) }
            }
        )
    }
}

@Composable
fun FamilyCardScreen(
    activeFamily: FamilyTree?,
    branches: List<FamilyBranch>,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val s = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var template by remember { mutableStateOf(FamilyCardTemplate.ROYAL_EMERALD) }
    var motto by remember(activeFamily) { mutableStateOf(activeFamily?.motto ?: s.slogan) }
    var branchName by remember(branches) { mutableStateOf(branches.firstOrNull()?.branchName ?: "") }
    var customPrimary by remember { mutableIntStateOf(AndroidColor.parseColor("#075B40")) }

    val spec = remember(activeFamily, template, motto, branchName, customPrimary) {
        FamilyCardSpec(
            familyName = activeFamily?.familyName ?: s.appName,
            treeTitle = activeFamily?.treeTitle ?: s.appTagline,
            motto = motto,
            oldestAncestor = activeFamily?.oldestAncestorName ?: "",
            branchName = branchName,
            qrContent = "juthoori://family/${activeFamily?.id ?: "root"}",
            template = template,
            primaryHex = customPrimary,
            accentHex = AndroidColor.parseColor("#D6B15E")
        )
    }

    val previewBitmap by produceState<Bitmap?>(initialValue = null, spec, s.isArabic) {
        value = withContext(Dispatchers.Default) {
            ExportEngine.renderFamilyCardBitmap(context, spec, s.isArabic)
        }
    }

    Scaffold(
        topBar = { JuthooriTopBar(title = s.familyCardTitle, onBack = onBack) },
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
            if (previewBitmap != null) {
                Image(
                    bitmap = previewBitmap!!.asImageBitmap(),
                    contentDescription = s.familyCardTitle,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .clip(MaterialTheme.shapes.large),
                    contentScale = ContentScale.Fit
                )
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(FamilyCardTemplate.entries) { tpl ->
                    val label = when (tpl) {
                        FamilyCardTemplate.ROYAL_EMERALD -> if (s.isArabic) "الزمردي الملكي" else "Royal Emerald"
                        FamilyCardTemplate.HERITAGE_PARCHMENT -> if (s.isArabic) "التراثي الفاتح" else "Heritage Ivory"
                        FamilyCardTemplate.DEEP_NAVY -> if (s.isArabic) "الكحلي الفاخر" else "Deep Navy"
                    }
                    FilterChip(
                        selected = template == tpl,
                        onClick = { template = tpl },
                        label = { Text(label) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "#075B40" to (if (s.isArabic) "أخضر الغابة" else "Forest"),
                    "#14845B" to (if (s.isArabic) "زمردي" else "Emerald"),
                    "#123342" to (if (s.isArabic) "أزرق داكن" else "Midnight")
                ).forEach { (hex, label) ->
                    val parsed = AndroidColor.parseColor(hex)
                    FilterChip(
                        selected = customPrimary == parsed,
                        onClick = { customPrimary = parsed },
                        label = { Text(label) }
                    )
                }
            }

            OutlinedTextField(
                value = motto,
                onValueChange = { motto = it },
                label = { Text(s.motto) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = branchName,
                onValueChange = { branchName = it },
                label = { Text(s.branchName) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExportFormat.entries.forEach { fmt ->
                    val label = when (fmt) {
                        ExportFormat.PNG -> s.exportPng
                        ExportFormat.JPG -> s.exportJpg
                        ExportFormat.PDF -> s.exportPdf
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                val uri = withContext(Dispatchers.IO) {
                                    ExportEngine.exportCardToFile(context, spec, fmt, s.isArabic)
                                }
                                ExportEngine.shareExportedUri(context, uri, fmt, spec.familyName)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_card_${fmt.name.lowercase()}")
                    ) {
                        Text(label, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun ExportTreeScreen(
    activeFamily: FamilyTree?,
    members: List<FamilyMember>,
    relationships: List<FamilyRelationship>,
    branches: List<FamilyBranch>,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val s = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var scopeChoice by remember { mutableStateOf(ExportScope.ENTIRE_TREE) }
    var selectedBranch by remember(branches) { mutableStateOf(branches.firstOrNull()?.branchName ?: "") }
    var selectedGen by remember { mutableIntStateOf(0) }
    var layoutType by remember { mutableStateOf(ExportLayoutType.LANDSCAPE) }
    var darkExport by remember { mutableStateOf(false) }

    val filteredMembers = remember(members, relationships, scopeChoice, selectedBranch, selectedGen) {
        when (scopeChoice) {
            ExportScope.ENTIRE_TREE -> members
            ExportScope.BRANCH -> if (selectedBranch.isBlank()) members else members.filter { it.branchName == selectedBranch }
            ExportScope.GENERATION -> {
                val layout = TreeLayoutEngine.computeLayout(members, relationships)
                val allowedIds = layout.nodes.filter { it.generation == selectedGen }.map { it.member.id }.toSet()
                members.filter { it.id in allowedIds }.ifEmpty { members }
            }
        }
    }

    val filteredIds = remember(filteredMembers) { filteredMembers.map { it.id }.toSet() }
    val filteredRels = remember(relationships, filteredIds) {
        relationships.filter { it.sourceMemberId in filteredIds && it.targetMemberId in filteredIds }
    }

    val previewBitmap by produceState<Bitmap?>(initialValue = null, activeFamily, filteredMembers, filteredRels, layoutType, darkExport, s.isArabic) {
        value = if (activeFamily != null && filteredMembers.isNotEmpty()) {
            withContext(Dispatchers.Default) {
                ExportEngine.renderFamilyTreeBitmap(
                    context = context,
                    family = activeFamily,
                    members = filteredMembers,
                    relationships = filteredRels,
                    layoutType = layoutType,
                    isArabic = s.isArabic,
                    darkMode = darkExport
                )
            }
        } else null
    }

    Scaffold(
        topBar = { JuthooriTopBar(title = s.exportTitle, subtitle = activeFamily?.treeTitle, onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        if (activeFamily == null || members.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(innerPadding).padding(24.dp), contentAlignment = Alignment.Center) {
                EmptyStateCard(icon = Icons.Default.Download, title = s.noTreeTitle, subtitle = s.noTreeSubtitle)
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (previewBitmap != null) {
                ElevatedCard(shape = MaterialTheme.shapes.large) {
                    Image(
                        bitmap = previewBitmap!!.asImageBitmap(),
                        contentDescription = s.exportTitle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(230.dp),
                        contentScale = ContentScale.Fit
                    )
                }
            }

            // Scope
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ExportScope.entries) { sc ->
                    val lbl = when (sc) {
                        ExportScope.ENTIRE_TREE -> s.scopeEntireTree
                        ExportScope.BRANCH -> s.scopeBranch
                        ExportScope.GENERATION -> s.scopeGeneration
                    }
                    FilterChip(selected = scopeChoice == sc, onClick = { scopeChoice = sc }, label = { Text(lbl) })
                }
            }

            if (scopeChoice == ExportScope.BRANCH && branches.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(branches) { b ->
                        FilterChip(
                            selected = selectedBranch == b.branchName,
                            onClick = { selectedBranch = b.branchName },
                            label = { Text(b.branchName) }
                        )
                    }
                }
            } else if (scopeChoice == ExportScope.GENERATION) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items((0..4).toList()) { g ->
                        FilterChip(
                            selected = selectedGen == g,
                            onClick = { selectedGen = g },
                            label = { Text("${s.generationsCount} ${g + 1}") }
                        )
                    }
                }
            }

            // Layout options
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ExportLayoutType.entries) { lt ->
                    val lbl = when (lt) {
                        ExportLayoutType.PORTRAIT -> s.layoutPortrait
                        ExportLayoutType.LANDSCAPE -> s.layoutLandscape
                        ExportLayoutType.POSTER -> s.layoutPoster
                        ExportLayoutType.MULTI_PAGE -> s.layoutMultiPage
                    }
                    FilterChip(selected = layoutType == lt, onClick = { layoutType = lt }, label = { Text(lbl) })
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(s.darkTreeMode, style = MaterialTheme.typography.bodyLarge)
                Switch(checked = darkExport, onCheckedChange = { darkExport = it })
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExportFormat.entries.forEach { fmt ->
                    val label = when (fmt) {
                        ExportFormat.PNG -> s.exportPng
                        ExportFormat.JPG -> s.exportJpg
                        ExportFormat.PDF -> s.exportPdf
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                val uri = withContext(Dispatchers.IO) {
                                    ExportEngine.exportTreeToFile(
                                        context, activeFamily, filteredMembers, filteredRels, fmt, layoutType, s.isArabic, darkExport
                                    )
                                }
                                Toast.makeText(context, activeFamily.treeTitle, Toast.LENGTH_SHORT).show()
                                ExportEngine.shareExportedUri(context, uri, fmt, activeFamily.treeTitle)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_tree_${fmt.name.lowercase()}")
                    ) {
                        Text(label, maxLines = 1)
                    }
                }
            }
        }
    }
}
