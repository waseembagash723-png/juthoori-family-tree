package com.example.ui.memories

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.core.i18n.JuthooriStrings
import com.example.core.i18n.LocalStrings
import com.example.core.model.*
import com.example.core.util.ImageCompressor
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.JuthooriTopBar
import com.example.ui.components.SponsoredAdCard
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.SoftGold
import kotlinx.coroutines.launch
import java.util.Calendar

@Composable
fun MemoriesScreen(
    activeFamily: FamilyTree?,
    memories: List<FamilyMemory>,
    members: List<FamilyMember>,
    initialPhotosTab: Boolean = false,
    isOnline: Boolean = true,
    showSponsoredAd: Boolean = true,
    onAdImpression: () -> Unit = {},
    onCreateTree: () -> Unit,
    onAddMemory: () -> Unit,
    onOpenEvents: () -> Unit
) {
    val s = LocalStrings.current
    if (activeFamily == null) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            EmptyStateCard(
                icon = Icons.Default.PhotoLibrary,
                title = s.noTreeTitle,
                subtitle = s.noTreeSubtitle,
                actionLabel = s.createNewTree,
                onAction = onCreateTree
            )
        }
        return
    }

    var selectedFilter by remember(initialPhotosTab) {
        mutableStateOf(if (initialPhotosTab) MemoryCategory.HISTORICAL_PHOTO else null)
    }
    var previewMemory by remember { mutableStateOf<FamilyMemory?>(null) }
    val memberById = remember(members) { members.associateBy { it.id } }

    val filtered = remember(memories, selectedFilter) {
        val list = if (selectedFilter == null) memories else memories.filter { it.categoryEnum() == selectedFilter }
        list.sortedByDescending { it.createdAt?.seconds ?: 0L }
    }

    val photoMemories = remember(filtered) {
        filtered.filter { !it.mediaData.isNullOrBlank() && it.mediaTypeEnum() == MediaType.IMAGE }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Hero Archive Banner
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Box(modifier = Modifier.fillMaxWidth().height(112.dp)) {
                Image(
                    painter = painterResource(id = R.drawable.img_memories_archive),
                    contentDescription = s.navMemories,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f))
                )
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = s.navMemories,
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${memories.size} ${s.memoriesCount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SoftGold
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalIconButton(
                            onClick = onOpenEvents,
                            modifier = Modifier.testTag("memories_open_events_button")
                        ) {
                            Icon(Icons.Default.Event, contentDescription = s.familyEvents)
                        }
                        FloatingActionButton(
                            onClick = onAddMemory,
                            containerColor = SoftGold,
                            contentColor = Color(0xFF2B2005),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("memories_add_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = s.addMemory)
                        }
                    }
                }
            }
        }

        // Category Filter Chips
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = selectedFilter == null,
                    onClick = { selectedFilter = null },
                    label = { Text(s.filterAll) },
                    modifier = Modifier.testTag("memory_filter_all")
                )
            }
            items(MemoryCategory.entries) { cat ->
                FilterChip(
                    selected = selectedFilter == cat,
                    onClick = { selectedFilter = if (selectedFilter == cat) null else cat },
                    label = { Text(memoryCategoryLabel(cat, s.isArabic)) },
                    modifier = Modifier.testTag("memory_filter_${cat.name.lowercase()}")
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                EmptyStateCard(
                    icon = Icons.Default.AutoStories,
                    title = s.navMemories,
                    subtitle = if (s.isArabic) "احفظ الصور التاريخية والقصص والوثائق العائلية للأجيال القادمة."
                    else "Preserve historical photos, family stories, and documents for future generations.",
                    actionLabel = s.addMemory,
                    onAction = onAddMemory
                )
            }
        } else if (selectedFilter == MemoryCategory.HISTORICAL_PHOTO && photoMemories.isNotEmpty()) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(150.dp),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(photoMemories, key = { it.id }) { mem ->
                    PhotoGridCard(
                        memory = mem,
                        onClick = { previewMemory = mem }
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("memories_list")
            ) {
                items(filtered, key = { it.id }) { mem ->
                    MemoryFeedCard(
                        memory = mem,
                        memberById = memberById,
                        isArabic = s.isArabic,
                        onClick = { previewMemory = mem }
                    )
                }
                if (showSponsoredAd) {
                    item {
                        SponsoredAdCard(
                            slotTag = "memories",
                            isOnline = isOnline,
                            onImpression = onAdImpression
                        )
                    }
                }
            }
        }
    }

    if (previewMemory != null) {
        MemoryDetailDialog(
            memory = previewMemory!!,
            memberById = memberById,
            s = s,
            onDismiss = { previewMemory = null }
        )
    }
}

@Composable
private fun PhotoGridCard(
    memory: FamilyMemory,
    onClick: () -> Unit
) {
    val bmp = rememberBase64Bitmap(memory.mediaData)
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .height(175.dp)
            .clickable(onClick = onClick)
            .testTag("photo_grid_${memory.id}"),
        shape = MaterialTheme.shapes.medium
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = memory.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(36.dp))
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.58f))
                    .padding(8.dp)
            ) {
                Text(
                    text = memory.title,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MemoryFeedCard(
    memory: FamilyMemory,
    memberById: Map<String, FamilyMember>,
    isArabic: Boolean,
    onClick: () -> Unit
) {
    val bmp = rememberBase64Bitmap(memory.mediaData)
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("memory_card_${memory.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AssistChip(
                    onClick = onClick,
                    label = { Text(memoryCategoryLabel(memory.categoryEnum(), isArabic)) },
                    leadingIcon = {
                        Icon(
                            imageVector = memoryCategoryIcon(memory.categoryEnum()),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
                Text(
                    text = memory.memoryDate ?: "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = memory.title,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(MaterialTheme.shapes.medium),
                    contentScale = ContentScale.Crop
                )
            }

            Text(
                text = memory.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            if (!memory.description.isNullOrBlank()) {
                Text(
                    text = memory.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val taggedNames = memory.relatedMemberIds.mapNotNull { memberById[it]?.fullName }
            if (taggedNames.isNotEmpty()) {
                Text(
                    text = taggedNames.joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = memory.createdByName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!memory.location.isNullOrBlank()) {
                    Text(
                        text = memory.location,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun MemoryDetailDialog(
    memory: FamilyMemory,
    memberById: Map<String, FamilyMember>,
    s: JuthooriStrings,
    onDismiss: () -> Unit
) {
    val bmp = rememberBase64Bitmap(memory.mediaData)
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = memoryCategoryLabel(memory.categoryEnum(), s.isArabic),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = s.cancel)
                    }
                }
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = memory.title,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .clip(MaterialTheme.shapes.medium),
                        contentScale = ContentScale.Crop
                    )
                }
                Text(memory.title, style = MaterialTheme.typography.headlineSmall)
                if (!memory.description.isNullOrBlank()) {
                    Text(memory.description, style = MaterialTheme.typography.bodyMedium)
                }
                val tagged = memory.relatedMemberIds.mapNotNull { memberById[it]?.fullName }
                if (tagged.isNotEmpty()) {
                    Text(
                        text = tagged.joinToString(" • "),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (!memory.location.isNullOrBlank() || !memory.memoryDate.isNullOrBlank()) {
                    Text(
                        text = listOfNotNull(memory.memoryDate, memory.location).joinToString(" — "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun AddMemoryScreen(
    members: List<FamilyMember>,
    isBusy: Boolean,
    onBack: () -> Unit,
    onSave: (FamilyMemory) -> Unit
) {
    BackHandler(onBack = onBack)
    val s = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(MemoryCategory.HISTORICAL_PHOTO) }
    var visibility by remember { mutableStateOf(MemoryVisibility.FAMILY) }
    var memoryDate by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var mediaData by remember { mutableStateOf<String?>(null) }
    var mediaType by remember { mutableStateOf(MediaType.TEXT) }
    var selectedMemberIds by remember { mutableStateOf(setOf<String>()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val compressed = ImageCompressor.compressUriToDataUrl(context, uri, maxDimension = 720, quality = 75)
                if (compressed != null) {
                    mediaData = compressed
                    mediaType = MediaType.IMAGE
                }
            }
        }
    }

    Scaffold(
        topBar = { JuthooriTopBar(title = s.addMemory, onBack = onBack) },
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
                value = title,
                onValueChange = { title = it },
                label = { Text(s.memoryTitle) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_memory_title_input")
            )

            Text(s.memoryCategory, style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(MemoryCategory.entries) { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(memoryCategoryLabel(cat, s.isArabic)) }
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_memory_pick_photo_button")
            ) {
                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(s.selectPhoto)
            }

            val previewBmp = rememberBase64Bitmap(mediaData)
            if (previewBmp != null) {
                Image(
                    bitmap = previewBmp.asImageBitmap(),
                    contentDescription = title,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(MaterialTheme.shapes.medium),
                    contentScale = ContentScale.Crop
                )
            }

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text(s.description) },
                minLines = 3,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_memory_desc_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = memoryDate,
                    onValueChange = { memoryDate = it },
                    label = { Text(s.eventDate) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text(s.eventLocation) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Text(s.visibilityLabel, style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MemoryVisibility.entries.forEach { vis ->
                    val lbl = when (vis) {
                        MemoryVisibility.FAMILY -> if (s.isArabic) "للعائلة" else "Family"
                        MemoryVisibility.ADMINS_ONLY -> if (s.isArabic) "للمديرين" else "Admins"
                        MemoryVisibility.PRIVATE -> if (s.isArabic) "خاص" else "Private"
                    }
                    FilterChip(
                        selected = visibility == vis,
                        onClick = { visibility = vis },
                        label = { Text(lbl) }
                    )
                }
            }

            if (members.isNotEmpty()) {
                Text(
                    text = if (s.isArabic) "الأفراد المرتبطون بالذكرى" else "Related Family Members",
                    style = MaterialTheme.typography.titleSmall
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(members.take(30), key = { it.id }) { m ->
                        val picked = m.id in selectedMemberIds
                        FilterChip(
                            selected = picked,
                            onClick = {
                                selectedMemberIds = if (picked) selectedMemberIds - m.id else selectedMemberIds + m.id
                            },
                            label = { Text(m.fullName) }
                        )
                    }
                }
            }

            if (!errorMsg.isNullOrBlank()) {
                Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = {
                    if (title.isBlank()) {
                        errorMsg = s.validationRequiredName
                    } else {
                        errorMsg = null
                        val resolvedMediaType = when {
                            mediaData != null -> MediaType.IMAGE
                            category == MemoryCategory.VIDEO -> MediaType.VIDEO
                            category == MemoryCategory.AUDIO -> MediaType.AUDIO
                            category == MemoryCategory.DOCUMENT -> MediaType.DOCUMENT
                            else -> MediaType.TEXT
                        }
                        onSave(
                            FamilyMemory(
                                title = title.trim(),
                                description = description.trim().takeIf { it.isNotEmpty() },
                                category = category.name,
                                mediaData = mediaData,
                                mediaType = resolvedMediaType.name,
                                location = location.trim().takeIf { it.isNotEmpty() },
                                memoryDate = memoryDate.trim().takeIf { it.isNotEmpty() },
                                visibility = visibility.name,
                                relatedMemberIds = selectedMemberIds.toList()
                            )
                        )
                    }
                },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("submit_memory_button")
            ) {
                if (isBusy) CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
                else Text(s.save)
            }
        }
    }
}

@Composable
fun EventsCalendarScreen(
    activeFamily: FamilyTree?,
    events: List<FamilyEvent>,
    canEdit: Boolean,
    onBack: () -> Unit,
    onAddEvent: () -> Unit
) {
    BackHandler(onBack = onBack)
    val s = LocalStrings.current
    val cal = remember { Calendar.getInstance() }
    var currentYear by remember { mutableIntStateOf(cal.get(Calendar.YEAR)) }
    var currentMonth by remember { mutableIntStateOf(cal.get(Calendar.MONTH) + 1) } // 1..12

    val monthPrefix = remember(currentYear, currentMonth) {
        String.format("%04d-%02d", currentYear, currentMonth)
    }
    val eventDaysInMonth = remember(events, monthPrefix) {
        events.mapNotNull { ev ->
            if (ev.eventDate.startsWith(monthPrefix) && ev.eventDate.length >= 10) {
                ev.eventDate.substring(8, 10).toIntOrNull()
            } else null
        }.toSet()
    }

    val daysInMonth = remember(currentYear, currentMonth) {
        val c = Calendar.getInstance().apply { set(currentYear, currentMonth - 1, 1) }
        c.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    Scaffold(
        topBar = {
            JuthooriTopBar(
                title = s.familyEvents,
                subtitle = activeFamily?.treeTitle,
                onBack = onBack
            )
        },
        floatingActionButton = {
            if (activeFamily != null && canEdit) {
                FloatingActionButton(
                    onClick = onAddEvent,
                    containerColor = ForestGreen,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("add_event_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = s.addEvent)
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Month Navigator Card
            item {
                ElevatedCard(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    if (currentMonth == 1) {
                                        currentMonth = 12; currentYear--
                                    } else currentMonth--
                                }
                            ) {
                                Icon(Icons.Default.ChevronLeft, contentDescription = null)
                            }
                            Text(
                                text = "$currentYear / ${currentMonth.toString().padStart(2, '0')}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(
                                onClick = {
                                    if (currentMonth == 12) {
                                        currentMonth = 1; currentYear++
                                    } else currentMonth++
                                }
                            ) {
                                Icon(Icons.Default.ChevronRight, contentDescription = null)
                            }
                        }

                        // Compact 7-column calendar days grid
                        val rows = (1..daysInMonth).chunked(7)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (week in rows) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    for (day in week) {
                                        val hasEvent = day in eventDaysInMonth
                                        Surface(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(38.dp),
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (hasEvent) ForestGreen else MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = if (hasEvent) Color.White else MaterialTheme.colorScheme.onSurface
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = day.toString(),
                                                    style = MaterialTheme.typography.labelMedium,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        }
                                    }
                                    repeat(7 - week.size) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = s.upcomingEvents,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            if (events.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Default.EventAvailable,
                        title = s.familyEvents,
                        subtitle = if (s.isArabic) "أضف أعياد الميلاد والاجتماعات العائلية والاحتفالات والتذكيرات."
                        else "Add family birthdays, reunions, weddings, and heritage reminders.",
                        actionLabel = if (canEdit) s.addEvent else null,
                        onAction = if (canEdit) onAddEvent else null
                    )
                }
            } else {
                items(events.sortedBy { it.eventDate }, key = { it.id }) { ev ->
                    ElevatedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("event_card_${ev.id}"),
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(46.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Event, contentDescription = null, tint = ForestGreen)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ev.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = listOfNotNull(
                                        eventTypeLabel(ev.eventTypeEnum(), s.isArabic),
                                        ev.eventDate,
                                        ev.eventTime
                                    ).joinToString(" • "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!ev.location.isNullOrBlank()) {
                                    Text(
                                        text = ev.location,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            if (ev.reminderEnabled) {
                                Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = SoftGold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AddEventScreen(
    isBusy: Boolean,
    onBack: () -> Unit,
    onSave: (FamilyEvent) -> Unit
) {
    BackHandler(onBack = onBack)
    val s = LocalStrings.current

    var title by remember { mutableStateOf("") }
    var eventType by remember { mutableStateOf(EventType.REUNION) }
    var eventDate by remember { mutableStateOf("2026-06-15") }
    var eventTime by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var reminderEnabled by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = { JuthooriTopBar(title = s.addEvent, onBack = onBack) },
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
                value = title,
                onValueChange = { title = it },
                label = { Text(s.eventTitle) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_event_title_input")
            )

            Text(s.eventTypeLabel, style = MaterialTheme.typography.titleSmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(EventType.entries) { et ->
                    FilterChip(
                        selected = eventType == et,
                        onClick = { eventType = et },
                        label = { Text(eventTypeLabel(et, s.isArabic)) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = eventDate,
                    onValueChange = { eventDate = it },
                    label = { Text(s.eventDate) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("add_event_date_input")
                )
                OutlinedTextField(
                    value = eventTime,
                    onValueChange = { eventTime = it },
                    label = { Text(s.eventTime) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = location,
                onValueChange = { location = it },
                label = { Text(s.eventLocation) },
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(s.reminderToggle, style = MaterialTheme.typography.bodyLarge)
                Switch(checked = reminderEnabled, onCheckedChange = { reminderEnabled = it })
            }

            if (!errorMsg.isNullOrBlank()) {
                Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = {
                    if (title.isBlank() || eventDate.trim().length < 4) {
                        errorMsg = s.validationRequiredName
                    } else {
                        errorMsg = null
                        onSave(
                            FamilyEvent(
                                title = title.trim(),
                                eventType = eventType.name,
                                eventDate = eventDate.trim(),
                                eventTime = eventTime.trim().takeIf { it.isNotEmpty() },
                                location = location.trim().takeIf { it.isNotEmpty() },
                                description = description.trim().takeIf { it.isNotEmpty() },
                                reminderEnabled = reminderEnabled
                            )
                        )
                    }
                },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("submit_event_button")
            ) {
                if (isBusy) CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onPrimary)
                else Text(s.save)
            }
        }
    }
}

@Composable
fun rememberBase64Bitmap(dataUrl: String?): Bitmap? = remember(dataUrl) {
    if (!dataUrl.isNullOrBlank() && dataUrl.startsWith("data:image")) {
        try {
            val base64Part = dataUrl.substringAfter("base64,", "")
            if (base64Part.isNotBlank()) {
                val bytes = Base64.decode(base64Part, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } else null
        } catch (_: Exception) {
            null
        }
    } else null
}

private fun memoryCategoryLabel(cat: MemoryCategory, isArabic: Boolean): String = when (cat) {
    MemoryCategory.HISTORICAL_PHOTO -> if (isArabic) "صور تاريخية" else "Photos"
    MemoryCategory.FAMILY_STORY -> if (isArabic) "قصص العائلة" else "Stories"
    MemoryCategory.VIDEO -> if (isArabic) "فيديو" else "Videos"
    MemoryCategory.AUDIO -> if (isArabic) "تسجيلات صوتية" else "Audio"
    MemoryCategory.DOCUMENT -> if (isArabic) "وثائق" else "Documents"
    MemoryCategory.IMPORTANT_EVENT -> if (isArabic) "أحداث مهمة" else "Milestones"
}

private fun memoryCategoryIcon(cat: MemoryCategory) = when (cat) {
    MemoryCategory.HISTORICAL_PHOTO -> Icons.Default.Photo
    MemoryCategory.FAMILY_STORY -> Icons.Default.AutoStories
    MemoryCategory.VIDEO -> Icons.Default.Videocam
    MemoryCategory.AUDIO -> Icons.Default.Mic
    MemoryCategory.DOCUMENT -> Icons.Default.Description
    MemoryCategory.IMPORTANT_EVENT -> Icons.Default.Celebration
}

private fun eventTypeLabel(type: EventType, isArabic: Boolean): String = when (type) {
    EventType.BIRTHDAY -> if (isArabic) "عيد ميلاد" else "Birthday"
    EventType.WEDDING -> if (isArabic) "زفاف" else "Wedding"
    EventType.ANNIVERSARY -> if (isArabic) "ذكرى سنوية" else "Anniversary"
    EventType.REUNION -> if (isArabic) "لقاء عائلي" else "Reunion"
    EventType.MEMORIAL -> if (isArabic) "ذكرى رحيل" else "Memorial"
    EventType.OCCASION -> if (isArabic) "مناسبة" else "Occasion"
    EventType.CUSTOM -> if (isArabic) "أخرى" else "Custom"
}
