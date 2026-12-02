package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import android.provider.Settings
import android.util.Log
import androidx.activity.result.IntentSenderRequest
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.LocationSettingsRequest
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

data class ResolvedLocation(
    val latitude: Double,
    val longitude: Double,
    val areaName: String,
    val fullAddress: String = "",
    val city: String = "",
    val postalCode: String = "",
    val accuracyMeters: Float? = null,
    val sourceLabel: String = "Live GPS"
)

object LocationHelper {
    private const val TAG = "LocationHelper"

    fun hasLocationPermission(context: Context): Boolean {
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return coarse || fine
    }

    /**
     * Returns true when device-level Location (GPS / Network location switch) is turned ON.
     */
    fun isLocationServicesEnabled(context: Context): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return false
        return runCatching { LocationManagerCompat.isLocationEnabled(lm) }.getOrDefault(false)
    }

    /**
     * Checks Google Play Services Location Settings and returns an [IntentSenderRequest]
     * to show Android's native "Turn on device location" dialog if GPS/Location is off.
     * Returns null if already satisfied or if no in-app resolution is available.
     */
    suspend fun checkLocationSettingsResolution(context: Context): IntentSenderRequest? {
        return try {
            val locationRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5_000L)
                .setMinUpdateIntervalMillis(2_000L)
                .build()
            val settingsRequest = LocationSettingsRequest.Builder()
                .addLocationRequest(locationRequest)
                .setAlwaysShow(true)
                .build()
            LocationServices.getSettingsClient(context)
                .checkLocationSettings(settingsRequest)
                .await()
            null
        } catch (e: ResolvableApiException) {
            IntentSenderRequest.Builder(e.resolution).build()
        } catch (e: Exception) {
            Log.w(TAG, "checkLocationSettings failed: ${e.message}")
            null
        }
    }

    fun openLocationSettings(context: Context) {
        try {
            val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "Could not open location settings: ${e.message}")
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(context: Context): ResolvedLocation? {
        if (!hasLocationPermission(context)) return null
        if (!isLocationServicesEnabled(context)) return null
        val fusedClient = LocationServices.getFusedLocationProviderClient(context)

        var source = "Live GPS"
        // Strategy 1: Fused High-Accuracy single current fix with timeout
        var location: Location? = withTimeoutOrNull(5000L) {
            try {
                val cts = CancellationTokenSource()
                fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token).await()
            } catch (e: Exception) {
                Log.w(TAG, "High-accuracy getCurrentLocation failed: ${e.message}")
                null
            }
        }?.takeIf { GeoUtils.hasValidCoordinates(it.latitude, it.longitude) }

        // Strategy 2: Fused balanced accuracy / cached lastLocation
        if (location == null) {
            location = withTimeoutOrNull(2500L) {
                try {
                    fusedClient.lastLocation.await()
                } catch (e: Exception) {
                    Log.w(TAG, "Fused lastLocation failed: ${e.message}")
                    null
                }
            }?.takeIf { GeoUtils.hasValidCoordinates(it.latitude, it.longitude) }
            if (location != null) source = "GPS Cache"
        }

        // Strategy 3: Active single-update LocationCallback request (wakes cold GPS/emulator providers)
        if (location == null) {
            location = requestSingleFusedUpdate(fusedClient)
                ?.takeIf { GeoUtils.hasValidCoordinates(it.latitude, it.longitude) }
            if (location != null) source = "Live GPS"
        }

        // Strategy 4: Native Android LocationManager fallback across GPS, Network, and Passive providers
        if (location == null) {
            location = getBestLocationManagerFix(context)
                ?.takeIf { GeoUtils.hasValidCoordinates(it.latitude, it.longitude) }
            if (location != null) source = "Device Location"
        }

        if (location == null) return null

        val details = reverseGeocodeDetails(context, location.latitude, location.longitude)
        return ResolvedLocation(
            latitude = location.latitude,
            longitude = location.longitude,
            areaName = details.areaName,
            fullAddress = details.fullAddress,
            city = details.city,
            postalCode = details.postalCode,
            accuracyMeters = if (location.hasAccuracy()) location.accuracy else null,
            sourceLabel = source
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestSingleFusedUpdate(
        fusedClient: com.google.android.gms.location.FusedLocationProviderClient
    ): Location? = withTimeoutOrNull(4500L) {
        suspendCancellableCoroutine { cont ->
            val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L)
                .setWaitForAccurateLocation(false)
                .setMaxUpdates(1)
                .build()

            val callback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    fusedClient.removeLocationUpdates(this)
                    if (cont.isActive) {
                        cont.resume(result.lastLocation)
                    }
                }
            }

            try {
                fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
            } catch (e: Exception) {
                Log.w(TAG, "requestLocationUpdates failed: ${e.message}")
                if (cont.isActive) cont.resume(null)
            }

            cont.invokeOnCancellation {
                try {
                    fusedClient.removeLocationUpdates(callback)
                } catch (_: Exception) {
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun getBestLocationManagerFix(context: Context): Location? {
        return try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                ?: return null
            val providers = listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            )
            providers.mapNotNull { provider ->
                try {
                    lm.getLastKnownLocation(provider)
                } catch (_: Exception) {
                    null
                }
            }.filter { GeoUtils.hasValidCoordinates(it.latitude, it.longitude) }
                .maxByOrNull { it.time }
        } catch (e: Exception) {
            Log.w(TAG, "LocationManager fallback failed: ${e.message}")
            null
        }
    }

    /**
     * Forward-geocodes a user-typed neighborhood, landmark, or city into real coordinates
     * and structured location details so distance and map pins stay accurate even without GPS.
     */
    suspend fun geocodeAddress(context: Context, query: String): ResolvedLocation? =
        withContext(Dispatchers.IO) {
            val cleanQuery = query.trim()
            if (cleanQuery.length < 2) return@withContext null
            try {
                if (!Geocoder.isPresent()) return@withContext null
                val geocoder = Geocoder(context, Locale.getDefault())
                val address = withTimeoutOrNull(4000L) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        suspendCancellableCoroutine<Address?> { cont ->
                            try {
                                geocoder.getFromLocationName(cleanQuery, 1) { list ->
                                    if (cont.isActive) cont.resume(list.firstOrNull())
                                }
                            } catch (e: Exception) {
                                if (cont.isActive) cont.resume(null)
                            }
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        geocoder.getFromLocationName(cleanQuery, 1)?.firstOrNull()
                    }
                } ?: return@withContext null

                if (!GeoUtils.hasValidCoordinates(address.latitude, address.longitude)) {
                    return@withContext null
                }

                val parsed = parseAddressDetails(address, address.latitude, address.longitude)
                ResolvedLocation(
                    latitude = address.latitude,
                    longitude = address.longitude,
                    areaName = parsed.areaName.ifBlank { cleanQuery.take(80) },
                    fullAddress = parsed.fullAddress.ifBlank { cleanQuery.take(140) },
                    city = parsed.city,
                    postalCode = parsed.postalCode,
                    accuracyMeters = null,
                    sourceLabel = "Verified Address"
                )
            } catch (e: Exception) {
                Log.w(TAG, "Forward geocode failed for '$cleanQuery': ${e.message}")
                null
            }
        }

    private data class ParsedAddress(
        val areaName: String,
        val fullAddress: String,
        val city: String,
        val postalCode: String
    )

    private suspend fun reverseGeocodeDetails(
        context: Context,
        latitude: Double,
        longitude: Double
    ): ParsedAddress = withContext(Dispatchers.IO) {
        val fallbackCoords = formatCoordsFallback(latitude, longitude)
        try {
            if (!Geocoder.isPresent()) {
                return@withContext ParsedAddress(
                    areaName = fallbackCoords,
                    fullAddress = GeoUtils.formatCoordinates(latitude, longitude),
                    city = "",
                    postalCode = ""
                )
            }
            val geocoder = Geocoder(context, Locale.getDefault())
            val address = withTimeoutOrNull(3500L) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    suspendCancellableCoroutine<Address?> { cont ->
                        try {
                            geocoder.getFromLocation(latitude, longitude, 1) { list ->
                                if (cont.isActive) cont.resume(list.firstOrNull())
                            }
                        } catch (_: Exception) {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                } else {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
                }
            }
            if (address != null) {
                parseAddressDetails(address, latitude, longitude)
            } else {
                ParsedAddress(
                    areaName = fallbackCoords,
                    fullAddress = GeoUtils.formatCoordinates(latitude, longitude),
                    city = "",
                    postalCode = ""
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Reverse geocode failed: ${e.message}")
            ParsedAddress(
                areaName = fallbackCoords,
                fullAddress = GeoUtils.formatCoordinates(latitude, longitude),
                city = "",
                postalCode = ""
            )
        }
    }

    private fun parseAddressDetails(
        address: Address,
        latitude: Double,
        longitude: Double
    ): ParsedAddress {
        val street = listOfNotNull(
            address.featureName?.takeIf { it.isNotBlank() && !it.all { ch -> ch.isDigit() } },
            address.thoroughfare?.takeIf { it.isNotBlank() }
        ).distinct().firstOrNull()

        val areaParts = listOfNotNull(
            address.subLocality?.takeIf { it.isNotBlank() },
            address.locality?.takeIf { it.isNotBlank() },
            address.subAdminArea?.takeIf { it.isNotBlank() },
            address.adminArea?.takeIf { it.isNotBlank() }
        ).distinct()

        val areaName = if (areaParts.isNotEmpty()) {
            areaParts.take(2).joinToString(", ").take(80)
        } else {
            formatCoordsFallback(latitude, longitude)
        }

        val fullLine = try {
            address.getAddressLine(0)?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        } ?: listOfNotNull(
            street,
            address.subLocality?.takeIf { it.isNotBlank() },
            address.locality?.takeIf { it.isNotBlank() },
            address.adminArea?.takeIf { it.isNotBlank() },
            address.postalCode?.takeIf { it.isNotBlank() }
        ).distinct().joinToString(", ")

        return ParsedAddress(
            areaName = areaName,
            fullAddress = fullLine.ifBlank { GeoUtils.formatCoordinates(latitude, longitude) }.take(150),
            city = (address.locality ?: address.subAdminArea ?: address.adminArea ?: "").take(60),
            postalCode = (address.postalCode ?: "").take(20)
        )
    }

    private fun formatCoordsFallback(lat: Double, lng: Double): String {
        return String.format(Locale.US, "GPS %.4f, %.4f", lat, lng)
    }
}
