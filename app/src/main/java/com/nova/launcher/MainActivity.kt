package com.nova.launcher

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import java.io.File

private val Bg = Color(0xFF0B0A14)
private val Panel = Color(0xFF15132A)
private val Panel2 = Color(0xFF1D1A3A)
private val Acc = Color(0xFF7C5CFF)
private val Acc2 = Color(0xFF2EE6C5)
private val Mute = Color(0xFF8C88B8)

data class VersionItem(val file: File, val label: String)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Acc, background = Bg, surface = Panel)) {
                NovaApp()
            }
        }
    }
}

private fun versionsDir(ctx: Context) =
    File(ctx.getExternalFilesDir(null), "versions").apply { mkdirs() }

private fun loadVersions(ctx: Context): List<VersionItem> =
    versionsDir(ctx).listFiles { f -> f.extension == "apk" }.orEmpty()
        .sortedByDescending { it.lastModified() }
        .map { f ->
            val info = ctx.packageManager.getPackageArchiveInfo(f.absolutePath, 0)
            VersionItem(f, info?.versionName ?: f.nameWithoutExtension)
        }

@Composable
fun NovaApp() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("nova", Context.MODE_PRIVATE) }
    var versions by remember { mutableStateOf(loadVersions(ctx)) }
    var selected by remember { mutableStateOf(prefs.getString("selected", null)) }
    var pkg by remember { mutableStateOf(prefs.getString("pkg", "") ?: "") }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = "v_${System.currentTimeMillis()}.apk"
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                File(versionsDir(ctx), name).outputStream().use { input.copyTo(it) }
            }
            versions = loadVersions(ctx)
        }
    }

    val current = versions.firstOrNull { it.file.name == selected }

    Column(
        Modifier.fillMaxSize().background(Bg).statusBarsPadding().navigationBarsPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Nova", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)

        Card(colors = CardDefaults.cardColors(containerColor = Panel2), shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp)) {
                Text("Выбрана версия", color = Mute, fontSize = 13.sp)
                Text(current?.label ?: "не выбрана", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }

        OutlinedTextField(
            value = pkg,
            onValueChange = { pkg = it; prefs.edit().putString("pkg", it).apply() },
            label = { Text("Имя пакета приложения") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Версии", color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            TextButton(onClick = {
                picker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream"))
            }) { Text("Добавить APK") }
        }

        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (versions.isEmpty()) {
                item { Text("Пока пусто. Добавь APK-файл нужной версии.", color = Mute) }
            }
            items(versions) { v ->
                val sel = v.file.name == selected
                Card(
                    colors = CardDefaults.cardColors(containerColor = if (sel) Panel2 else Panel),
                    border = BorderStroke(1.dp, if (sel) Acc else Color(0xFF2B2757)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().clickable {
                        selected = v.file.name
                        prefs.edit().putString("selected", v.file.name).apply()
                    }
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(v.label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("${v.file.length() / 1_000_000} МБ", color = Mute, fontSize = 12.sp)
                        }
                        TextButton(onClick = {
                            v.file.delete()
                            if (selected == v.file.name) selected = null
                            versions = loadVersions(ctx)
                        }) { Text("Удалить", color = Mute) }
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                enabled = current != null,
                onClick = { current?.let { installApk(ctx, it.file) } },
                modifier = Modifier.weight(1f).height(54.dp),
                shape = RoundedCornerShape(16.dp)
            ) { Text("Установить") }
            Button(
                onClick = { launchApp(ctx, pkg) },
                modifier = Modifier.weight(1f).height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Acc2, contentColor = Color(0xFF07131A))
            ) { Text("Запустить", fontWeight = FontWeight.ExtraBold) }
        }
    }
}

private fun installApk(ctx: Context, file: File) {
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    ctx.startActivity(intent)
}

private fun launchApp(ctx: Context, pkg: String) {
    val intent = ctx.packageManager.getLaunchIntentForPackage(pkg.trim())
    if (intent == null) {
        Toast.makeText(ctx, "Приложение не установлено или имя пакета неверное", Toast.LENGTH_LONG).show()
    } else {
        ctx.startActivity(intent)
    }
}
