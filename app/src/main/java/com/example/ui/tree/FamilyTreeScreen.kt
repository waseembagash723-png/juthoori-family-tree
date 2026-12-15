package com.example.ui.tree

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.core.engine.*
import com.example.core.i18n.LocalStrings
import com.example.core.model.*
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MemberAvatar
import com.example.ui.theme.*
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FamilyTreeScreen(
    activeFamily: FamilyTree?,
    members: List<FamilyMember>,
    relationships: List<FamilyRelationship>,
    focusedMemberId: String?,
    onCreateTree: () -> Unit,
    onOpenMemberProfile: (String) -> Unit,
    onAddMemberRelative: (targetMemberId: String, relationType: String) -> Unit,
    onHowAmIRelated: (String) -> Unit,
    onExportTree: () -> Unit,
    onFullScreenChanged: (Boolean) -> Unit = {}
) {
    val s = LocalStrings.current
    val density = LocalDensity.current

    if (activeFamily == null || members.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            EmptyStateCard(
                icon = Icons.Default.AccountTree,
                title = s.noTreeTitle,
                subtitle = s.noTreeSubtitle,
                actionLabel = if (activeFamily == null) s.createNewTree else s.addMember,
                onAction = {
                    if (activeFamily == null) onCreateTree()
                    else onAddMemberRelative("", "NONE")
                }
            )
        }
        return
    }

    var displayMode by remember { mutableStateOf(TreeDisplayMode.CLASSIC) }
    var generationFilter by remember { mutableStateOf(GenerationFilter.ALL) }
    var collapsedMemberIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedNodeMember by remember { mutableStateOf<FamilyMember?>(null) }
    var isFullScreen by remember { mutableStateOf(false) }
    var isDarkTree by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showSearchBar by remember { mutableStateOf(false) }

    LaunchedEffect(isFullScreen) {
        onFullScreenChanged(isFullScreen)
    }

    val layoutResult = remember(
        members,
        relationships,
        collapsedMemberIds,
        displayMode,
        generationFilter,
        focusedMemberId
    ) {
        TreeLayoutEngine.computeLayout(
            members = members,
            relationships = relationships,
            collapsedMemberIds = collapsedMemberIds,
            displayMode = displayMode,
            generationFilter = generationFilter,
            selectedMemberId = focusedMemberId ?: selectedNodeMember?.id
        )
    }

    var viewportSize by remember { mutableStateOf(IntSize(1080, 1600)) }
    var scale by remember { mutableFloatStateOf(0.85f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    fun fitTreeToScreen() {
        if (viewportSize.width <= 0 || viewportSize.height <= 0) return
        val scaleX = (viewportSize.width * 0.88f) / layoutResult.totalWidth
        val scaleY = (viewportSize.height * 0.78f) / layoutResult.totalHeight
        val targetScale = minOf(scaleX, scaleY).coerceIn(0.35f, 1.4f)
        val centerTreeX = (layoutResult.minX + layoutResult.maxX) / 2f
        val centerTreeY = (layoutResult.minY + layoutResult.maxY) / 2f
        scale = targetScale
        panOffset = Offset(
            x = viewportSize.width / 2f - centerTreeX * targetScale,
            y = viewportSize.height / 2f - centerTreeY * targetScale
        )
    }

    fun centerOnNode(node: TreeNodeLayout) {
        if (viewportSize.width <= 0 || viewportSize.height <= 0) return
        val targetScale = scale.coerceIn(0.75f, 1.3f)
        scale = targetScale
        panOffset = Offset(
            x = viewportSize.width / 2f - node.x * targetScale,
            y = viewportSize.height / 2f - node.y * targetScale
        )
    }

    LaunchedEffect(activeFamily.id, viewportSize) {
        if (viewportSize.width > 0) {
            val target = focusedMemberId?.let { fid -> layoutResult.nodes.firstOrNull { it.member.id == fid } }
            if (target != null) centerOnNode(target) else fitTreeToScreen()
        }
    }

    val matchingNodeIds = remember(searchQuery, layoutResult.nodes) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) emptySet()
        else layoutResult.nodes.filter { it.member.fullName.lowercase().contains(q) }.map { it.member.id }.toSet()
    }

    val canvasBg = if (isDarkTree) DeepNavy else MaterialTheme.colorScheme.background
    val cardBg = if (isDarkTree) DeepForestCard else MaterialTheme.colorScheme.surface
    val cardText = if (isDarkTree) DarkTextPrimary else MaterialTheme.colorScheme.onSurface
    val cardSubText = if (isDarkTree) DarkTextSecondary else MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg)
            .testTag("interactive_tree_container")
    ) {
        // Interactive Pannable & Zoomable Canvas Layer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { viewportSize = it }
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        val oldScale = scale
                        val newScale = (oldScale * zoom).coerceIn(0.30f, 2.6f)
                        val scaleFactor = newScale / oldScale
                        panOffset = Offset(
                            x = centroid.x - (centroid.x - panOffset.x) * scaleFactor + pan.x,
                            y = centroid.y - (centroid.y - panOffset.y) * scaleFactor + pan.y
                        )
                        scale = newScale
                    }
                }
        ) {
            // Draw relationship lines in transformed coordinate space
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        translationX = panOffset.x,
                        translationY = panOffset.y,
                        scaleX = scale,
                        scaleY = scale,
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                    )
            ) {
                val parentLineColor = if (isDarkTree) EmeraldGreen else ForestGreen
                val spouseLineColor = SoftGold
                val siblingEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)

                for (edge in layoutResult.edges) {
                    when (edge.type) {
                        RelationshipType.PARENT_CHILD -> {
                            val path = Path().apply {
                                moveTo(edge.fromX, edge.fromY)
                                if (displayMode == TreeDisplayMode.CLASSIC) {
                                    val midY = (edge.fromY + edge.toY) / 2f
                                    lineTo(edge.fromX, midY)
                                    lineTo(edge.toX, midY)
                                    lineTo(edge.toX, edge.toY)
                                } else {
                                    val ctrlY = (edge.fromY + edge.toY) / 2f
                                    cubicTo(edge.fromX, ctrlY, edge.toX, ctrlY, edge.toX, edge.toY)
                                }
                            }
                            drawPath(
                                path = path,
                                color = parentLineColor.copy(alpha = 0.78f),
                                style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                            )
                        }
                        RelationshipType.SPOUSE -> {
                            drawLine(
                                color = spouseLineColor,
                                start = Offset(edge.fromX, edge.fromY),
                                end = Offset(edge.toX, edge.toY),
                                strokeWidth = 4f,
                                cap = StrokeCap.Round
                            )
                            drawCircle(
                                color = spouseLineColor,
                                radius = 6f,
                                center = Offset((edge.fromX + edge.toX) / 2f, (edge.fromY + edge.toY) / 2f)
                            )
                        }
                        RelationshipType.SIBLING -> {
                            drawLine(
                                color = parentLineColor.copy(alpha = 0.45f),
                                start = Offset(edge.fromX, edge.fromY),
                                end = Offset(edge.toX, edge.toY),
                                strokeWidth = 2.5f,
                                pathEffect = siblingEffect
                            )
                        }
                    }
                }
            }

            // Interactive Member Cards positioned in transformed space
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        translationX = panOffset.x,
                        translationY = panOffset.y,
                        scaleX = scale,
                        scaleY = scale,
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                    )
            ) {
                for (node in layoutResult.nodes) {
                    val isMatched = node.member.id in matchingNodeIds
                    val isSelected = node.member.id == selectedNodeMember?.id || node.member.id == focusedMemberId
                    val widthDp = with(density) { node.width.toDp() }
                    val heightDp = with(density) { node.height.toDp() }

                    TreeMemberNodeCard(
                        node = node,
                        cardBg = cardBg,
                        textColor = cardText,
                        subTextColor = cardSubText,
                        isHighlighted = isMatched || isSelected,
                        onClick = { selectedNodeMember = node.member },
                        onToggleCollapse = {
                            collapsedMemberIds = if (node.isCollapsed) {
                                collapsedMemberIds - node.member.id
                            } else {
                                collapsedMemberIds + node.member.id
                            }
                        },
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (node.x - node.width / 2f).roundToInt(),
                                    (node.y - node.height / 2f).roundToInt()
                                )
                            }
                            .size(widthDp, heightDp)
                    )
                }
            }
        }

        // Top Overlay: Tree Header, Search, Display Mode & Generation Filter
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = if (isDarkTree) DeepForestSurface.copy(alpha = 0.94f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                tonalElevation = 4.dp,
                border = BorderStroke(1.dp, if (isDarkTree) DarkBorder else MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeFamily.treeTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isDarkTree) DarkTextPrimary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${layoutResult.nodes.size} ${s.navMembers}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isDarkTree) DarkTextSecondary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = { showSearchBar = !showSearchBar },
                                modifier = Modifier.testTag("tree_search_toggle")
                            ) {
                                Icon(
                                    Icons.Default.Search,
                                    contentDescription = s.searchInTree,
                                    tint = if (isDarkTree) SoftGold else MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = { isDarkTree = !isDarkTree },
                                modifier = Modifier.testTag("tree_dark_mode_toggle")
                            ) {
                                Icon(
                                    imageVector = if (isDarkTree) Icons.Default.LightMode else Icons.Default.DarkMode,
                                    contentDescription = s.darkTreeMode,
                                    tint = if (isDarkTree) SoftGold else MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = onExportTree,
                                modifier = Modifier.testTag("tree_export_button")
                            ) {
                                Icon(
                                    Icons.Default.PictureAsPdf,
                                    contentDescription = s.exportTree,
                                    tint = if (isDarkTree) SoftGold else MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = { isFullScreen = !isFullScreen },
                                modifier = Modifier.testTag("tree_fullscreen_toggle")
                            ) {
                                Icon(
                                    imageVector = if (isFullScreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                    contentDescription = s.fullScreen,
                                    tint = if (isDarkTree) SoftGold else MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    if (showSearchBar) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { q ->
                                searchQuery = q
                                val firstMatch = layoutResult.nodes.firstOrNull {
                                    it.member.fullName.contains(q.trim(), ignoreCase = true)
                                }
                                if (firstMatch != null && q.trim().length >= 2) {
                                    centerOnNode(firstMatch)
                                }
                            },
                            placeholder = { Text(s.searchInTree) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tree_search_field")
                        )
                    }

                    // Mode & Generation Filter Strip
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = displayMode == TreeDisplayMode.CLASSIC,
                                onClick = { displayMode = TreeDisplayMode.CLASSIC },
                                label = { Text(s.classicTreeMode) },
                                modifier = Modifier.testTag("tree_mode_classic")
                            )
                        }
                        item {
                            FilterChip(
                                selected = displayMode == TreeDisplayMode.NETWORK,
                                onClick = { displayMode = TreeDisplayMode.NETWORK },
                                label = { Text(s.networkTreeMode) },
                                modifier = Modifier.testTag("tree_mode_network")
                            )
                        }
                        val filters = listOf(
                            GenerationFilter.ALL to s.allGenerations,
                            GenerationFilter.GRANDPARENTS to s.genGrandparents,
                            GenerationFilter.PARENTS to s.genParents,
                            GenerationFilter.CHILDREN to s.genChildren,
                            GenerationFilter.GRANDCHILDREN to s.genGrandchildren,
                            GenerationFilter.GREAT_GRANDCHILDREN to s.genGreatGrandchildren
                        )
                        items(filters) { (filter, label) ->
                            FilterChip(
                                selected = generationFilter == filter,
                                onClick = { generationFilter = filter },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }

        // Floating Control Panel (Zoom +, Zoom -, Center, Fit, Expand/Collapse, Add Root/Member)
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = if (isDarkTree) DeepForestSurface.copy(alpha = 0.94f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, if (isDarkTree) DarkBorder else MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                IconButton(
                    onClick = { scale = (scale * 1.22f).coerceAtMost(2.6f) },
                    modifier = Modifier.testTag("tree_zoom_in")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Zoom in")
                }
                IconButton(
                    onClick = { scale = (scale / 1.22f).coerceAtLeast(0.30f) },
                    modifier = Modifier.testTag("tree_zoom_out")
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "Zoom out")
                }
                IconButton(
                    onClick = { fitTreeToScreen() },
                    modifier = Modifier.testTag("tree_fit_screen")
                ) {
                    Icon(Icons.Default.FitScreen, contentDescription = s.fitScreen)
                }
                IconButton(
                    onClick = {
                        val root = layoutResult.nodes.firstOrNull()
                        if (root != null) centerOnNode(root) else fitTreeToScreen()
                    },
                    modifier = Modifier.testTag("tree_center")
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = s.centerTree)
                }
                IconButton(
                    onClick = {
                        collapsedMemberIds = if (collapsedMemberIds.isEmpty()) {
                            layoutResult.nodes.filter { it.hasChildren && it.generation >= 1 }.map { it.member.id }.toSet()
                        } else {
                            emptySet()
                        }
                    },
                    modifier = Modifier.testTag("tree_expand_collapse_all")
                ) {
                    Icon(
                        imageVector = if (collapsedMemberIds.isEmpty()) Icons.Default.UnfoldLess else Icons.Default.UnfoldMore,
                        contentDescription = if (collapsedMemberIds.isEmpty()) s.collapseAll else s.expandAll
                    )
                }
            }
        }
    }

    // Selected Member Quick Action Sheet
    val tapped = selectedNodeMember
    if (tapped != null) {
        ModalBottomSheet(
            onDismissRequest = { selectedNodeMember = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MemberAvatar(tapped.fullName, tapped.photoUrl, tapped.genderEnum(), size = 56.dp, deceased = tapped.deceased)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(tapped.fullName, style = MaterialTheme.typography.titleLarge)
                        val info = listOfNotNull(
                            tapped.branchName,
                            if (!tapped.hideBirthDate) tapped.birthYear?.toString() else null,
                            if (!tapped.hideLocation) tapped.birthPlace else null
                        ).joinToString(" • ")
                        if (info.isNotBlank()) {
                            Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            val id = tapped.id
                            selectedNodeMember = null
                            onOpenMemberProfile(id)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(s.viewProfile)
                    }
                    OutlinedButton(
                        onClick = {
                            val id = tapped.id
                            selectedNodeMember = null
                            onHowAmIRelated(id)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(s.howAmIRelated)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    FilledTonalButton(
                        onClick = {
                            val id = tapped.id
                            selectedNodeMember = null
                            onAddMemberRelative(id, "CHILD")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(s.addChild)
                    }
                    FilledTonalButton(
                        onClick = {
                            val id = tapped.id
                            selectedNodeMember = null
                            onAddMemberRelative(id, "SPOUSE")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(s.addSpouse)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            val id = tapped.id
                            selectedNodeMember = null
                            onAddMemberRelative(id, "PARENT")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(s.addParent)
                    }
                    val hasChildren = relationships.any {
                        it.typeEnum() == RelationshipType.PARENT_CHILD && it.sourceMemberId == tapped.id
                    }
                    if (hasChildren) {
                        OutlinedButton(
                            onClick = {
                                collapsedMemberIds = if (tapped.id in collapsedMemberIds) {
                                    collapsedMemberIds - tapped.id
                                } else {
                                    collapsedMemberIds + tapped.id
                                }
                                selectedNodeMember = null
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (tapped.id in collapsedMemberIds) s.expandAll else s.collapseAll)
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun TreeMemberNodeCard(
    node: TreeNodeLayout,
    cardBg: Color,
    textColor: Color,
    subTextColor: Color,
    isHighlighted: Boolean,
    onClick: () -> Unit,
    onToggleCollapse: () -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalStrings.current
    val member = node.member
    val genderColor = if (member.genderEnum() == MemberGender.MALE) MaleBadge else FemaleBadge
    val borderColor = when {
        isHighlighted -> SoftGold
        else -> genderColor.copy(alpha = 0.7f)
    }

    Surface(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("tree_node_${member.id}"),
        shape = MaterialTheme.shapes.medium,
        color = cardBg,
        border = BorderStroke(if (isHighlighted) 2.5.dp else 1.5.dp, borderColor),
        shadowElevation = if (isHighlighted) 8.dp else 3.dp
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MemberAvatar(
                        fullName = member.fullName,
                        photoUrl = member.photoUrl,
                        gender = member.genderEnum(),
                        size = 34.dp,
                        deceased = member.deceased
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = member.fullName,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = textColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Start
                        )
                        val meta = buildString {
                            append(if (s.isArabic) "ج${node.generation + 1}" else "G${node.generation + 1}")
                            if (!member.hideBirthDate && member.birthYear != null) {
                                append(" • ${member.birthYear}")
                            }
                            if (member.deceased) {
                                append(" • ${if (s.isArabic) "رحمه الله" else "Dec."}")
                            }
                        }
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = subTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (node.hasChildren) {
                Surface(
                    shape = CircleShape,
                    color = if (node.isCollapsed) SoftGold else ForestGreen,
                    contentColor = if (node.isCollapsed) Color(0xFF2B2005) else Color.White,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 2.dp)
                        .clickable(onClick = onToggleCollapse)
                ) {
                    Text(
                        text = if (node.isCollapsed) "+${node.hiddenDescendantsCount}" else "−",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}
