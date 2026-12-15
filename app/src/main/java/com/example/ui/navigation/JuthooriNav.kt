package com.example.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.core.ads.AdDisplayController
import com.example.core.i18n.AppLanguage
import com.example.core.i18n.AppThemeMode
import com.example.core.i18n.LocalStrings
import com.example.core.model.*
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.components.SponsoredHalfScreenAdSheet
import com.example.ui.dashboard.CreateFamilyTreeScreen
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.dashboard.SmartSearchScreen
import com.example.ui.memories.AddEventScreen
import com.example.ui.memories.AddMemoryScreen
import com.example.ui.memories.EventsCalendarScreen
import com.example.ui.memories.MemoriesScreen
import com.example.ui.members.MemberFormScreen
import com.example.ui.members.MemberProfileScreen
import com.example.ui.members.MembersDirectoryScreen
import com.example.ui.members.RelationshipCalculatorScreen
import com.example.ui.settings.*
import com.example.ui.sharing.BranchesAndRolesScreen
import com.example.ui.sharing.ExportTreeScreen
import com.example.ui.sharing.FamilyCardScreen
import com.example.ui.sharing.InvitationsScreen
import com.example.ui.tree.FamilyTreeScreen
import com.example.ui.viewmodel.JuthooriViewModel

object Routes {
    const val HOME = "home"
    const val TREE = "tree"
    const val MEMBERS = "members"
    const val MEMORIES = "memories"
    const val SETTINGS = "settings"

    const val CREATE_TREE = "create_tree"
    const val SMART_SEARCH = "smart_search"
    const val MEMBER_PROFILE = "member_profile/{memberId}"
    const val MEMBER_FORM = "member_form"
    const val RELATIONSHIP_CALC = "relationship_calc"
    const val ADD_MEMORY = "add_memory"
    const val EVENTS_CALENDAR = "events_calendar"
    const val ADD_EVENT = "add_event"
    const val INVITATIONS = "invitations"
    const val BRANCHES_ROLES = "branches_roles"
    const val FAMILY_CARD = "family_card"
    const val EXPORT_TREE = "export_tree"
    const val PROFILE = "profile"
    const val PRIVACY = "privacy"
    const val BACKUP = "backup"
    const val NOTIFICATIONS = "notifications"
    const val SUBSCRIPTIONS = "subscriptions"
    const val HELP = "help"
    const val ADMIN = "admin"
}

@Composable
fun JuthooriMainNav(
    viewModel: JuthooriViewModel,
    currentLanguage: AppLanguage,
    currentThemeMode: AppThemeMode,
    pendingDeepLinkCode: String?,
    onConsumeDeepLink: () -> Unit,
    onLanguageSelected: (AppLanguage) -> Unit,
    onThemeSelected: (AppThemeMode) -> Unit
) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val pendingOps by viewModel.pendingSyncOps.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val privateInfo by viewModel.privateInfo.collectAsStateWithLifecycle()
    val familiesState by viewModel.familiesState.collectAsStateWithLifecycle()
    val activeFamily by viewModel.activeFamily.collectAsStateWithLifecycle()
    val membersState by viewModel.membersState.collectAsStateWithLifecycle()
    val relationships by viewModel.relationships.collectAsStateWithLifecycle()
    val branches by viewModel.branches.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val events by viewModel.events.collectAsStateWithLifecycle()
    val approvals by viewModel.approvals.collectAsStateWithLifecycle()
    val activityLogs by viewModel.activityLogs.collectAsStateWithLifecycle()
    val invitations by viewModel.invitations.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val supportRequests by viewModel.supportRequests.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()

    val families = (familiesState as? UiState.Success)?.data ?: emptyList()
    val members = (membersState as? UiState.Success)?.data ?: emptyList()
    val currentUid = viewModel.currentUserUid()

    var focusedTreeMemberId by remember { mutableStateOf<String?>(null) }
    var isTreeFullScreen by remember { mutableStateOf(false) }
    var ancestorsOnlyFilter by remember { mutableStateOf(false) }
    var photosOnlyMemoryFilter by remember { mutableStateOf(false) }

    val adController = remember { AdDisplayController() }
    val showHalfSheetAd by adController.showHalfSheetAd.collectAsStateWithLifecycle()

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusBanner()
        }
    }

    LaunchedEffect(pendingDeepLinkCode) {
        if (!pendingDeepLinkCode.isNullOrBlank()) {
            navController.navigate("${Routes.INVITATIONS}?code=${Uri.encode(pendingDeepLinkCode)}")
            onConsumeDeepLink()
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.HOME

    val primaryRoutes = setOf(Routes.HOME, Routes.TREE, Routes.MEMBERS, Routes.MEMORIES, Routes.SETTINGS)
    val showChrome = currentRoute in primaryRoutes && !isTreeFullScreen

    val navItems = listOf(
        Triple(Routes.HOME, s.navHome, Icons.Default.Home),
        Triple(Routes.TREE, s.navTree, Icons.Default.AccountTree),
        Triple(Routes.MEMBERS, s.navMembers, Icons.Default.Groups),
        Triple(Routes.MEMORIES, s.navMemories, Icons.Default.PhotoLibrary),
        Triple(Routes.SETTINGS, s.navSettings, Icons.Default.Settings)
    )

    fun switchPrimaryTab(route: String) {
        if (route == Routes.MEMBERS) ancestorsOnlyFilter = false
        if (route == Routes.MEMORIES) photosOnlyMemoryFilter = false
        isTreeFullScreen = false
        if (route != currentRoute) {
            adController.onTabTransition(route)
        }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (showChrome && !useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        navItems.forEach { (route, label, icon) ->
                            val selected = currentRoute == route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { switchPrimaryTab(route) },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label, maxLines = 1) },
                                modifier = Modifier.testTag("bottom_nav_$route")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showChrome && useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        navItems.forEach { (route, label, icon) ->
                            val selected = currentRoute == route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { switchPrimaryTab(route) },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label, maxLines = 1) },
                                modifier = Modifier.testTag("rail_nav_$route")
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    OfflineStatusBanner(isOnline = isOnline, pendingCount = pendingOps.size)

                    NavHost(
                        navController = navController,
                        startDestination = Routes.HOME,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) {
                        composable(Routes.HOME) {
                            DashboardScreen(
                                userProfile = userProfile,
                                familiesState = familiesState,
                                activeFamily = activeFamily,
                                membersState = membersState,
                                branches = branches,
                                memories = memories,
                                events = events,
                                activityLogs = activityLogs,
                                unreadNotificationsCount = notifications.count { !it.readFlag },
                                isOnline = isOnline,
                                showSponsoredAd = adController.shouldShowInlineSlot(AdDisplayController.SLOT_HOME),
                                onAdImpression = { adController.recordInlineImpression() },
                                onSelectFamily = { viewModel.selectFamily(it) },
                                onOpenCreateTree = { navController.navigate(Routes.CREATE_TREE) },
                                onOpenJoinInvite = { navController.navigate(Routes.INVITATIONS) },
                                onOpenTree = { switchPrimaryTab(Routes.TREE) },
                                onOpenMembers = { switchPrimaryTab(Routes.MEMBERS) },
                                onOpenAddMember = { navController.navigate(Routes.MEMBER_FORM) },
                                onOpenAncestors = {
                                    ancestorsOnlyFilter = true
                                    navController.navigate(Routes.MEMBERS)
                                },
                                onOpenMemories = { switchPrimaryTab(Routes.MEMORIES) },
                                onOpenPhotos = {
                                    photosOnlyMemoryFilter = true
                                    navController.navigate(Routes.MEMORIES)
                                },
                                onOpenEvents = { navController.navigate(Routes.EVENTS_CALENDAR) },
                                onOpenInvitations = { navController.navigate(Routes.INVITATIONS) },
                                onOpenSmartSearch = { navController.navigate(Routes.SMART_SEARCH) },
                                onOpenFamilyCard = { navController.navigate(Routes.FAMILY_CARD) },
                                onOpenExportTree = { navController.navigate(Routes.EXPORT_TREE) },
                                onOpenBranchesRoles = { navController.navigate(Routes.BRANCHES_ROLES) },
                                onOpenNotifications = { navController.navigate(Routes.NOTIFICATIONS) },
                                onOpenSettings = { switchPrimaryTab(Routes.SETTINGS) },
                                onOpenProfile = { navController.navigate(Routes.PROFILE) }
                            )
                        }

                        composable(Routes.TREE) {
                            FamilyTreeScreen(
                                activeFamily = activeFamily,
                                members = members,
                                relationships = relationships,
                                focusedMemberId = focusedTreeMemberId,
                                onCreateTree = { navController.navigate(Routes.CREATE_TREE) },
                                onOpenMemberProfile = { id -> navController.navigate("member_profile/$id") },
                                onAddMemberRelative = { targetId, relType ->
                                    navController.navigate("${Routes.MEMBER_FORM}?connectTo=$targetId&rel=$relType")
                                },
                                onHowAmIRelated = { targetId ->
                                    navController.navigate("${Routes.RELATIONSHIP_CALC}?target=$targetId")
                                },
                                onExportTree = { navController.navigate(Routes.EXPORT_TREE) },
                                onFullScreenChanged = { isTreeFullScreen = it }
                            )
                        }

                        composable(Routes.MEMBERS) {
                            MembersDirectoryScreen(
                                activeFamily = activeFamily,
                                members = members,
                                relationships = relationships,
                                ancestorsOnlyInit = ancestorsOnlyFilter,
                                onCreateTree = { navController.navigate(Routes.CREATE_TREE) },
                                onAddMember = { navController.navigate(Routes.MEMBER_FORM) },
                                onOpenProfile = { id -> navController.navigate("member_profile/$id") },
                                onOpenInTree = { id ->
                                    focusedTreeMemberId = id
                                    switchPrimaryTab(Routes.TREE)
                                },
                                onOpenRelCalc = { navController.navigate(Routes.RELATIONSHIP_CALC) }
                            )
                        }

                        composable(Routes.MEMORIES) {
                            MemoriesScreen(
                                activeFamily = activeFamily,
                                memories = memories,
                                members = members,
                                initialPhotosTab = photosOnlyMemoryFilter,
                                isOnline = isOnline,
                                showSponsoredAd = adController.shouldShowInlineSlot(AdDisplayController.SLOT_MEMORIES),
                                onAdImpression = { adController.recordInlineImpression() },
                                onCreateTree = { navController.navigate(Routes.CREATE_TREE) },
                                onAddMemory = { navController.navigate(Routes.ADD_MEMORY) },
                                onOpenEvents = { navController.navigate(Routes.EVENTS_CALENDAR) }
                            )
                        }

                        composable(Routes.SETTINGS) {
                            SettingsScreen(
                                userProfile = userProfile,
                                userEmail = viewModel.currentUserEmail(),
                                currentLanguage = currentLanguage,
                                currentThemeMode = currentThemeMode,
                                onLanguageSelected = { lang ->
                                    onLanguageSelected(lang)
                                    viewModel.updateUserProfile(preferredLanguage = lang.code)
                                },
                                onThemeSelected = { mode ->
                                    onThemeSelected(mode)
                                    viewModel.updateUserProfile(themeMode = mode.code)
                                },
                                onOpenProfile = { navController.navigate(Routes.PROFILE) },
                                onOpenPrivacy = { navController.navigate(Routes.PRIVACY) },
                                onOpenBackup = { navController.navigate(Routes.BACKUP) },
                                onOpenNotifications = { navController.navigate(Routes.NOTIFICATIONS) },
                                onOpenSubscriptions = { navController.navigate(Routes.SUBSCRIPTIONS) },
                                onOpenHelp = { navController.navigate(Routes.HELP) },
                                onOpenAdmin = { navController.navigate(Routes.ADMIN) },
                                onSignOut = { viewModel.signOut(context) },
                                onDeleteAccount = { viewModel.deleteAccount(context) {} }
                            )
                        }

                        composable(Routes.CREATE_TREE) {
                            CreateFamilyTreeScreen(
                                isBusy = isBusy,
                                onBack = { navController.popBackStack() },
                                onCreate = { fName, tTitle, tType, oldest, gender, by, bp, dd, dec, photo, desc, motto ->
                                    viewModel.createFamilyTree(
                                        fName, tTitle, tType, oldest, gender, by, bp, dd, dec, photo, desc, motto
                                    ) {
                                        navController.popBackStack()
                                    }
                                }
                            )
                        }

                        composable(Routes.SMART_SEARCH) {
                            SmartSearchScreen(
                                members = members,
                                onBack = { navController.popBackStack() },
                                onOpenProfile = { id -> navController.navigate("member_profile/$id") },
                                onViewInTree = { id ->
                                    focusedTreeMemberId = id
                                    switchPrimaryTab(Routes.TREE)
                                },
                                onCalculateRelationship = { id ->
                                    navController.navigate("${Routes.RELATIONSHIP_CALC}?target=$id")
                                }
                            )
                        }

                        composable(
                            route = Routes.MEMBER_PROFILE,
                            arguments = listOf(navArgument("memberId") { type = NavType.StringType })
                        ) { entry ->
                            val memberId = entry.arguments?.getString("memberId") ?: ""
                            val member = members.firstOrNull { it.id == memberId }
                            MemberProfileScreen(
                                member = member,
                                allMembers = members,
                                relationships = relationships,
                                memories = memories,
                                canEdit = activeFamily?.canEdit(currentUid) == true,
                                isAdmin = activeFamily?.isAdmin(currentUid) == true,
                                onBack = { navController.popBackStack() },
                                onEdit = { navController.navigate("${Routes.MEMBER_FORM}?memberId=$memberId") },
                                onDelete = {
                                    if (member != null) {
                                        viewModel.deleteMember(member) { navController.popBackStack() }
                                    }
                                },
                                onViewInTree = {
                                    focusedTreeMemberId = memberId
                                    switchPrimaryTab(Routes.TREE)
                                },
                                onAddChild = { navController.navigate("${Routes.MEMBER_FORM}?connectTo=$memberId&rel=CHILD") },
                                onAddSpouse = { navController.navigate("${Routes.MEMBER_FORM}?connectTo=$memberId&rel=SPOUSE") },
                                onAddMemory = { navController.navigate(Routes.ADD_MEMORY) },
                                onOpenRelativeProfile = { relId -> navController.navigate("member_profile/$relId") },
                                onHowAmIRelated = { navController.navigate("${Routes.RELATIONSHIP_CALC}?target=$memberId") }
                            )
                        }

                        composable(
                            route = "${Routes.MEMBER_FORM}?memberId={memberId}&connectTo={connectTo}&rel={rel}",
                            arguments = listOf(
                                navArgument("memberId") { type = NavType.StringType; nullable = true; defaultValue = null },
                                navArgument("connectTo") { type = NavType.StringType; nullable = true; defaultValue = null },
                                navArgument("rel") { type = NavType.StringType; nullable = true; defaultValue = null }
                            )
                        ) { entry ->
                            val editId = entry.arguments?.getString("memberId")
                            val connectTo = entry.arguments?.getString("connectTo")
                            val rel = entry.arguments?.getString("rel")
                            val existing = members.firstOrNull { it.id == editId }
                            MemberFormScreen(
                                existingMember = existing,
                                allMembers = members,
                                initialConnectMemberId = connectTo,
                                initialRelationType = rel,
                                isBusy = isBusy,
                                onBack = { navController.popBackStack() },
                                onSave = { m, isEdit, targetId, relType ->
                                    viewModel.saveMember(m, isEdit, targetId, relType) {
                                        navController.popBackStack()
                                    }
                                }
                            )
                        }

                        composable(
                            route = "${Routes.RELATIONSHIP_CALC}?target={target}",
                            arguments = listOf(
                                navArgument("target") { type = NavType.StringType; nullable = true; defaultValue = null }
                            )
                        ) { entry ->
                            RelationshipCalculatorScreen(
                                members = members,
                                relationships = relationships,
                                initialTargetMemberId = entry.arguments?.getString("target"),
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(Routes.ADD_MEMORY) {
                            AddMemoryScreen(
                                members = members,
                                isBusy = isBusy,
                                onBack = { navController.popBackStack() },
                                onSave = { mem -> viewModel.addMemory(mem) { navController.popBackStack() } }
                            )
                        }

                        composable(Routes.EVENTS_CALENDAR) {
                            EventsCalendarScreen(
                                activeFamily = activeFamily,
                                events = events,
                                canEdit = activeFamily?.canEdit(currentUid) == true,
                                onBack = { navController.popBackStack() },
                                onAddEvent = { navController.navigate(Routes.ADD_EVENT) }
                            )
                        }

                        composable(Routes.ADD_EVENT) {
                            AddEventScreen(
                                isBusy = isBusy,
                                onBack = { navController.popBackStack() },
                                onSave = { ev -> viewModel.addEvent(ev) { navController.popBackStack() } }
                            )
                        }

                        composable(
                            route = "${Routes.INVITATIONS}?code={code}",
                            arguments = listOf(
                                navArgument("code") { type = NavType.StringType; nullable = true; defaultValue = null }
                            )
                        ) { entry ->
                            InvitationsScreen(
                                activeFamily = activeFamily,
                                invitations = invitations,
                                isAdmin = activeFamily?.isAdmin(currentUid) == true,
                                initialInviteCode = entry.arguments?.getString("code"),
                                isBusy = isBusy,
                                onBack = { navController.popBackStack() },
                                onCreateInvitation = { role, days, onCreated ->
                                    viewModel.createInvitation(role, days, onCreated)
                                },
                                onAcceptInvitation = { code ->
                                    viewModel.acceptInvitation(code) {
                                        navController.popBackStack()
                                    }
                                },
                                onRevokeInvitation = { code -> viewModel.revokeInvitation(code) }
                            )
                        }

                        composable(Routes.BRANCHES_ROLES) {
                            BranchesAndRolesScreen(
                                activeFamily = activeFamily,
                                branches = branches,
                                approvals = approvals,
                                activityLogs = activityLogs,
                                currentUid = currentUid,
                                onBack = { navController.popBackStack() },
                                onAddBranch = { name, desc -> viewModel.addBranch(name, desc) },
                                onUpdateRole = { uid, role -> viewModel.updateMemberRole(uid, role) },
                                onReviewApproval = { app, approve -> viewModel.reviewApproval(app, approve) }
                            )
                        }

                        composable(Routes.FAMILY_CARD) {
                            FamilyCardScreen(
                                activeFamily = activeFamily,
                                branches = branches,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(Routes.EXPORT_TREE) {
                            ExportTreeScreen(
                                activeFamily = activeFamily,
                                members = members,
                                relationships = relationships,
                                branches = branches,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(Routes.PROFILE) {
                            UserProfileScreen(
                                userProfile = userProfile,
                                privateInfo = privateInfo,
                                onBack = { navController.popBackStack() },
                                onSaveProfile = { name, photo, phone, country ->
                                    viewModel.updateUserProfile(displayName = name, photoUrl = photo)
                                    viewModel.updatePrivateInfo(phone = phone, country = country)
                                }
                            )
                        }

                        composable(Routes.PRIVACY) {
                            PrivacySettingsScreen(
                                privateInfo = privateInfo,
                                onBack = { navController.popBackStack() },
                                onUpdatePrivacy = { hideBirth, hideLoc, protectChildren ->
                                    viewModel.updatePrivateInfo(
                                        hideBirthDates = hideBirth,
                                        hideLocations = hideLoc,
                                        protectChildren = protectChildren
                                    )
                                }
                            )
                        }

                        composable(Routes.BACKUP) {
                            BackupRestoreScreen(
                                activeFamily = activeFamily,
                                isBusy = isBusy,
                                onBack = { navController.popBackStack() },
                                onExportJson = { viewModel.exportBackupJson() },
                                onRestoreJson = { json ->
                                    viewModel.restoreBackupJson(json) { navController.popBackStack() }
                                }
                            )
                        }

                        composable(Routes.NOTIFICATIONS) {
                            NotificationsScreen(
                                notifications = notifications,
                                onBack = { navController.popBackStack() },
                                onMarkRead = { viewModel.markNotificationRead(it) }
                            )
                        }

                        composable(Routes.SUBSCRIPTIONS) {
                            SubscriptionPlansScreen(
                                currentTier = SubscriptionTier.safe(userProfile?.subscriptionTier),
                                onBack = { navController.popBackStack() },
                                onSelectTierPreview = { tier ->
                                    viewModel.updateUserProfile(subscriptionTier = tier.name)
                                }
                            )
                        }

                        composable(Routes.HELP) {
                            HelpSupportScreen(
                                supportRequests = supportRequests,
                                isBusy = isBusy,
                                onBack = { navController.popBackStack() },
                                onSubmit = { sub, msg -> viewModel.submitSupportRequest(sub, msg) {} }
                            )
                        }

                        composable(Routes.ADMIN) {
                            AdminDashboardScreen(
                                families = families,
                                members = members,
                                memories = memories,
                                supportRequests = supportRequests,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }

                    SponsoredHalfScreenAdSheet(
                        visible = showHalfSheetAd,
                        isOnline = isOnline,
                        onDismiss = { adController.dismissHalfSheetAd() }
                    )
                }
            }
        }
    }
}
