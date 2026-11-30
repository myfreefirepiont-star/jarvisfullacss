package com.example.service.device

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import android.view.KeyEvent
import com.example.domain.DeviceTelemetry
import com.example.domain.InstalledAppInfo

class DeviceControlManager(private val context: Context) {

    @Volatile
    private var torchState = false

    fun getTelemetry(): DeviceTelemetry {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork
        val caps = cm.getNetworkCapabilities(net)
        val isOnline = caps != null && (
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            ) || (caps != null && (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)))

        val (netFa, netEn) = when {
            caps == null -> "آفلاین" to "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "وای‌فای" to "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "داده موبایل" to "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "اترنت" to "Ethernet"
            else -> "متصل" to "Connected"
        }

        val stat = StatFs(Environment.getDataDirectory().path)
        val totalGb = (stat.blockCountLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)
        val freeGb = (stat.availableBlocksLong * stat.blockSizeLong) / (1024.0 * 1024.0 * 1024.0)

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val availRamMb = mi.availMem / (1024L * 1024L)

        return DeviceTelemetry(
            batteryPercent = batteryPct,
            isCharging = isCharging,
            isOnline = isOnline,
            networkTypeFa = netFa,
            networkTypeEn = netEn,
            freeStorageGb = freeGb,
            totalStorageGb = totalGb,
            availableRamMb = availRamMb,
            isTorchOn = torchState
        )
    }

    fun getInstalledApps(): List<InstalledAppInfo> {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }
        return resolved.mapNotNull { ri ->
            val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
            if (pkg == context.packageName) return@mapNotNull null
            val label = ri.loadLabel(pm).toString()
            InstalledAppInfo(label = label, packageName = pkg)
        }.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
    }

    fun launchAppByNameOrPackage(query: String): Result<String> {
        val q = query.trim().lowercase()
        if (q.isBlank()) return Result.failure(IllegalArgumentException("نام برنامه مشخص نیست."))
        val apps = getInstalledApps()
        val match = apps.firstOrNull {
            it.packageName.lowercase() == q || it.label.lowercase() == q
        } ?: apps.firstOrNull {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        } ?: return Result.failure(Exception("برنامه «$query» روی دستگاه پیدا نشد."))

        val launchIntent = context.packageManager.getLaunchIntentForPackage(match.packageName)
            ?: return Result.failure(Exception("امکان اجرای مستقیم ${match.label} وجود ندارد."))
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
        return Result.success("برنامه ${match.label} اجرا شد.")
    }

    fun setFlashlight(on: Boolean): Result<String> {
        return try {
            val camMgr = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = camMgr.cameraIdList.firstOrNull { id ->
                camMgr.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return Result.failure(Exception("فلاش دوربین روی این دستگاه یافت نشد."))
            camMgr.setTorchMode(cameraId, on)
            torchState = on
            Result.success(if (on) "چراغ قوه روشن شد." else "چراغ قوه خاموش شد.")
        } catch (e: Exception) {
            Result.failure(Exception("خطا در کنترل چراغ قوه: ${e.localizedMessage}"))
        }
    }

    fun adjustVolume(deltaPercent: Int): Result<String> {
        return try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val step = ((deltaPercent / 100f) * max).toInt().let { if (it == 0) if (deltaPercent > 0) 1 else -1 else it }
            val next = (cur + step).coerceIn(0, max)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, next, AudioManager.FLAG_SHOW_UI)
            val pct = if (max > 0) (next * 100) / max else 0
            Result.success("صدای رسانه روی $pct٪ تنظیم شد.")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getMediaVolumePercent(): Int {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val cur = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        return if (max > 0) (cur * 100) / max else 0
    }

    fun setMediaVolumePercent(percent: Int) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val target = ((percent.coerceIn(0, 100) / 100f) * max).toInt()
        am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
    }

    fun sendMediaKey(keyCode: Int): Result<String> {
        return try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            Result.success("فرمان پخش رسانه ارسال شد.")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun openDeviceSettings(target: String): Result<String> {
        val action = when (target.lowercase()) {
            "wifi", "internet", "وای‌فای" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Settings.Panel.ACTION_INTERNET_CONNECTIVITY
            } else {
                Settings.ACTION_WIFI_SETTINGS
            }
            "bluetooth", "بلوتوث" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display", "brightness", "صفحه", "نور" -> Settings.ACTION_DISPLAY_SETTINGS
            "battery", "باتری" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "sound", "volume", "صدا" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Settings.Panel.ACTION_VOLUME
            } else {
                Settings.ACTION_SOUND_SETTINGS
            }
            "battery_opt" -> Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
            "notifications" -> Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        return try {
            val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            Result.success("بخش تنظیمات دستگاه باز شد.")
        } catch (e: Exception) {
            Result.failure(Exception("امکان باز کردن این صفحه تنظیمات روی این دستگاه وجود ندارد."))
        }
    }

    fun openUrl(url: String): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openCameraApp(): Boolean {
        return try {
            val intent = Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
