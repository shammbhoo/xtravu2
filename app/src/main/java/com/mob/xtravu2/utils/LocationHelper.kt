package com.mob.xtravu2.utils
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.app.ActivityCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import org.json.JSONObject

class LocationHelper(private val context: Context) {

    private val fusedLocationClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)

    @SuppressLint("MissingPermission")
    fun getLocationJson(callback: (JSONObject?) -> Unit) {
        // Check permissions
        val hasFineLocation = ActivityCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        
        val hasCoarseLocation = ActivityCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasFineLocation && !hasCoarseLocation) {
            android.util.Log.w("LocationHelper", "Location permissions not granted")
            callback(null) // permission not granted
            return
        }

        if (!isLocationEnabled()) {
            android.util.Log.w("LocationHelper", "Device location is disabled")
            callback(null)
            return
        }

        android.util.Log.d("LocationHelper", "Permissions OK, requesting location...")

        // Try to get last known location first
        fusedLocationClient.lastLocation
            .addOnSuccessListener { location ->
                if (location != null) {
                    val json = JSONObject()
                    json.put("latitude", location.latitude)
                    json.put("longitude", location.longitude)
                    json.put("accuracy", location.accuracy)
                    json.put("time", location.time)
                    android.util.Log.d("LocationHelper", "Last location obtained: $json")
                    callback(json)
                } else {
                    android.util.Log.w("LocationHelper", "Last location is null, falling back to getCurrentLocation")
                    // Fallback to actively get a current fix
                    val cts = CancellationTokenSource()
                    fusedLocationClient.getCurrentLocation(
                        Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                        cts.token
                    ).addOnSuccessListener { current ->
                        if (current != null) {
                            val json = JSONObject()
                            json.put("latitude", current.latitude)
                            json.put("longitude", current.longitude)
                            json.put("accuracy", current.accuracy)
                            json.put("time", current.time)
                            android.util.Log.d("LocationHelper", "Current location obtained: $json")
                            callback(json)
                        } else {
                            android.util.Log.w("LocationHelper", "getCurrentLocation returned null")
                            callback(null)
                        }
                    }.addOnFailureListener { ex ->
                        android.util.Log.e("LocationHelper", "getCurrentLocation failed", ex)
                        callback(null)
                    }
                }
            }
            .addOnFailureListener { exception ->
                android.util.Log.e("LocationHelper", "Failed to get last location", exception)
                callback(null)
            }
    }

    private fun isLocationEnabled(): Boolean {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return runCatching {
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }.getOrDefault(false)
    }
}
