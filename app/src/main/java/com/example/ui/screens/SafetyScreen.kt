package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.LanguageHelper
import com.example.ui.JarvisMainViewModel
import com.example.ui.theme.*

@Composable
fun SafetyScreen(
    viewModel: JarvisMainViewModel
) {
    val contacts by viewModel.emergencyContacts.collectAsStateWithLifecycle()
    val lastGps by viewModel.lastGps.collectAsStateWithLifecycle()
    val sirenActive by viewModel.sirenActive.collectAsStateWithLifecycle()
    val journeySec by viewModel.safeJourneyRemainingSec.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()

    var cName by remember { mutableStateOf("") }
    var cPhone by remember { mutableStateOf("") }
    var cRelation by remember { mutableStateOf("") }
    var medId by remember(settings.emergencyMedicalId) { mutableStateOf(settings.emergencyMedicalId) }
    var journeyMins by remember { mutableStateOf("20") }
    var safetyArmed by remember { mutableStateOf(false) }

    val locPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) viewModel.fetchSafetyLocation()
        else viewModel.showBanner("دسترسی موقعیت مکانی رد شد.")
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            JarvisGlassCard(borderColor = CrimsonAlert.copy(alpha = 0.65f), modifier = Modifier.fillMaxWidth()) {
                Text("مرکز ایمنی و وضعیت اضطراری", style = MaterialTheme.typography.titleLarge, color = CrimsonAlert)
                Text(
                    "برای جلوگیری از فعال‌سازی تصادفی، ابتدا ضامن ایمنی را فعال و سپس دکمه هشدار را لمس کنید. هیچ پیامکی بدون تایید نهایی شما ارسال نمی‌شود.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("ضامن جلوگیری از لمس تصادفی", color = TextPrimary)
                    Switch(checked = safetyArmed, onCheckedChange = { safetyArmed = it })
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    JarvisPrimaryButton(
                        text = "ارسال هشدار با موقعیت",
                        icon = Icons.Default.Warning,
                        enabled = safetyArmed,
                        accentColor = CrimsonAlert,
                        modifier = Modifier.weight(1f).testTag("emergency_alert_btn"),
                        onClick = { viewModel.triggerConfirmedEmergencyAlert() }
                    )
                    OutlinedButton(
                        onClick = { viewModel.toggleSiren() },
                        modifier = Modifier.height(50.dp)
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = if (sirenActive) CrimsonAlert else CyberGold)
                        Spacer(Modifier.width(4.dp))
                        Text(if (sirenActive) "توقف آژیر" else "آژیر")
                    }
                }
            }
        }

        item {
            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("موقعیت مکانی GPS و وضعیت باتری", style = MaterialTheme.typography.titleMedium, color = HolographicCyan)
                Spacer(Modifier.height(6.dp))
                Text(
                    "باتری: ${LanguageHelper.toPersianDigits(telemetry.batteryPercent.toString())}٪ • شبکه: ${telemetry.networkTypeFa}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                if (lastGps != null) {
                    Text(
                        "مختصات: ${lastGps!!.latitude}, ${lastGps!!.longitude} (دقت ${lastGps!!.accuracyMeters.toInt()}m)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = EmeraldPulse
                    )
                }
                Spacer(Modifier.height(8.dp))
                JarvisPrimaryButton(
                    text = "بروزرسانی موقعیت GPS",
                    icon = Icons.Default.MyLocation,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        locPermLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    }
                )
            }
        }

        item {
            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("تایمر سفر امن و اعلام رسیدن", style = MaterialTheme.typography.titleMedium, color = EmeraldPulse)
                if (journeySec > 0) {
                    Text(
                        "سفر امن فعال — زمان باقیمانده: ${LanguageHelper.toPersianDigits("${journeySec / 60}:${(journeySec % 60).toString().padStart(2, '0')}")}",
                        style = MaterialTheme.typography.titleLarge,
                        color = CyberGold
                    )
                    Spacer(Modifier.height(8.dp))
                    JarvisPrimaryButton(
                        text = "به مقصد رسیدم (تایید ایمنی)",
                        icon = Icons.Default.CheckCircle,
                        accentColor = EmeraldPulse,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { viewModel.confirmSafeArrival() }
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = journeyMins,
                            onValueChange = { journeyMins = it },
                            label = { Text("مدت سفر (دقیقه)") },
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = { viewModel.startSafeJourney(journeyMins.toIntOrNull() ?: 20) }) {
                            Text("شروع سفر امن")
                        }
                    }
                }
            }
        }

        item {
            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("کارت شناسایی و اطلاعات پزشکی اضطراری (آفلاین)", style = MaterialTheme.typography.titleMedium, color = CyberGold)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = medId,
                    onValueChange = { medId = it },
                    label = { Text("گروه خونی، آلرژی یا یادداشت پزشکی") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Button(onClick = { viewModel.updateEmergencyMedicalId(medId) }) {
                    Text("ذخیره کارت اضطراری")
                }
            }
        }

        item {
            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text("مدیریت مخاطبین اضطراری", style = MaterialTheme.typography.titleMedium, color = NeonPurple)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = cName, onValueChange = { cName = it }, label = { Text("نام") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = cPhone, onValueChange = { cPhone = it }, label = { Text("شماره تلفن") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = cRelation, onValueChange = { cRelation = it }, label = { Text("نسبت") }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                JarvisPrimaryButton(
                    text = "افزودن مخاطب اضطراری",
                    icon = Icons.Default.PersonAdd,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        viewModel.addEmergencyContact(cName, cPhone, cRelation)
                        cName = ""; cPhone = ""; cRelation = ""
                    }
                )
            }
        }

        items(contacts, key = { it.id }) { c ->
            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("${c.name} (${c.relation})", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text(c.phone, style = MaterialTheme.typography.bodyMedium, color = HolographicCyan)
                    }
                    IconButton(onClick = { viewModel.deleteEmergencyContact(c.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "حذف مخاطب", tint = CrimsonAlert)
                    }
                }
            }
        }
    }
}
