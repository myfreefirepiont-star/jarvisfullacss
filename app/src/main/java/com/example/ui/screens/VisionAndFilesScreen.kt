package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.domain.LanguageHelper
import com.example.ui.JarvisMainViewModel
import com.example.ui.theme.*
import java.io.File

@Composable
fun VisionAndFilesScreen(
    viewModel: JarvisMainViewModel
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val clipboard = LocalClipboardManager.current

    val visionResult by viewModel.visionResult.collectAsStateWithLifecycle()
    val visionBusy by viewModel.visionBusy.collectAsStateWithLifecycle()
    val history by viewModel.visionHistory.collectAsStateWithLifecycle()
    val docs by viewModel.importedDocs.collectAsStateWithLifecycle()

    var subTab by remember { mutableIntStateOf(0) } // 0: Vision & OCR, 1: Compare, 2: Smart Files & PDF
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var compareUri1 by remember { mutableStateOf<Uri?>(null) }
    var compareUri2 by remember { mutableStateOf<Uri?>(null) }
    var customQuestion by remember { mutableStateOf("") }
    var showCamera by remember { mutableStateOf(false) }
    var docSearchQuery by remember { mutableStateOf("") }

    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    val picker1 = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) selectedUri = uri
    }
    val comparePicker1 = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) compareUri1 = uri
    }
    val comparePicker2 = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) compareUri2 = uri
    }
    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importDocument(uri)
    }
    val camPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) showCamera = true else viewModel.showBanner("مجوز دوربین داده نشد.")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TabRow(
            selectedTabIndex = subTab,
            containerColor = DeepPurpleSurface,
            contentColor = NeonPurple
        ) {
            Tab(selected = subTab == 0, onClick = { subTab = 0 }, text = { Text("بینایی و OCR") })
            Tab(selected = subTab == 1, onClick = { subTab = 1 }, text = { Text("مقایسه تصویر") })
            Tab(selected = subTab == 2, onClick = { subTab = 2 }, text = { Text("فایل و PDF") })
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (subTab) {
                0 -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            JarvisPrimaryButton(
                                text = if (showCamera) "بستن دوربین" else "دوربین زنده",
                                icon = Icons.Default.CameraAlt,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    if (showCamera) showCamera = false
                                    else camPermLauncher.launch(Manifest.permission.CAMERA)
                                }
                            )
                            JarvisPrimaryButton(
                                text = "انتخاب از گالری",
                                icon = Icons.Default.PhotoLibrary,
                                accentColor = DeepRoyalPurple,
                                modifier = Modifier.weight(1f).testTag("pick_image_button"),
                                onClick = {
                                    showCamera = false
                                    picker1.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                            )
                        }
                    }

                    if (showCamera) {
                        item {
                            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                                AndroidView(
                                    factory = { ctx ->
                                        val pv = PreviewView(ctx)
                                        val future = ProcessCameraProvider.getInstance(ctx)
                                        future.addListener({
                                            val provider = future.get()
                                            val preview = Preview.Builder().build().also {
                                                it.surfaceProvider = pv.surfaceProvider
                                            }
                                            val capture = ImageCapture.Builder().build()
                                            imageCapture = capture
                                            runCatching {
                                                provider.unbindAll()
                                                provider.bindToLifecycle(
                                                    lifecycleOwner,
                                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                                    preview,
                                                    capture
                                                )
                                            }
                                        }, ContextCompat.getMainExecutor(ctx))
                                        pv
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(240.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                )
                                Spacer(Modifier.height(10.dp))
                                JarvisPrimaryButton(
                                    text = "گرفتن عکس برای تحلیل",
                                    icon = Icons.Default.Camera,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        val cap = imageCapture ?: return@JarvisPrimaryButton
                                        val outFile = File(context.cacheDir, "cam_${System.currentTimeMillis()}.jpg")
                                        val opts = ImageCapture.OutputFileOptions.Builder(outFile).build()
                                        cap.takePicture(
                                            opts,
                                            ContextCompat.getMainExecutor(context),
                                            object : ImageCapture.OnImageSavedCallback {
                                                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                                    selectedUri = Uri.fromFile(outFile)
                                                    showCamera = false
                                                }
                                                override fun onError(exception: ImageCaptureException) {
                                                    viewModel.showBanner("خطا در ثبت عکس: ${exception.localizedMessage}")
                                                }
                                            }
                                        )
                                    }
                                )
                            }
                        }
                    }

                    if (selectedUri != null) {
                        item {
                            JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                                AsyncImage(
                                    model = selectedUri,
                                    contentDescription = "تصویر انتخابی",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(200.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                )
                                Spacer(Modifier.height(10.dp))
                                OutlinedTextField(
                                    value = customQuestion,
                                    onValueChange = { customQuestion = it },
                                    label = { Text("پرسش دلخواه درباره تصویر (اختیاری)") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { viewModel.analyzeImage(selectedUri!!, "OCR") },
                                        modifier = Modifier.weight(1f).testTag("ocr_persian_btn"),
                                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                                    ) { Text("OCR فارسی/انگلیسی") }

                                    Button(
                                        onClick = { viewModel.analyzeImage(selectedUri!!, "SCENE") },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColors(containerColor = DeepRoyalPurple)
                                    ) { Text("توضیح صحنه") }
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { viewModel.analyzeImage(selectedUri!!, "TRANSLATE") },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("ترجمه متن") }
                                    OutlinedButton(
                                        onClick = { viewModel.analyzeImage(selectedUri!!, "PRODUCT") },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("شناسایی کالا") }
                                    OutlinedButton(
                                        onClick = { viewModel.analyzeImage(selectedUri!!, "QUESTION", customQuestion) },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("پرسش") }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text("مقایسه هوشمند دو تصویر", style = MaterialTheme.typography.titleMedium, color = NeonPurple)
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { comparePicker1.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                    modifier = Modifier.weight(1f)
                                ) { Text(if (compareUri1 == null) "تصویر اول" else "تصویر ۱ ✓") }
                                OutlinedButton(
                                    onClick = { comparePicker2.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                    modifier = Modifier.weight(1f)
                                ) { Text(if (compareUri2 == null) "تصویر دوم" else "تصویر ۲ ✓") }
                            }
                            Spacer(Modifier.height(8.dp))
                            JarvisPrimaryButton(
                                text = "مقایسه دو تصویر",
                                enabled = compareUri1 != null && compareUri2 != null && !visionBusy,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { viewModel.compareTwoImages(compareUri1!!, compareUri2!!) }
                            )
                        }
                    }
                }

                2 -> {
                    item {
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text("مدیریت هوشمند فایل و PDF", style = MaterialTheme.typography.titleMedium, color = HolographicCyan)
                            Text(
                                "انتخاب ایمن از طریق Storage Access Framework (بدون نیاز به دسترسی عمومی حافظه)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                            Spacer(Modifier.height(10.dp))
                            JarvisPrimaryButton(
                                text = "انتخاب PDF یا سند متنی برای خلاصه و ترجمه",
                                icon = Icons.Default.UploadFile,
                                modifier = Modifier.fillMaxWidth().testTag("import_doc_button"),
                                onClick = {
                                    docPicker.launch(arrayOf("application/pdf", "text/*", "application/json"))
                                }
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = docSearchQuery,
                                onValueChange = { docSearchQuery = it },
                                label = { Text("جستجو در فایل‌های بارگذاری‌شده") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    val filteredDocs = docs.filter {
                        docSearchQuery.isBlank() ||
                            it.displayName.contains(docSearchQuery, ignoreCase = true) ||
                            it.extractedText.contains(docSearchQuery, ignoreCase = true)
                    }
                    items(filteredDocs) { d ->
                        JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(d.displayName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            Text(
                                "${d.mimeType} • ${LanguageHelper.toPersianDigits((d.sizeBytes / 1024).toString())} KB",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                            if (d.extractedText.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                JarvisBidiText(text = d.extractedText.take(220), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

            if (visionBusy) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(color = HolographicCyan, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("در حال تحلیل دقیق...", color = HolographicCyan)
                    }
                }
            }

            if (!visionResult.isNullOrBlank()) {
                item {
                    JarvisGlassCard(borderColor = HolographicCyan.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                        Text("نتیجه استخراج / تحلیل", style = MaterialTheme.typography.titleMedium, color = HolographicCyan)
                        Spacer(Modifier.height(6.dp))
                        JarvisBidiText(text = visionResult.orEmpty())
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                clipboard.setText(AnnotatedString(visionResult.orEmpty()))
                                viewModel.showBanner("متن کپی شد.")
                            }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("کپی")
                            }
                            OutlinedButton(onClick = { viewModel.speakText(visionResult.orEmpty()) }) {
                                Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("خواندن")
                            }
                            OutlinedButton(onClick = {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    action = Intent.ACTION_SEND
                                    putExtra(Intent.EXTRA_TEXT, visionResult.orEmpty())
                                    type = "text/plain"
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "اشتراک‌گذاری"))
                            }) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("اشتراک")
                            }
                        }
                    }
                }
            }

            if (history.isNotEmpty() && subTab == 0) {
                item {
                    Text("تاریخچه تحلیل تصویر", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                }
                items(history, key = { it.id }) { h ->
                    JarvisGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(h.analysisType, style = MaterialTheme.typography.labelLarge, color = NeonPurple)
                            Text(LanguageHelper.formatTime(h.createdAt, true), style = MaterialTheme.typography.labelSmall, color = TextMuted)
                        }
                        Spacer(Modifier.height(4.dp))
                        JarvisBidiText(text = h.summary, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
