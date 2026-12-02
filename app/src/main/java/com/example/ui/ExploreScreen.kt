package com.example.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.Bid
import com.example.data.Bounty
import com.example.data.GeoUtils
import com.example.data.NearbyRadiusFilter
import com.example.data.ServiceCategory
import com.example.ui.theme.CyanAuroraGlow
import com.example.ui.theme.DarkTrustHighGreen
import com.example.ui.theme.NearBidThemeTokens
import com.example.viewmodel.ExploreFilterState
import com.example.viewmodel.FeedSortMode
import com.example.viewmodel.UiState
import com.example.viewmodel.UserLocationState

@Composable
fun ExploreScreen(
    bountiesState: UiState<List<Bounty>>,
    myBids: List<Bid>,
    unreadNotificationCount: Int,
    currentUserId: String,
    locationState: UserLocationState,
    filterState: ExploreFilterState,
    sortedBounties: List<Bounty>,
    onRequestLocation: () -> Unit,
    onEnableDeviceLocation: () -> Unit,
    onUpdateManualArea: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (ServiceCategory?) -> Unit,
    onSelectRadius: (NearbyRadiusFilter) -> Unit,
    onSelectSortMode: (FeedSortMode) -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenBounty: (Bounty) -> Unit,
    onOpenPostBounty: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showAreaDialog by remember { mutableStateOf(false) }
    var showMapView by rememberSaveable { mutableStateOf(false) }
    var showFullScreenMap by rememberSaveable { mutableStateOf(false) }
    var isInteractingWithMap by remember { mutableStateOf(false) }
    val myBidsByBounty = remember(myBids) { myBids.associateBy { it.bountyId } }

    val viewModeOptions = remember {
        listOf(
            SlidingSwitchOption("Nearby List", Icons.Rounded.ViewList, "toggle_list_view"),
            SlidingSwitchOption("Nearby Map", Icons.Rounded.Map, "toggle_map_view")
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            userScrollEnabled = !isInteractingWithMap,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(bottom = 104.dp)
        ) {
            // Luminous Animated Aurora Mesh Hero Header
            item(key = "explore_hero") {
                AnimatedAuroraHero(
                    shape = RoundedCornerShape(bottomStart = 30.dp, bottomEnd = 30.dp),
                    shadowElevation = 8.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Top Row: Glassmorphic Location Pill + Frosted Notification Bell
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = Color.White.copy(alpha = 0.13f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(20.dp))
                                    .bounceClick(scaleDown = 0.98f) {
                                        when {
                                            locationState.isDeviceLocationOff -> onEnableDeviceLocation()
                                            locationState.hasGpsFix || locationState.areaName.isNotBlank() -> showAreaDialog = true
                                            else -> onRequestLocation()
                                        }
                                    }
                                    .testTag("location_chip_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (locationState.isLocating) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = CyanAuroraGlow
                                        )
                                    } else if (locationState.isDeviceLocationOff) {
                                        Icon(
                                            imageVector = Icons.Rounded.LocationOff,
                                            contentDescription = "Device location is off",
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    } else if (locationState.hasGpsFix) {
                                        PulsingLiveDot(color = DarkTrustHighGreen, dotSize = 7.dp)
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.MyLocation,
                                            contentDescription = "Your location",
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = when {
                                                locationState.isDeviceLocationOff -> "PHONE LOCATION IS OFF"
                                                locationState.hasGpsFix ->
                                                    "LIVE LOCATION • ${locationState.sourceLabel.ifBlank { "GPS" }.uppercase()}"
                                                else -> "CURRENT LOCATION (TAP TO DETECT)"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.78f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = when {
                                                locationState.isLocating -> "Detecting GPS location..."
                                                locationState.isDeviceLocationOff -> "Turn on phone location (GPS)"
                                                locationState.areaName.isNotBlank() -> locationState.areaName
                                                else -> "Tap to allow GPS or set area"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val detailLine = when {
                                            locationState.isDeviceLocationOff ->
                                                "Permission allowed • Tap to enable GPS"
                                            locationState.fullAddress.isNotBlank() &&
                                                locationState.fullAddress != locationState.areaName ->
                                                locationState.fullAddress
                                            locationState.hasGpsFix ->
                                                GeoUtils.formatCoordinates(locationState.latitude, locationState.longitude)
                                            else -> ""
                                        }
                                        if (detailLine.isNotBlank()) {
                                            Text(
                                                text = detailLine,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White.copy(alpha = 0.72f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = onRequestLocation,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .testTag("refresh_gps_icon_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = "Refresh GPS",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.width(10.dp))

                            // Frosted Glass Notification Bell
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                                modifier = Modifier.size(48.dp)
                            ) {
                                IconButton(
                                    onClick = onOpenNotifications,
                                    modifier = Modifier.testTag("notifications_bell_button")
                                ) {
                                    BadgedBox(
                                        badge = {
                                            if (unreadNotificationCount > 0) {
                                                Badge(
                                                    containerColor = MaterialTheme.colorScheme.secondary,
                                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                                ) {
                                                    Text(
                                                        if (unreadNotificationCount > 9) "9+"
                                                        else unreadNotificationCount.toString()
                                                    )
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Notifications,
                                            contentDescription = "Alerts and notifications",
                                            tint = Color.White
                                        )
                                    }
                                }
                            }
                        }

                        // Modern Headline
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "Find Local Work or Post a Task",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "Nearest jobs first • Reverse-auction bids • Verified Trust Scores",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.84f)
                            )
                        }

                        // Crisp Elevated Floating Search Bar
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            shadowElevation = 4.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = filterState.searchQuery,
                                onValueChange = onSearchChange,
                                placeholder = {
                                    Text(
                                        "Search cleaning, catering, food, ride...",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = "Search tasks",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                },
                                trailingIcon = {
                                    if (filterState.searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { onSearchChange("") }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(18.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedBorderColor = Color.Transparent,
                                    unfocusedBorderColor = Color.Transparent
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("explore_search_input")
                            )
                        }

                        // Smooth Animated Radius Filter Pills
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(NearbyRadiusFilter.entries) { radius ->
                                val selected = filterState.radiusFilter == radius
                                val pillBg by animateColorAsState(
                                    targetValue = if (selected) MaterialTheme.colorScheme.secondary
                                    else Color.White.copy(alpha = 0.14f),
                                    animationSpec = tween(200),
                                    label = "radiusPillBg"
                                )
                                val pillBorder by animateColorAsState(
                                    targetValue = if (selected) MaterialTheme.colorScheme.secondary
                                    else Color.White.copy(alpha = 0.22f),
                                    animationSpec = tween(200),
                                    label = "radiusPillBorder"
                                )
                                val pillContentColor = if (selected) MaterialTheme.colorScheme.onSecondary else Color.White
                                Surface(
                                    shape = CircleShape,
                                    color = pillBg,
                                    border = BorderStroke(1.dp, pillBorder),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .bounceClick(scaleDown = 0.94f) {
                                            if (!locationState.hasGpsFix && radius.maxKm != null) {
                                                onRequestLocation()
                                            }
                                            onSelectRadius(radius)
                                        }
                                        .testTag("radius_chip_${radius.name.lowercase()}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (radius.maxKm != null) {
                                            Icon(
                                                Icons.Rounded.LocationOn,
                                                contentDescription = null,
                                                tint = pillContentColor,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(Modifier.width(3.dp))
                                        }
                                        Text(
                                            text = radius.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = pillContentColor
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Device Location Off Banner (when app permission is granted, but phone GPS switch is off)
            if (locationState.permissionGranted && locationState.isDeviceLocationOff) {
                item(key = "device_location_off_banner") {
                    val statusColors = NearBidThemeTokens.statusColors
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = statusColors.warningContainer,
                        border = BorderStroke(1.dp, statusColors.warning.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 14.dp)
                            .testTag("device_location_off_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocationOff,
                                contentDescription = "Phone location is turned off",
                                tint = statusColors.onWarningContainer,
                                modifier = Modifier.size(26.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Phone Location is Turned Off",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = statusColors.onWarningContainer
                                )
                                Text(
                                    text = "Location permission is allowed, but GPS is off on your device. Turn it on to see nearby tasks.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = statusColors.onWarningContainer.copy(alpha = 0.88f)
                                )
                            }
                            Button(
                                onClick = onEnableDeviceLocation,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = statusColors.warning,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("turn_on_device_location_button")
                            ) {
                                Text(
                                    text = "Turn On",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Visual Big-Icon Service Picker
            item(key = "service_picker") {
                Column(modifier = Modifier.padding(top = 18.dp, bottom = 8.dp)) {
                    Text(
                        text = "Explore Services",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                    Spacer(Modifier.height(4.dp))
                    VisualCategoryTileRow(
                        selectedCategory = filterState.selectedCategory,
                        onSelectCategory = onSelectCategory
                    )
                }
            }

            // Smooth Sliding-Pill List vs Interactive Map Switch
            item(key = "view_mode_switch") {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    ModernSlidingSwitch(
                        options = viewModeOptions,
                        selectedIndex = if (showMapView) 1 else 0,
                        onSelect = { idx -> showMapView = (idx == 1) }
                    )
                }
            }

            // Animated Sort Row
            item(key = "sort_row") {
                AnimatedVisibility(
                    visible = !showMapView,
                    enter = expandVertically(tween(240)) + fadeIn(tween(220)),
                    exit = shrinkVertically(tween(200)) + fadeOut(tween(180))
                ) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Sort,
                                    contentDescription = "Sort",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Order:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        items(FeedSortMode.entries) { mode ->
                            FilterChip(
                                selected = filterState.sortMode == mode,
                                onClick = { onSelectSortMode(mode) },
                                label = {
                                    Text(
                                        text = mode.label,
                                        fontWeight = if (filterState.sortMode == mode) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("sort_chip_${mode.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // Feed Content (Shimmer Skeletons, Interactive Map, or Animated List)
            when (bountiesState) {
                is UiState.Loading -> {
                    items(3, key = { "skeleton_$it" }) {
                        Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                            BountyCardSkeleton()
                        }
                    }
                }
                is UiState.Error -> {
                    item(key = "feed_error") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            Text(
                                text = bountiesState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    if (showMapView) {
                        item(key = "nearby_map_container") {
                            AnimatedContent(
                                targetState = showMapView,
                                transitionSpec = {
                                    (fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                                        slideInVertically(initialOffsetY = { it / 16 })) togetherWith fadeOut(tween(180))
                                },
                                label = "mapReveal"
                            ) { _ ->
                                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                                    NearbyMapView(
                                        bounties = sortedBounties,
                                        locationState = locationState,
                                        radiusFilter = filterState.radiusFilter,
                                        onRequestLocation = onRequestLocation,
                                        onOpenBounty = onOpenBounty,
                                        isFullScreen = false,
                                        onToggleFullScreen = { showFullScreenMap = true },
                                        onMapTouchStateChanged = { touching -> isInteractingWithMap = touching }
                                    )
                                }
                            }
                        }
                        if (sortedBounties.isNotEmpty()) {
                            item(key = "map_tasks_list_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    PulsingLiveDot(color = NearBidThemeTokens.statusColors.success, dotSize = 6.dp)
                                    Text(
                                        text = "All Nearby Tasks (${sortedBounties.size})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            items(sortedBounties, key = { "map_list_${it.id}" }) { bounty ->
                                val dist = GeoUtils.distanceKm(
                                    locationState.latitude,
                                    locationState.longitude,
                                    bounty.latitude,
                                    bounty.longitude
                                )
                                Box(
                                    modifier = Modifier
                                        .animateItem()
                                        .padding(horizontal = 16.dp, vertical = 6.dp)
                                ) {
                                    BountyCard(
                                        bounty = bounty,
                                        distanceKm = dist,
                                        isOwnPost = bounty.requesterId == currentUserId,
                                        myBid = myBidsByBounty[bounty.id],
                                        onClick = { onOpenBounty(bounty) }
                                    )
                                }
                            }
                        }
                    } else if (sortedBounties.isEmpty()) {
                        item(key = "empty_bounties") {
                            AnimatedEntrance {
                                EmptyBountiesState(
                                    hasActiveFilters = filterState.searchQuery.isNotBlank() ||
                                        filterState.selectedCategory != null ||
                                        filterState.radiusFilter != NearbyRadiusFilter.ALL,
                                    onClearFilters = {
                                        onSearchChange("")
                                        onSelectCategory(null)
                                        onSelectRadius(NearbyRadiusFilter.ALL)
                                    },
                                    onPostBounty = onOpenPostBounty
                                )
                            }
                        }
                    } else {
                        item(key = "open_count_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                PulsingLiveDot(color = NearBidThemeTokens.statusColors.success, dotSize = 6.dp)
                                Text(
                                    text = "${sortedBounties.size} open task${if (sortedBounties.size == 1) "" else "s"} near you",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        items(sortedBounties, key = { it.id }) { bounty ->
                            val dist = GeoUtils.distanceKm(
                                locationState.latitude,
                                locationState.longitude,
                                bounty.latitude,
                                bounty.longitude
                            )
                            Box(
                                modifier = Modifier
                                    .animateItem()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                            ) {
                                BountyCard(
                                    bounty = bounty,
                                    distanceKm = dist,
                                    isOwnPost = bounty.requesterId == currentUserId,
                                    myBid = myBidsByBounty[bounty.id],
                                    onClick = { onOpenBounty(bounty) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFullScreenMap) {
        Dialog(
            onDismissRequest = { showFullScreenMap = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                NearbyMapView(
                    bounties = sortedBounties,
                    locationState = locationState,
                    radiusFilter = filterState.radiusFilter,
                    onRequestLocation = onRequestLocation,
                    onOpenBounty = { bounty ->
                        showFullScreenMap = false
                        onOpenBounty(bounty)
                    },
                    isFullScreen = true,
                    onToggleFullScreen = { showFullScreenMap = false }
                )
            }
        }
    }

    if (showAreaDialog) {
        var areaText by remember(locationState.areaName) { mutableStateOf(locationState.areaName) }
        AlertDialog(
            onDismissRequest = { showAreaDialog = false },
            title = { Text("Your Location Details") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (locationState.hasGpsFix) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = locationState.fullAddress.ifBlank { locationState.areaName },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = buildString {
                                        append(GeoUtils.formatCoordinates(locationState.latitude, locationState.longitude))
                                        if (locationState.accuracyMeters != null) {
                                            append(" • ±${locationState.accuracyMeters.toInt()} m")
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                    Text(
                        text = "Enter any neighborhood, city, or pincode to locate it on the map and calculate task distances.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = areaText,
                        onValueChange = { areaText = it.take(80) },
                        label = { Text("Area, City, or Pincode") },
                        placeholder = { Text("e.g. Madhapur, Hyderabad") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateManualArea(areaText)
                        showAreaDialog = false
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Locate & Save")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAreaDialog = false
                        onRequestLocation()
                    }
                ) {
                    Text("Use Live GPS")
                }
            }
        )
    }
}

@Composable
private fun EmptyBountiesState(
    hasActiveFilters: Boolean,
    onClearFilters: () -> Unit,
    onPostBounty: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            shadowElevation = 3.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .height(175.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_bounties_1795421133513),
                contentDescription = "No nearby tasks illustration",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = if (hasActiveFilters) "No tasks match your filter" else "No open tasks near you yet",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (hasActiveFilters) {
                "Tap below to see all available tasks in your area."
            } else {
                "Need catering help, house cleaning, food, a ride, or repairs? Post your work and let trusted nearby people bid lower!"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
        if (hasActiveFilters) {
            Button(
                onClick = onClearFilters,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Text("Show All Tasks")
            }
        } else {
            Button(
                onClick = onPostBounty,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .height(52.dp)
                    .testTag("empty_post_bounty_button")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Post Work Now", fontWeight = FontWeight.Bold)
            }
        }
    }
}
