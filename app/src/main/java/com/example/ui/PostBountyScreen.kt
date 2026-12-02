package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.GeoUtils
import com.example.data.LocationHelper
import com.example.data.ServiceCategory
import com.example.ui.theme.NearBidThemeTokens
import com.example.viewmodel.UserLocationState
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PostBountyScreen(
    locationState: UserLocationState,
    isBusy: Boolean,
    onRequestLocation: () -> Unit,
    onSubmit: (
        title: String,
        description: String,
        category: ServiceCategory,
        budgetAmount: Long,
        slotsTotal: Long,
        scheduledSlot: String,
        areaName: String,
        latitude: Double?,
        longitude: Double?
    ) -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedCategory by remember { mutableStateOf(ServiceCategory.CATERING) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var budgetText by remember { mutableStateOf("1200") }
    var slotsTotal by remember { mutableLongStateOf(1L) }
    var scheduledSlot by remember { mutableStateOf("Today, Evening (4 PM - 8 PM)") }
    var areaName by remember { mutableStateOf(locationState.areaName.ifBlank { "" }) }
    var resolvedFullAddress by remember { mutableStateOf(locationState.fullAddress) }
    var taskLat by remember { mutableDoubleStateOf(locationState.latitude) }
    var taskLng by remember { mutableDoubleStateOf(locationState.longitude) }
    var isGeocoding by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(locationState.latitude, locationState.longitude, locationState.areaName) {
        if (locationState.hasGpsFix && (!GeoUtils.hasValidCoordinates(taskLat, taskLng) || areaName.isBlank())) {
            taskLat = locationState.latitude
            taskLng = locationState.longitude
            if (areaName.isBlank()) areaName = locationState.areaName
            if (resolvedFullAddress.isBlank()) resolvedFullAddress = locationState.fullAddress
        }
    }

    val quickSlots = listOf(
        "Right Now (ASAP)",
        "Today, Evening (4 PM - 8 PM)",
        "Tomorrow Morning (9 AM - 12 PM)",
        "This Weekend"
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Raise a Bounty Request") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("post_bounty_back")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Explainer Banner
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Set your maximum offer price. Nearby workers will bid lower prices so you can compare their Trust Score & price and pick the best match.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(14.dp)
                    )
                }

                // Category Picker Grid
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Service Category",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ServiceCategory.entries.forEach { cat ->
                            val selected = selectedCategory == cat
                            FilterChip(
                                selected = selected,
                                onClick = { selectedCategory = cat },
                                leadingIcon = {
                                    Icon(cat.icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text(cat.shortLabel) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("post_cat_${cat.name.lowercase()}")
                            )
                        }
                    }
                }

                // Task Title
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(100); validationError = null },
                    label = { Text("What do you need done?") },
                    placeholder = { Text("e.g. ${selectedCategory.hintTitle}") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("post_title_input")
                )

                // Description
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(600); validationError = null },
                    label = { Text("Work details & requirements") },
                    placeholder = {
                        Text("Mention duration, tools provided, dress code, pickup/drop notes, etc.")
                    },
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("post_description_input")
                )

                // Max Budget & Slots Stepper Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    OutlinedTextField(
                        value = budgetText,
                        onValueChange = { raw ->
                            budgetText = raw.filter { it.isDigit() }.take(7)
                            validationError = null
                        },
                        label = { Text("Max Offer (₹)") },
                        prefix = { Text("₹ ") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("post_budget_input")
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.weight(0.9f)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "People / Slots",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                IconButton(
                                    onClick = { if (slotsTotal > 1L) slotsTotal-- },
                                    enabled = slotsTotal > 1L
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease slots")
                                }
                                Text(
                                    text = slotsTotal.toString(),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                IconButton(
                                    onClick = { if (slotsTotal < 10L) slotsTotal++ },
                                    enabled = slotsTotal < 10L
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Increase slots")
                                }
                            }
                        }
                    }
                }

                // Quick Time Slot Picker
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Time Slot",
                        style = MaterialTheme.typography.titleSmall
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickSlots.forEach { slot ->
                            FilterChip(
                                selected = scheduledSlot == slot,
                                onClick = { scheduledSlot = slot },
                                label = { Text(slot, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = scheduledSlot,
                        onValueChange = { scheduledSlot = it.take(80); validationError = null },
                        label = { Text("Custom schedule / time window") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Location Area + GPS Refresh + Address Pinning
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Task Location",
                            style = MaterialTheme.typography.titleSmall
                        )
                        TextButton(
                            onClick = {
                                onRequestLocation()
                                if (locationState.hasGpsFix) {
                                    taskLat = locationState.latitude
                                    taskLng = locationState.longitude
                                    areaName = locationState.areaName
                                    resolvedFullAddress = locationState.fullAddress
                                }
                            }
                        ) {
                            Icon(
                                Icons.Rounded.MyLocation,
                                contentDescription = "Use current GPS",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (locationState.hasGpsFix) "Use My GPS" else "Detect GPS")
                        }
                    }
                    if (locationState.permissionGranted && locationState.isDeviceLocationOff) {
                        val statusColors = NearBidThemeTokens.statusColors
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = statusColors.warningContainer,
                            border = BorderStroke(1.dp, statusColors.warning.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocationOff,
                                    contentDescription = "Location off",
                                    tint = statusColors.onWarningContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Phone Location (GPS) is turned off. Tap Detect GPS to turn it on.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = statusColors.onWarningContainer
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = areaName,
                        onValueChange = { areaName = it.take(100); validationError = null },
                        label = { Text("Neighborhood / Address") },
                        placeholder = { Text("e.g. Indiranagar 2nd Stage, Bengaluru") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("post_area_input")
                    )

                    OutlinedButton(
                        onClick = {
                            if (areaName.trim().length >= 2) {
                                scope.launch {
                                    isGeocoding = true
                                    val found = LocationHelper.geocodeAddress(context, areaName.trim())
                                    isGeocoding = false
                                    if (found != null) {
                                        taskLat = found.latitude
                                        taskLng = found.longitude
                                        resolvedFullAddress = found.fullAddress
                                        if (found.areaName.isNotBlank()) areaName = found.areaName
                                    } else {
                                        validationError = "Couldn't pin that exact address—GPS or area name will still be used."
                                    }
                                }
                            }
                        },
                        enabled = !isGeocoding && areaName.trim().length >= 2,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pin_task_location_button")
                    ) {
                        if (isGeocoding) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (isGeocoding) "Finding coordinates..." else "Pin Typed Location on Map")
                    }

                    val hasPinnedCoords = GeoUtils.hasValidCoordinates(taskLat, taskLng)
                    val distFromUser = GeoUtils.distanceKm(
                        locationState.latitude,
                        locationState.longitude,
                        taskLat,
                        taskLng
                    )
                    if (hasPinnedCoords) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = resolvedFullAddress.ifBlank { areaName },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = buildString {
                                            append(GeoUtils.formatCoordinates(taskLat, taskLng))
                                            if (distFromUser != null && distFromUser >= 0.05) {
                                                append(" • ${GeoUtils.formatDistance(distFromUser)} from you")
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        }
                    }
                }

                if (validationError != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = validationError ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Button(
                    onClick = {
                        val parsedBudget = budgetText.toLongOrNull() ?: 0L
                        when {
                            title.trim().length < 3 ->
                                validationError = "Please enter a clear title (at least 3 characters)."
                            description.trim().length < 5 ->
                                validationError = "Please add a short work description (at least 5 characters)."
                            parsedBudget !in 10L..1_000_000L ->
                                validationError = "Max offer must be between ₹10 and ₹10,00,000."
                            scheduledSlot.trim().length < 2 ->
                                validationError = "Please choose or type a time slot."
                            areaName.trim().length < 2 ->
                                validationError = "Please enter your neighborhood or tap Detect GPS."
                            else -> {
                                validationError = null
                                scope.launch {
                                    var finalLat = taskLat
                                    var finalLng = taskLng
                                    if (!GeoUtils.hasValidCoordinates(finalLat, finalLng)) {
                                        isGeocoding = true
                                        val geocoded = LocationHelper.geocodeAddress(context, areaName.trim())
                                        isGeocoding = false
                                        if (geocoded != null) {
                                            finalLat = geocoded.latitude
                                            finalLng = geocoded.longitude
                                        }
                                    }
                                    onSubmit(
                                        title.trim(),
                                        description.trim(),
                                        selectedCategory,
                                        parsedBudget,
                                        slotsTotal,
                                        scheduledSlot.trim(),
                                        areaName.trim(),
                                        finalLat.takeIf { GeoUtils.hasValidCoordinates(it, finalLng) },
                                        finalLng.takeIf { GeoUtils.hasValidCoordinates(finalLat, it) }
                                    )
                                }
                            }
                        }
                    },
                    enabled = !isBusy && !isGeocoding,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("submit_bounty_button")
                ) {
                    if (isBusy || isGeocoding) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.5.dp
                        )
                    } else {
                        Text(
                            text = "Publish Bounty & Invite Bids",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
