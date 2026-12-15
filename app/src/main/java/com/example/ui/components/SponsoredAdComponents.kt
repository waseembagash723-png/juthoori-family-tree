package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.ads.AdConfig
import com.example.core.ads.AdDisplayController
import com.example.core.ads.SponsoredAdOffer
import com.example.core.i18n.LocalStrings
import com.example.ui.theme.EmeraldGreen
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.SoftGold

@Composable
fun SponsoredAdCard(
    slotTag: String,
    isOnline: Boolean,
    onImpression: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val s = LocalStrings.current
    val context = LocalContext.current
    var dismissed by remember { mutableStateOf(false) }
    var reloadTick by remember { mutableIntStateOf(0) }
    val adController = remember { AdDisplayController() }

    val offer by produceState<SponsoredAdOffer?>(
        initialValue = null,
        isOnline,
        s.isArabic,
        reloadTick
    ) {
        value = if (isOnline) {
            adController.fetchSponsoredOffer(s.isArabic)
        } else {
            SponsoredAdOffer(
                title = if (s.isArabic) "إعلان مموّل • #${AdConfig.AD_ZONE_ID}" else "Sponsored Offer • #${AdConfig.AD_ZONE_ID}",
                subtitle = s.offlineBanner,
                destinationUrl = AdConfig.AD_DIRECT_URL,
                displayHost = "asiafilm.org",
                impressionRecorded = false
            )
        }
        onImpression()
    }

    val openOffer: () -> Unit = {
        val targetUrl = offer?.destinationUrl ?: AdConfig.AD_DIRECT_URL
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
        } catch (_: Exception) {
        }
    }

    AnimatedVisibility(visible = !dismissed, modifier = modifier) {
        OutlinedCard(
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, SoftGold.copy(alpha = 0.7f)),
            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = openOffer)
                .testTag("sponsored_ad_card_$slotTag")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header with clear Sponsored badge & zone ID
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = SoftGold.copy(alpha = 0.22f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Campaign,
                                    contentDescription = null,
                                    tint = ForestGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (s.isArabic) "إعلان • #${AdConfig.AD_ZONE_ID}" else "Sponsored • #${AdConfig.AD_ZONE_ID}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = ForestGreen
                                )
                            }
                        }
                        if (offer?.impressionRecorded == true) {
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = null,
                                tint = EmeraldGreen,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { reloadTick++ },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = if (s.isArabic) "تحديث الإعلان" else "Refresh Ad",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { dismissed = true },
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("dismiss_ad_$slotTag")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = s.cancel,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Visual Sponsored Offer Body
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    ForestGreen.copy(alpha = 0.12f),
                                    SoftGold.copy(alpha = 0.16f)
                                )
                            )
                        )
                        .padding(16.dp)
                ) {
                    val currentOffer = offer
                    if (currentOffer == null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            Text(
                                text = if (s.isArabic) "جارٍ تحميل العرض الإعلاني..." else "Loading sponsored offer...",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = currentOffer.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = currentOffer.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = currentOffer.displayHost,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Button(
                                    onClick = openOffer,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ForestGreen,
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                    modifier = Modifier.testTag("open_ad_cta_$slotTag")
                                ) {
                                    Text(
                                        text = if (s.isArabic) "عرض الإعلان" else "Open Offer",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SponsoredHalfScreenAdSheet(
    visible: Boolean,
    isOnline: Boolean,
    onDismiss: () -> Unit
) {
    if (!visible) return
    val s = LocalStrings.current
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val adController = remember { AdDisplayController() }

    val offer by produceState<SponsoredAdOffer?>(
        initialValue = null,
        visible,
        isOnline,
        s.isArabic
    ) {
        value = if (isOnline) {
            adController.fetchSponsoredOffer(s.isArabic)
        } else {
            SponsoredAdOffer(
                title = if (s.isArabic) "إعلان مموّل • #${AdConfig.AD_ZONE_ID}" else "Sponsored Ad • #${AdConfig.AD_ZONE_ID}",
                subtitle = s.offlineBanner,
                destinationUrl = AdConfig.AD_DIRECT_URL,
                displayHost = "asiafilm.org",
                impressionRecorded = false
            )
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("sponsored_half_sheet_ad")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.50f)
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = SoftGold.copy(alpha = 0.25f),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Campaign, contentDescription = null, tint = ForestGreen)
                        }
                    }
                    Column {
                        Text(
                            text = if (s.isArabic) "إعلان مموّل • #${AdConfig.AD_ZONE_ID}" else "Sponsored Ad • #${AdConfig.AD_ZONE_ID}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = offer?.displayHost ?: "asiafilm.org",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_half_sheet_ad")
                ) {
                    Icon(Icons.Default.Close, contentDescription = s.cancel)
                }
            }

            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, SoftGold.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val current = offer
                    if (current == null) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    } else {
                        Text(
                            text = current.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = current.subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(50.dp)
                ) {
                    Text(s.cancel)
                }
                Button(
                    onClick = {
                        val url = offer?.destinationUrl ?: AdConfig.AD_DIRECT_URL
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        } catch (_: Exception) {
                        }
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ForestGreen,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp)
                        .testTag("half_sheet_open_ad_button")
                ) {
                    Text(if (s.isArabic) "زيارة العرض الآن" else "Visit Offer Now")
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
