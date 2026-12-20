package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ui.VisionUiState
import com.example.ui.components.GlassPanel
import com.example.ui.components.HudBackground
import com.example.ui.components.HudTopBar
import com.example.ui.components.StatusPill
import com.example.ui.theme.CrimsonDenied
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HairlineSlate
import com.example.ui.theme.MutedBlueGrey
import com.example.ui.theme.PanelElevated
import com.example.ui.theme.VoidNavy

@Composable
fun VisionScreen(
    visionState: VisionUiState,
    onBack: () -> Unit,
    onAnalyzeImage: (Bitmap, String) -> Unit,
    onAnalyzeDocument: (String, String, String) -> Unit,
    onSpeakResult: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var docTitle by remember { mutableStateOf<String?>(null) }
    var docContent by remember { mutableStateOf<String?>(null) }
    var question by remember { mutableStateOf("") }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val bmp = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri))
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                }
            }.getOrNull()
            if (bmp != null) {
                docTitle = null
                docContent = null
                selectedBitmap = bmp
            }
        }
    }

    val cameraCapture = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bmp: Bitmap? ->
        if (bmp != null) {
            docTitle = null
            docContent = null
            selectedBitmap = bmp
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) cameraCapture.launch(null)
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val name = context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (c.moveToFirst() && idx >= 0) c.getString(idx) else null
            } ?: "Document"
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (!text.isNullOrBlank()) {
                selectedBitmap = null
                docTitle = name
                docContent = text
            }
        }
    }

    HudBackground(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            HudTopBar(title = "Vision Optics", subtitle = "PHOTO PICKER // CAMERA // SAF", moduleCode = "VIS", onBack = onBack)
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                                    PackageManager.PERMISSION_GRANTED
                                if (granted) cameraCapture.launch(null) else cameraPermLauncher.launch(Manifest.permission.CAMERA)
                            },
                            shape = RoundedCornerShape(4.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PanelElevated, contentColor = ElectricCyan),
                            modifier = Modifier.weight(1f).height(50.dp).testTag("vision_camera_btn")
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = "Capture photo")
                            Spacer(Modifier.padding(horizontal = 3.dp))
                            Text("CAM", style = MaterialTheme.typography.labelLarge)
                        }
                        Button(
                            onClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            shape = RoundedCornerShape(4.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PanelElevated, contentColor = ElectricCyan),
                            modifier = Modifier.weight(1f).height(50.dp).testTag("vision_gallery_btn")
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = "Pick image")
                            Spacer(Modifier.padding(horizontal = 3.dp))
                            Text("IMG", style = MaterialTheme.typography.labelLarge)
                        }
                        Button(
                            onClick = {
                                documentPicker.launch(arrayOf("text/plain", "text/markdown", "application/json", "text/csv"))
                            },
                            shape = RoundedCornerShape(4.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PanelElevated, contentColor = ElectricCyan),
                            modifier = Modifier.weight(1f).height(50.dp).testTag("vision_doc_btn")
                        ) {
                            Icon(Icons.Default.Description, contentDescription = "Pick text document")
                            Spacer(Modifier.padding(horizontal = 3.dp))
                            Text("DOC", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                item {
                    Text(
                        "Uses zero-permission Android Photo Picker & Storage Access Framework. Camera is never recorded continuously. For binary PDF OCR, capture a photo or pick a screenshot.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedBlueGrey
                    )
                }

                selectedBitmap?.let { bmp ->
                    item {
                        GlassPanel(modifier = Modifier.fillMaxWidth()) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Selected image for analysis",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(210.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        }
                    }
                }

                if (!docTitle.isNullOrBlank() && !docContent.isNullOrBlank()) {
                    item {
                        GlassPanel(modifier = Modifier.fillMaxWidth()) {
                            StatusPill("DOCUMENT LOADED", ElectricCyan)
                            Spacer(Modifier.height(6.dp))
                            Text(docTitle.orEmpty(), style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = docContent.orEmpty().take(320),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedBlueGrey
                            )
                        }
                    }
                }

                item {
                    OutlinedTextField(
                        value = question,
                        onValueChange = { question = it },
                        placeholder = { Text("Ask about image, OCR text, or summarize document…", color = MutedBlueGrey) },
                        modifier = Modifier.fillMaxWidth().testTag("vision_prompt_input"),
                        shape = RoundedCornerShape(4.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = HairlineSlate
                        )
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            val bmp = selectedBitmap
                            val doc = docContent
                            if (bmp != null) {
                                onAnalyzeImage(bmp, question)
                            } else if (!doc.isNullOrBlank()) {
                                onAnalyzeDocument(docTitle ?: "Document", doc, question)
                            }
                        },
                        enabled = selectedBitmap != null || !docContent.isNullOrBlank(),
                        shape = RoundedCornerShape(4.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = androidx.compose.ui.graphics.Color.White),
                        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("vision_analyze_btn")
                    ) {
                        Text("EXECUTE VISION ANALYSIS", style = MaterialTheme.typography.labelLarge)
                    }
                }

                item {
                    when (visionState) {
                        VisionUiState.Idle -> Unit
                        VisionUiState.Analyzing -> {
                            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    CircularProgressIndicator(color = ElectricCyan, strokeWidth = 2.dp)
                                    Text("Analyzing multimodal input…", style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                        is VisionUiState.Streaming -> {
                            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                                StatusPill("STREAMING ANALYSIS", ElectricCyan)
                                Spacer(Modifier.height(8.dp))
                                Text(visionState.text, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                        is VisionUiState.Success -> {
                            GlassPanel(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatusPill(visionState.modelUsed.uppercase(), ElectricCyan)
                                    Button(
                                        onClick = { onSpeakResult(visionState.text) },
                                        colors = ButtonDefaults.buttonColors(containerColor = PanelElevated, contentColor = ElectricCyan)
                                    ) {
                                        Text("Speak")
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(visionState.text, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                        is VisionUiState.Error -> {
                            GlassPanel(modifier = Modifier.fillMaxWidth(), borderColor = CrimsonDenied) {
                                Text(visionState.message, style = MaterialTheme.typography.bodyLarge, color = CrimsonDenied)
                            }
                        }
                    }
                }
            }
        }
    }
}
