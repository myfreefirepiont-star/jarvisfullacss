package com.example.service.safety

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Calendar
import kotlin.coroutines.resume

data class GpsLocationResult(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float
) {
    fun googleMapsLink(): String = "https://maps.google.com/?q=$latitude,$longitude"
}

class SafetyLocationManager(private val context: Context) {

    private var sirenTone: ToneGenerator? = null

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @Suppress("MissingPermission")
    suspend fun fetchCurrentLocation(): Result<GpsLocationResult> {
        if (!hasLocationPermission()) {
            return Result.failure(SecurityException("مجوز دسترسی به موقعیت مکانی (GPS) داده نشده است."))
        }
        val client = LocationServices.getFusedLocationProviderClient(context)
        return suspendCancellableCoroutine { cont ->
            client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                .addOnSuccessListener { loc ->
                    if (loc != null && cont.isActive) {
                        cont.resume(Result.success(GpsLocationResult(loc.latitude, loc.longitude, loc.accuracy)))
                    } else if (cont.isActive) {
                        cont.resume(Result.failure(Exception("موقعیت GPS در حال حاضر در دسترس نیست (GPS یا اینترنت را بررسی کنید).")))
                    }
                }
                .addOnFailureListener { ex ->
                    if (cont.isActive) {
                        cont.resume(Result.failure(Exception("خطا در دریافت GPS: ${ex.localizedMessage}")))
                    }
                }
        }
    }

    fun toggleEmergencySiren(play: Boolean) {
        if (play) {
            runCatching {
                sirenTone?.release()
                sirenTone = ToneGenerator(AudioManager.STREAM_ALARM, 100).apply {
                    startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK, 15_000)
                }
            }
        } else {
            runCatching {
                sirenTone?.stopTone()
                sirenTone?.release()
            }
            sirenTone = null
        }
    }

    fun readTodayCalendarEvents(): List<String> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            return emptyList()
        }
        val list = mutableListOf<String>()
        val start = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
        }.timeInMillis
        val end = start + 24 * 60 * 60 * 1000L
        val projection = arrayOf(CalendarContract.Events.TITLE, CalendarContract.Events.DTSTART)
        val selection = "${CalendarContract.Events.DTSTART} >= ? AND ${CalendarContract.Events.DTSTART} <= ?"
        val args = arrayOf(start.toString(), end.toString())

        runCatching {
            context.contentResolver.query(
                CalendarContract.Events.CONTENT_URI,
                projection,
                selection,
                args,
                "${CalendarContract.Events.DTSTART} ASC"
            )?.use { c ->
                while (c.moveToNext() && list.size < 8) {
                    val title = c.getString(0) ?: continue
                    val dt = c.getLong(1)
                    val cal = Calendar.getInstance().apply { timeInMillis = dt }
                    val timeStr = String.format("%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
                    list.add("$timeStr — $title")
                }
            }
        }
        return list
    }
}
