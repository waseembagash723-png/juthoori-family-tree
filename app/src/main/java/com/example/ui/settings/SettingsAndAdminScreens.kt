package com.example.ui.settings

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.AppThemeMode
import com.example.core.i18n.LocalStrings
import com.example.core.model.*
import com.example.core.util.ImageCompressor
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.JuthooriLogoMark
import com.example.ui.components.JuthooriTopBar
import com.example.ui.components.MemberAvatar
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.SoftGold
import kotlinx.coroutines.launch

private const val ADMIN_EMAIL = "english775128519@gmail.com"

@Composable
fun SettingsScreen(
    userProfile: UserProfile?,
    userEmail: String?,
    currentLanguage: AppLanguage,
    currentThemeMode: AppThemeMode,
    onLanguageSelected: (AppLanguage) -> Unit,
    onThemeSelected: (AppThemeMode) -> Unit,
    onOpenProfile: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    onOpenHelp: () -> Unit,
    onOpenAdmin: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit
) {
    val s = LocalStrings.current
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    val isAdminUser = userEmail.equals(ADMIN_EMAIL, ignoreCase = true)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("settings_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // User Summary Card
        item {
            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenProfile)
                    .testTag("settings_profile_card"),
                shape = MaterialTheme.shapes.large
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    MemberAvatar(
                        fullName = userProfile?.displayName ?: s.appName,
                        photoUrl = userProfile?.photoUrl,
                        gender = MemberGender.MALE,
                        size = 56.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = userProfile?.displayName ?: s.appName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = userEmail ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = s.edit)
                }
            }
        }

        // Language Toggle
        item {
            ElevatedCard(shape = MaterialTheme.shapes.large) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(s.settingsLanguage, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = currentLanguage == AppLanguage.ARABIC,
                            onClick = { onLanguageSelected(AppLanguage.ARABIC) },
                            label = { Text(s.arabicLabel) },
                            modifier = Modifier.weight(1f).testTag("settings_lang_ar")
                        )
                        FilterChip(
                            selected = currentLanguage == AppLanguage.ENGLISH,
                            onClick = { onLanguageSelected(AppLanguage.ENGLISH) },
                            label = { Text(s.englishLabel) },
                            modifier = Modifier.weight(1f).testTag("settings_lang_en")
                        )
                    }
                }
            }
        }

        // Theme Toggle
        item {
            ElevatedCard(shape = MaterialTheme.shapes.large) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(s.settingsTheme, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            AppThemeMode.SYSTEM to s.themeSystem,
                            AppThemeMode.LIGHT to s.themeLight,
                            AppThemeMode.DARK to s.themeDark
                        ).forEach { (mode, label) ->
                            FilterChip(
                                selected = currentThemeMode == mode,
                                onClick = { onThemeSelected(mode) },
                                label = { Text(label, maxLines = 1) },
                                modifier = Modifier.weight(1f).testTag("settings_theme_${mode.code}")
                            )
                        }
                    }
                }
            }
        }

        // Settings Menu Rows
        item {
            ElevatedCard(shape = MaterialTheme.shapes.large) {
                Column {
                    SettingsNavRow(Icons.Default.Security, s.settingsPrivacy, "settings_privacy_row", onOpenPrivacy)
                    HorizontalDivider()
                    SettingsNavRow(Icons.Default.CloudDownload, s.settingsBackup, "settings_backup_row", onOpenBackup)
                    HorizontalDivider()
                    SettingsNavRow(Icons.Default.Notifications, s.notificationsTitle, "settings_notifications_row", onOpenNotifications)
                    HorizontalDivider()
                    SettingsNavRow(Icons.Default.WorkspacePremium, s.settingsSubscriptions, "settings_subs_row", onOpenSubscriptions)
                    HorizontalDivider()
                    SettingsNavRow(Icons.Default.SupportAgent, s.settingsHelp, "settings_help_row", onOpenHelp)
                    HorizontalDivider()
                    SettingsNavRow(Icons.Default.Info, if (s.isArabic) "عن تطبيق جذوري" else "About Juthoori", "settings_about_row") {
                        showAboutDialog = true
                    }
                    if (isAdminUser) {
                        HorizontalDivider()
                        SettingsNavRow(Icons.Default.AdminPanelSettings, s.settingsAdmin, "settings_admin_row", onOpenAdmin)
                    }
                }
            }
        }

        // Sign Out & Account Deletion
        item {
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_sign_out_button")
            ) {
                Icon(Icons.Default.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(s.signOut)
            }
        }

        item {
            TextButton(
                onClick = { showDeleteConfirm = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_delete_account_button")
            ) {
                Text(
                    text = if (s.isArabic) "حذف الحساب وبياناتي" else "Delete Account & Data",
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(s.confirmDelete) },
            text = {
                Text(
                    if (s.isArabic) "هل أنت متأكد من حذف ملفك الشخصي وبيانات حسابك من التطبيق؟"
                    else "Are you sure you want to permanently delete your profile and account data?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text(s.delete) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text(s.cancel) }
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            icon = { JuthooriLogoMark(size = 56.dp) },
            title = { Text("${s.appName} — ${s.appTagline}") },
            text = { Text("${s.slogan}\n\nv1.0") },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) { Text(s.cancel) }
            }
        )
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    tag: String,
    onClick: () -> Unit
) {
    ListItem(
        headlineContent = { Text(title) },
        leadingContent = { Icon(icon, contentDescription = null, tint = ForestGreen) },
        trailingContent = { Icon(Icons.Default.ChevronRight, contentDescription = null) },
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag(tag)
    )
}

@Composable
fun UserProfileScreen(
    userProfile: UserProfile?,
    privateInfo: PrivateUserInfo?,
    onBack: () -> Unit,
    onSaveProfile: (displayName: String, photoUrl: String?, phone: String?, country: String?) -> Unit
) {
    BackHandler(onBack = onBack)
    val s = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var displayName by remember(userProfile) { mutableStateOf(userProfile?.displayName ?: "") }
    var photoUrl by remember(userProfile) { mutableStateOf(userProfile?.photoUrl) }
    var phone by remember(privateInfo) { mutableStateOf(privateInfo?.phone ?: "") }
    var country by remember(privateInfo) { mutableStateOf(privateInfo?.country ?: "") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                photoUrl = ImageCompressor.compressUriToDataUrl(context, uri)
            }
        }
    }

    Scaffold(
        topBar = { JuthooriTopBar(title = s.settingsProfile, onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background
    ) { p ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(p)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            MemberAvatar(
                fullName = displayName.ifBlank { s.appName },
                photoUrl = photoUrl,
                gender = MemberGender.MALE,
                size = 88.dp
            )
            OutlinedButton(
                onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            ) {
                Icon(Icons.Default.AddAPhoto, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(s.selectPhoto)
            }

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text(s.fullName) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("profile_name_input")
            )
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text(if (s.isArabic) "رقم الهاتف" else "Phone") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = country,
                onValueChange = { country = it },
                label = { Text(if (s.isArabic) "الدولة" else "Country") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    if (displayName.isNotBlank()) {
                        onSaveProfile(displayName.trim(), photoUrl, phone.trim(), country.trim())
                        onBack()
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("profile_save_button")
            ) {
                Text(s.save)
            }
        }
    }
}

@Composable
fun PrivacySettingsScreen(
    privateInfo: PrivateUserInfo?,
    onBack: () -> Unit,
    onUpdatePrivacy: (hideBirthDates: Boolean, hideLocations: Boolean, protectChildren: Boolean) -> Unit
) {
    BackHandler(onBack = onBack)
    val s = LocalStrings.current
    var hideBirth by remember(privateInfo) { mutableStateOf(privateInfo?.privacyHideBirthDates ?: false) }
    var hideLoc by remember(privateInfo) { mutableStateOf(privateInfo?.privacyHideLocations ?: false) }
    var protectChildren by remember(privateInfo) { mutableStateOf(privateInfo?.privacyProtectChildren ?: true) }

    Scaffold(
        topBar = { JuthooriTopBar(title = s.settingsPrivacy, onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background
    ) { p ->
        Column(
            modifier = Modifier.fillMaxSize().padding(p).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PrivacySwitchCard(s.protectChildrenLabel, protectChildren) {
                protectChildren = it
                onUpdatePrivacy(hideBirth, hideLoc, protectChildren)
            }
            PrivacySwitchCard(s.hideBirthDatesLabel, hideBirth) {
                hideBirth = it
                onUpdatePrivacy(hideBirth, hideLoc, protectChildren)
            }
            PrivacySwitchCard(s.hideLocationsLabel, hideLoc) {
                hideLoc = it
                onUpdatePrivacy(hideBirth, hideLoc, protectChildren)
            }
        }
    }
}

@Composable
private fun PrivacySwitchCard(label: String, checked: Boolean, onChanged: (Boolean) -> Unit) {
    ElevatedCard(shape = MaterialTheme.shapes.medium) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Switch(checked = checked, onCheckedChange = onChanged)
        }
    }
}

@Composable
fun BackupRestoreScreen(
    activeFamily: FamilyTree?,
    isBusy: Boolean,
    onBack: () -> Unit,
    onExportJson: () -> String?,
    onRestoreJson: (String) -> Unit
) {
    BackHandler(onBack = onBack)
    val s = LocalStrings.current
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    var exportedJson by remember { mutableStateOf("") }
    var restoreInput by remember { mutableStateOf("") }

    Scaffold(
        topBar = { JuthooriTopBar(title = s.settingsBackup, subtitle = activeFamily?.treeTitle, onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background
    ) { p ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(p)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Button(
                onClick = {
                    exportedJson = onExportJson() ?: ""
                },
                enabled = activeFamily != null,
                modifier = Modifier.fillMaxWidth().testTag("generate_backup_json_button")
            ) {
                Icon(Icons.Default.CloudDownload, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(s.exportBackupJson)
            }

            if (exportedJson.isNotBlank()) {
                OutlinedTextField(
                    value = exportedJson,
                    onValueChange = {},
                    readOnly = true,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { clipboard.setText(AnnotatedString(exportedJson)) },
                        modifier = Modifier.weight(1f)
                    ) { Text(if (s.isArabic) "نسخ" else "Copy") }
                    Button(
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, exportedJson)
                            }
                            context.startActivity(Intent.createChooser(send, s.exportBackupJson))
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text(s.shareLink) }
                }
            }

            HorizontalDivider()

            OutlinedTextField(
                value = restoreInput,
                onValueChange = { restoreInput = it },
                label = { Text(s.restoreBackupJson) },
                minLines = 5,
                maxLines = 10,
                modifier = Modifier.fillMaxWidth().testTag("restore_backup_json_input")
            )
            Button(
                onClick = { onRestoreJson(restoreInput) },
                enabled = !isBusy && restoreInput.isNotBlank(),
                modifier = Modifier.fillMaxWidth().testTag("restore_backup_button")
            ) {
                Text(s.restoreBackupJson)
            }
        }
    }
}

@Composable
fun NotificationsScreen(
    notifications: List<AppNotification>,
    onBack: () -> Unit,
    onMarkRead: (String) -> Unit
) {
    BackHandler(onBack = onBack)
    val s = LocalStrings.current

    Scaffold(
        topBar = { JuthooriTopBar(title = s.notificationsTitle, onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background
    ) { p ->
        if (notifications.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(p).padding(24.dp), contentAlignment = Alignment.Center) {
                EmptyStateCard(
                    icon = Icons.Default.NotificationsNone,
                    title = s.notificationsTitle,
                    subtitle = if (s.isArabic) "لا توجد إشعارات جديدة حالياً." else "You have no notifications yet."
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(p).padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(notifications.sortedByDescending { it.createdAt?.seconds ?: 0L }, key = { it.id }) { n ->
                    ElevatedCard(
                        modifier = Modifier.fillMaxWidth().clickable { onMarkRead(n.id) },
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.elevatedCardColors(
                            containerColor = if (n.readFlag) MaterialTheme.colorScheme.surface
                            else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                        )
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(n.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(n.body, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SubscriptionPlansScreen(
    currentTier: SubscriptionTier,
    onBack: () -> Unit,
    onSelectTierPreview: (SubscriptionTier) -> Unit
) {
    BackHandler(onBack = onBack)
    val s = LocalStrings.current

    Scaffold(
        topBar = { JuthooriTopBar(title = s.settingsSubscriptions, onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background
    ) { p ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(p)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val plans = listOf(
                Triple(
                    SubscriptionTier.FREE,
                    s.freePlan,
                    if (s.isArabic) "• شجرة عائلة كاملة\n• حساب صلة القرابة\n• تصدير أساسي والنسخ السحابي"
                    else "• Full family tree\n• Relationship calculator\n• Basic export & cloud sync"
                ),
                Triple(
                    SubscriptionTier.PREMIUM,
                    s.premiumPlan,
                    if (s.isArabic) "• عدة أشجار عائلة\n• تصدير PDF عالي الدقة وبطاقات مخصصة\n• أرشيف ذكريات موسع"
                    else "• Multiple trees\n• HD Poster PDF & custom cards\n• Expanded heritage archive"
                ),
                Triple(
                    SubscriptionTier.FAMILY,
                    s.familyPlan,
                    if (s.isArabic) "• إدارة متعددة للفروع والقبائل\n• صلاحيات متقدمة وطلبات اعتماد\n• دعم مخصص للعائلة"
                    else "• Multi-branch & clan management\n• Advanced admin approval queues\n• Family priority support"
                )
            )
            plans.forEach { (tier, title, features) ->
                val selected = currentTier == tier
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            if (selected) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ForestGreen)
                            }
                        }
                        Text(features, style = MaterialTheme.typography.bodyMedium)
                        Button(
                            onClick = { onSelectTierPreview(tier) },
                            enabled = !selected
                        ) {
                            Text(if (selected) (if (s.isArabic) "الباقة الحالية" else "Current Plan") else s.save)
                        }
                    }
                }
            }
            Text(
                text = if (s.isArabic)
                    "ملاحظة: يتم حفظ تفضيل الباقة في ملفك الشخصي؛ تتطلب المدفوعات الفعلية ربط منتجات Google Play Billing."
                else
                    "Note: Plan preference is saved to your profile; live purchases require Google Play Billing SKU configuration.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun HelpSupportScreen(
    supportRequests: List<SupportRequest>,
    isBusy: Boolean,
    onBack: () -> Unit,
    onSubmit: (String, String) -> Unit
) {
    BackHandler(onBack = onBack)
    val s = LocalStrings.current
    var subject by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }

    Scaffold(
        topBar = { JuthooriTopBar(title = s.settingsHelp, onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background
    ) { p ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(p).padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text(if (s.isArabic) "الموضوع" else "Subject") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("support_subject_input")
                )
            }
            item {
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text(if (s.isArabic) "الرسالة" else "Message") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("support_message_input")
                )
            }
            item {
                Button(
                    onClick = {
                        if (subject.isNotBlank() && message.isNotBlank()) {
                            onSubmit(subject, message)
                            subject = ""
                            message = ""
                        }
                    },
                    enabled = !isBusy && subject.isNotBlank() && message.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().testTag("support_submit_button")
                ) {
                    Text(s.supportSubmit)
                }
            }
            items(supportRequests, key = { it.id }) { req ->
                ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(req.subject, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(req.message, style = MaterialTheme.typography.bodySmall)
                        Text(req.status, style = MaterialTheme.typography.labelSmall, color = SoftGold)
                    }
                }
            }
        }
    }
}

@Composable
fun AdminDashboardScreen(
    families: List<FamilyTree>,
    members: List<FamilyMember>,
    memories: List<FamilyMemory>,
    supportRequests: List<SupportRequest>,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val s = LocalStrings.current

    Scaffold(
        topBar = { JuthooriTopBar(title = s.settingsAdmin, onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background
    ) { p ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(p).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedCard(
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, SoftGold)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(s.settingsAdmin, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("${s.switchTree}: ${families.size}")
                        Text("${s.totalMembers}: ${members.size}")
                        Text("${s.memoriesCount}: ${memories.size}")
                        Text("${s.settingsHelp}: ${supportRequests.size}")
                    }
                }
            }
            items(supportRequests, key = { it.id }) { req ->
                ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(req.subject, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(req.userEmail ?: req.userId, style = MaterialTheme.typography.labelSmall)
                        Text(req.message, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
