/*
 * Copyright (C) 2026 Thomas Lavoie
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the GNU General
 * Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option)
 * any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the
 * implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License
 * for more details.
 *
 * You should have received a copy of the GNU General Public License along with this program.
 * If not, see <https://www.gnu.org/licenses/>.
 */

package app.onloc.android.ui.location

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.GpsNotFixed
import androidx.compose.material.icons.outlined.GpsOff
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.onloc.android.R
import app.onloc.android.api.AuthStateManager
import app.onloc.android.components.Avatar
import app.onloc.android.components.devices.DeviceActions
import app.onloc.android.components.devices.DeviceInformation
import app.onloc.android.components.devices.DeviceSelector
import app.onloc.android.components.map.LocationPuck
import app.onloc.android.components.map.MapAttribution
import app.onloc.android.components.map.SharedLocationPuck
import app.onloc.android.components.settings.SettingsDialog
import app.onloc.android.models.Location
import app.onloc.android.permissions.LocationPermission
import app.onloc.android.permissions.PostNotificationPermission
import app.onloc.android.services.LocationService
import app.onloc.android.ui.main.MainActivity
import app.onloc.android.ui.theme.OnlocAndroidTheme
import dev.sargunv.maplibrecompose.compose.MaplibreMap
import dev.sargunv.maplibrecompose.compose.rememberCameraState
import dev.sargunv.maplibrecompose.compose.rememberStyleState
import dev.sargunv.maplibrecompose.core.BaseStyle
import dev.sargunv.maplibrecompose.core.CameraMoveReason
import dev.sargunv.maplibrecompose.core.CameraPosition
import dev.sargunv.maplibrecompose.core.GestureOptions
import dev.sargunv.maplibrecompose.core.MapOptions
import dev.sargunv.maplibrecompose.core.OrnamentOptions
import dev.sargunv.maplibrecompose.material3.controls.DisappearingCompassButton
import dev.sargunv.maplibrecompose.material3.controls.ExpandingAttributionButton
import dev.sargunv.maplibrecompose.material3.controls.ScaleBar
import io.github.dellisd.spatialk.geojson.BoundingBox
import io.github.dellisd.spatialk.geojson.Position
import kotlinx.coroutines.launch
import org.unifiedpush.android.connector.UnifiedPush
import java.lang.System.currentTimeMillis

private const val MAP_MOVE_BUFFER = 300

class LocationActivity : ComponentActivity() {
    private val viewModel by viewModels<LocationViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            OnlocAndroidTheme {
                LocationScreen(viewModel)
            }
        }
    }
}

@SuppressLint("MissingPermission")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationScreen(viewModel: LocationViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current

    val devices by viewModel.devices.collectAsStateWithLifecycle()
    val sharedDevices by viewModel.sharedDevices.collectAsStateWithLifecycle()
    val sharedDeviceUsers by viewModel.sharedDeviceUsers.collectAsStateWithLifecycle()
    val currentLocation by viewModel.currentLocation.collectAsStateWithLifecycle()
    val selectedDevice by viewModel.selectedDevice.collectAsStateWithLifecycle()
    val locationUpdateInterval by viewModel.locationUpdateInterval.collectAsStateWithLifecycle()
    val realTime by viewModel.realTime.collectAsStateWithLifecycle()
    val quality by viewModel.quality.collectAsStateWithLifecycle()
    val isAuthenticated by AuthStateManager.isAuthenticated.collectAsStateWithLifecycle()

    val serverUrl by rememberSaveable { mutableStateOf(viewModel.storedServerUrl) }
    val user by remember { mutableStateOf(viewModel.user) }
    var deviceSelectorOpened by rememberSaveable { mutableStateOf(false) }
    var settingsDialogOpened by rememberSaveable { mutableStateOf(false) }
    var onCurrentLocation by remember { mutableStateOf(false) }
    var focusedDeviceId by remember { mutableStateOf<String?>(null) }
    val focusedDevice by remember { derivedStateOf { (devices + sharedDevices).find { it.id == focusedDeviceId } } }
    var notificationGranted by remember { mutableStateOf(PostNotificationPermission().isGranted(context)) }
    var locationGranted by remember { mutableStateOf(LocationPermission().isGranted(context)) }
    var hasUnifiedPushProvider by remember { mutableStateOf(UnifiedPush.getDistributors(context).isNotEmpty()) }
    var lastGestureEnd by remember { mutableLongStateOf(0L) }
    var attributionExpanded by remember { mutableStateOf(false) }

    val locationServiceRunning by LocationService.running.collectAsState()

    val coroutineScope = rememberCoroutineScope()
    val cameraState = rememberCameraState()
    val styleState = rememberStyleState()

    // Watch when the app comes back on to see if permissions changed.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notificationGranted = PostNotificationPermission().isGranted(context)
        locationGranted = LocationPermission().isGranted(context)
        hasUnifiedPushProvider = UnifiedPush.getDistributors(context).isNotEmpty()
    }

    // Start/stop tracking location.
    LifecycleResumeEffect(locationGranted) {
        if (locationGranted) viewModel.startTrackingCurrentLocation()
        onPauseOrDispose { viewModel.stopTrackingCurrentLocation() }
    }

    // Moves the camera to a specific location on the map.
    fun goToLocation(location: Location, forceZoom: Boolean = true) {
        coroutineScope.launch {
            cameraState.animateTo(
                CameraPosition(
                    target = Position(
                        location.longitude,
                        location.latitude,
                    ),
                    zoom = if (forceZoom) 16.0 else cameraState.position.zoom,
                ),
            )
        }
    }

    // Moves the camera to see this device's location on the map.
    fun goToCurrentLocation(forceZoom: Boolean = true) {
        currentLocation?.let {
            goToLocation(it, forceZoom)
            onCurrentLocation = true
            focusedDeviceId = null
        }
    }

    // Changes the view of the map to see all available devices.
    fun fitMapBounds(positions: List<Position>) {
        if (positions.isNotEmpty()) {
            if (positions.size == 1) {
                coroutineScope.launch {
                    cameraState.animateTo(
                        CameraPosition(
                            target = Position(
                                positions[0].longitude,
                                positions[0].latitude,
                            ),
                            zoom = 16.0,
                        ),
                    )
                }
            } else {
                val maxLongitude = positions.maxOf { it.longitude }
                val minLongitude = positions.minOf { it.longitude }
                val maxLatitude = positions.maxOf { it.latitude }
                val minLatitude = positions.minOf { it.latitude }
                coroutineScope.launch {
                    cameraState.animateTo(
                        boundingBox = BoundingBox(
                            west = minLongitude,
                            north = maxLatitude,
                            east = maxLongitude,
                            south = minLatitude,
                        ),
                        padding = PaddingValues(128.dp),
                    )
                }
            }
            onCurrentLocation = false
            focusedDeviceId = null
        }
    }

    // Opens the default navigation app for this device with a route to the selected location.
    fun openNavigationApp(location: Location) {
        val uri = "geo:${location.latitude},${location.longitude}?q=${location.latitude},${location.longitude}".toUri()
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    }

    LaunchedEffect(isAuthenticated) {
        if (!isAuthenticated) {
            context.startActivity(
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                },
            )
        }
    }

    LaunchedEffect(cameraState.isCameraMoving, cameraState.moveReason) {
        if (cameraState.moveReason == CameraMoveReason.GESTURE) {
            val now = currentTimeMillis()
            if (now - lastGestureEnd > MAP_MOVE_BUFFER) {
                onCurrentLocation = false
                focusedDeviceId = null
                lastGestureEnd = now
            }
        }
        if (cameraState.isCameraMoving && cameraState.moveReason == CameraMoveReason.GESTURE) {
            attributionExpanded = false
        }
    }

    val allPositions = remember(devices, sharedDevices, currentLocation, selectedDevice) {
        buildList {
            currentLocation?.let {
                if (selectedDevice != null) add(Position(it.longitude, it.latitude))
            }
            devices.forEach { device ->
                if (locationServiceRunning && selectedDevice?.id == device.id) return@forEach
                device.latestLocation?.let { add(Position(it.longitude, it.latitude)) }
            }
            sharedDevices.forEach { device ->
                device.latestLocation?.let { add(Position(it.longitude, it.latitude)) }
            }
        }
    }

    val variant = if (isSystemInDarkTheme()) "dark" else "light"
    val sheetState = rememberStandardBottomSheetState(
        initialValue = SheetValue.Hidden,
        skipHiddenState = false,
    )
    val scaffoldState = rememberBottomSheetScaffoldState(
        bottomSheetState = sheetState,
    )

    // Change the bottom sheet's visibility based on the focus device
    LaunchedEffect(focusedDevice) {
        if (focusedDeviceId == null) {
            sheetState.hide()
        } else {
            sheetState.show()
        }
    }

    // Unfocus device when sheet is closed
    LaunchedEffect(sheetState.currentValue) {
        if (sheetState.currentValue == SheetValue.Hidden) {
            focusedDeviceId = null
        }
    }

    // Stay on current location if activated.
    LaunchedEffect(currentLocation) { if (onCurrentLocation) goToCurrentLocation(false) }

    // Fit bounds only when the devices on the map change.
    var previousPositionsCount by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(allPositions.size) {
        if (allPositions.size != previousPositionsCount) {
            fitMapBounds(allPositions)
        }
        previousPositionsCount = allPositions.size
    }

    // Stay on the focused location.
    LaunchedEffect(allPositions) { focusedDevice?.latestLocation?.let { goToLocation(it, false) } }

    BottomSheetScaffold(
        modifier = modifier,
        scaffoldState = scaffoldState,
        sheetPeekHeight = 160.dp,
        sheetDragHandle = {},
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.main_title)) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    titleContentColor = MaterialTheme.colorScheme.primary,
                ),
                actions = {
                    TextButton(
                        onClick = { deviceSelectorOpened = true },
                        enabled = !locationServiceRunning,
                    ) {
                        if (selectedDevice == null) {
                            Text(stringResource(R.string.main_device_selection_action))
                        } else {
                            Text(selectedDevice!!.name)
                        }
                    }

                    IconButton(
                        onClick = { settingsDialogOpened = true },
                    ) {
                        Icon(
                            imageVector = if (settingsDialogOpened) Icons.Filled.Settings else Icons.Outlined.Settings,
                            contentDescription = "Open settings",
                        )
                    }
                    Avatar(
                        user = viewModel.user,
                        serverUrl = serverUrl,
                        onLogout = {
                            viewModel.logout()
                            context.startActivity(
                                Intent(context, MainActivity::class.java).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                                },
                            )
                        },
                    )
                },
            )
        },
        sheetContent = {
            focusedDevice?.let { device ->
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = device.name,
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                    Text(
                        text = stringResource(R.string.device_actions_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    DeviceActions(
                        device = device,
                        onRing = { viewModel.ringDevice(it.id) },
                        onLock = { device, message -> viewModel.lockDevice(device.id, message) },
                        onFlash = { viewModel.flashDevice(it.id) },
                        onNavigate = { openNavigationApp(it) },
                    )
                    Text(
                        text = stringResource(R.string.device_information_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    DeviceInformation(
                        device = device,
                        currentUser = user,
                        user = sharedDeviceUsers[device.userId],
                    )
                }
                Spacer(modifier = Modifier.height(32.dp))
            }
        },
    ) {
        Box {
            // Settings dialog
            if (settingsDialogOpened) {
                SettingsDialog(
                    hasSelectedDevice = selectedDevice != null,
                    locationUpdateInterval = locationUpdateInterval,
                    realTime = realTime,
                    quality = quality,
                    onStartLocationService = { viewModel.startLocationService() },
                    onStopLocationService = { viewModel.stopLocationService() },
                    onToggleRealTime = viewModel::setRealTime,
                    onLocationUpdateIntervalChange = viewModel::setLocationUpdateInterval,
                    onQualityChange = viewModel::setQuality,
                    onDismissRequest = { settingsDialogOpened = false },
                )
            }

            DeviceSelector(
                devices = devices,
                selectedDeviceId = selectedDevice?.id,
                opened = deviceSelectorOpened,
                onClose = { deviceSelectorOpened = false },
                onDeviceSelect = { id ->
                    viewModel.selectDevice(id)
                    deviceSelectorOpened = false
                },
            )

            MaplibreMap(
                baseStyle = BaseStyle.Uri("asset://map_styles/$variant.json"),
                modifier = Modifier.fillMaxSize(),
                options = MapOptions(
                    ornamentOptions = OrnamentOptions.AllDisabled,
                    gestureOptions = GestureOptions(isTiltEnabled = false),
                ),
                cameraState = cameraState,
                styleState = styleState,
            ) {
                // Display current location
                currentLocation?.let { currentLocation ->
                    val longitude = currentLocation.longitude
                    val latitude = currentLocation.latitude
                    val accuracy = currentLocation.accuracy?.toDouble()

                    LocationPuck(
                        id = "",
                        longitude = longitude,
                        latitude = latitude,
                        accuracy = accuracy,
                        color = MaterialTheme.colorScheme.secondary,
                        metersPerDp = cameraState.metersPerDpAtTarget,
                        useCurrentBearing = true,
                        onClick = { goToCurrentLocation() },
                    )
                }

                // Display the location of every other device
                devices
                    .filter { it.latestLocation != null }
                    .filterNot { locationServiceRunning && selectedDevice?.id == it.id }
                    .forEach { device ->
                        device.latestLocation?.let { location ->
                            LocationPuck(
                                id = location.id,
                                location = location,
                                device = device,
                                metersPerDp = cameraState.metersPerDpAtTarget,
                                showCone = cameraState.position.zoom > 9,
                                onClick = {
                                    coroutineScope.launch {
                                        cameraState.animateTo(
                                            CameraPosition(
                                                target = Position(
                                                    location.longitude,
                                                    location.latitude,
                                                ),
                                                zoom = 16.0,
                                            ),
                                        )
                                    }
                                    focusedDeviceId = device.id
                                },
                                onLongClick = { openNavigationApp(location) },
                            )
                        }
                    }

                // Display the location of shared devices
                sharedDevices.forEach { device ->
                    device.latestLocation?.let { location ->
                        sharedDeviceUsers[device.userId]?.let { user ->
                            SharedLocationPuck(
                                id = location.id,
                                location = location,
                                device = device,
                                user = user,
                                metersPerDp = cameraState.metersPerDpAtTarget,
                                serverUrl = serverUrl,
                                showProfilePicture = true,
                                showCone = true,
                                onClick = {
                                    goToLocation(location)
                                    focusedDeviceId = device.id
                                },
                                onLongClick = { openNavigationApp(location) },
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
                    .padding(bottom = 48.dp),
            ) {
                Column(modifier = Modifier.align(Alignment.BottomCenter), verticalArrangement = spacedBy(8.dp)) {
                    if (!hasUnifiedPushProvider) {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                            ),
                        ) {
                            Text(
                                text = stringResource(R.string.main_no_unified_push_warning),
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                    if (!locationServiceRunning) {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                            ),
                        ) {
                            Text(
                                text = stringResource(R.string.main_location_service_stopped_warning),
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }

                ExpandingAttributionButton(
                    expanded = attributionExpanded,
                    onClick = { attributionExpanded = !attributionExpanded },
                    styleState = styleState,
                    modifier = Modifier
                        .height(48.dp)
                        .align(Alignment.BottomEnd),
                    expandedContent = { MapAttribution() },
                )

                ScaleBar(
                    metersPerDp = cameraState.metersPerDpAtTarget,
                    modifier = Modifier.align(Alignment.TopStart),
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.align(Alignment.TopEnd)) {
                    DisappearingCompassButton(cameraState = cameraState)
                    ElevatedButton(
                        onClick = ::goToCurrentLocation,
                        modifier = Modifier
                            .height(48.dp)
                            .width(48.dp),
                        contentPadding = PaddingValues(0.dp),
                        enabled = notificationGranted && locationGranted,
                    ) {
                        var icon = Icons.Outlined.GpsOff
                        if (notificationGranted) {
                            icon = if (onCurrentLocation) {
                                Icons.Outlined.GpsFixed
                            } else {
                                Icons.Outlined.GpsNotFixed
                            }
                        }
                        Icon(
                            imageVector = icon,
                            contentDescription = "Go to current location",
                        )
                    }
                }

                // Center start controls
                Column(
                    modifier = Modifier.align(Alignment.CenterStart),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ElevatedButton(
                        onClick = {
                            val current = cameraState.position
                            val newPosition = CameraPosition(
                                target = current.target,
                                zoom = current.zoom + 1.0,
                                tilt = current.tilt,
                                bearing = current.bearing,
                            )

                            coroutineScope.launch {
                                cameraState.animateTo(newPosition)
                            }
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .width(48.dp),
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "Zoom in",
                        )
                    }
                    ElevatedButton(
                        onClick = {
                            val current = cameraState.position
                            val newPosition = CameraPosition(
                                target = current.target,
                                zoom = current.zoom - 1.0,
                                tilt = current.tilt,
                                bearing = current.bearing,
                            )

                            coroutineScope.launch {
                                cameraState.animateTo(newPosition)
                            }
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .width(48.dp),
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Remove,
                            contentDescription = "Zoom out",
                        )
                    }
                    ElevatedButton(
                        onClick = {
                            fitMapBounds(allPositions)
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .width(48.dp),
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FitScreen,
                            contentDescription = "Fit map to bounds",
                        )
                    }
                }
            }
        }
    }
}
