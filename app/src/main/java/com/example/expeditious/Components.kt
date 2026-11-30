package com.example.expeditious

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File

@Composable
fun AirmailStripe() {
    val red = MaterialTheme.colorScheme.primary
    val blue = MaterialTheme.colorScheme.secondary
    val bg = MaterialTheme.colorScheme.surface
    Canvas(Modifier.fillMaxWidth().height(8.dp)) {
        drawRect(bg)
        val step = 28.dp.toPx()
        val h = size.height
        var x = -h
        var i = 0
        while (x < size.width + h) {
            val path = Path().apply {
                moveTo(x, h); lineTo(x + h, 0f); lineTo(x + h + step * 0.55f, 0f); lineTo(x + step * 0.55f, h); close()
            }
            drawPath(path, if (i % 2 == 0) red else blue)
            x += step; i++
        }
    }
}

@Composable
fun Heading(title: String, sub: String) {
    Column(Modifier.padding(bottom = 4.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
        Text(sub, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
fun Empty(text: String) {
    Text(
        text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(24.dp)
    )
}

@Composable
fun ErrorText(msg: String) {
    if (msg.isNotEmpty()) Text(msg, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
}

@Composable
fun ConfirmDelete(title: String, onYes: () -> Unit, onNo: () -> Unit, yesLabel: String = "Delete") {
    AlertDialog(
        onDismissRequest = onNo,
        title = { Text(title) },
        confirmButton = { TextButton(onClick = onYes) { Text(yesLabel) } },
        dismissButton = { TextButton(onClick = onNo) { Text("Cancel") } }
    )
}

@Composable
fun Photo(
    store: Store, name: String?, modifier: Modifier = Modifier,
    sample: Int = 1, scale: ContentScale = ContentScale.Crop, desc: String? = null
) {
    val bmp = remember(name, sample) { name?.let { store.loadBitmap(it, sample) } }
    if (bmp != null) Image(bmp, desc, modifier, contentScale = scale)
}

/** Take a photo with the system camera app (no camera permission needed) or pick one from the gallery. */
@Composable
fun PhotoPicker(store: Store, photo: String?, onPhoto: (String?) -> Unit) {
    val ctx = LocalContext.current
    var camUri by remember { mutableStateOf<Uri?>(null) }

    fun accept(uri: Uri) {
        store.importPhoto(uri)?.let { n ->
            photo?.let { store.deletePhoto(it) }
            onPhoto(n)
        }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = camUri
        if (ok && u != null) accept(u)
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u ->
        if (u != null) accept(u)
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (photo != null) {
            Photo(
                store, photo,
                Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(6.dp)),
                desc = "Selected photo preview"
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                val f = File(ctx.cacheDir, "capture.jpg").apply { createNewFile() }
                val u = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
                camUri = u
                camera.launch(u)
            }) { Text("Take photo") }
            OutlinedButton(onClick = {
                gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) { Text("Choose photo") }
        }
    }
}
