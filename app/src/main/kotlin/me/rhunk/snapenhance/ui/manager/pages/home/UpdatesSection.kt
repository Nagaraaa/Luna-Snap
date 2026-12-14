package me.rhunk.snapenhance.ui.manager.pages.home

import android.os.Build
import android.text.format.Formatter
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavBackStackEntry
import me.rhunk.snapenhance.ui.manager.*
import me.rhunk.snapenhance.updates.*

class UpdatesSection : Routes.Route() {
    override val title: @Composable () -> Unit = {
        Text(words("Mises à jour", "Updates"), fontWeight = FontWeight.Bold, fontSize = 24.sp, letterSpacing = (-.65).sp)
    }

    override val content: @Composable (NavBackStackEntry) -> Unit = { entry ->
        val model = remember(entry) { ViewModelProvider(entry)[UpdateModel::class.java] }
        val sky = LocalSky.current.sky
        val releases = model.releases.orEmpty()
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { VersionCard(model) }
            model.newer?.let { latest -> item { Download(model, latest) } }
            item { Heading(words("Nouveautés", "What’s new")) }
            if (model.installed == "0.1.0") item {
                Surface(shape = Luna.shape, color = sky.surface) {
                    Column {
                        Highlight(Icons.Rounded.Star, Luna.gold, words("Favoris et filtres", "Favorites and filters"))
                        HorizontalDivider(Modifier.padding(start = 68.dp, end = 16.dp), color = sky.accent.copy(.10f))
                        Highlight(Icons.Rounded.Restore, Luna.mint, words("Sauvegardes et récupération", "Backups and recovery"))
                        HorizontalDivider(Modifier.padding(start = 68.dp, end = 16.dp), color = sky.accent.copy(.10f))
                        Highlight(Icons.Rounded.AutoAwesome, sky.accent, words("Ambiances et vibrations", "Themes and haptics"))
                    }
                }
            } else item {
                val notes = releases.firstOrNull { it.version.toString() == model.installed }?.notes
                Text(notes?.takeIf { it.isNotBlank() } ?: words("Aucune note de version", "No release notes"), color = Luna.muted)
            }
            if (releases.isNotEmpty()) {
                item { Heading(words("Versions GitHub", "GitHub releases")) }
                items(releases, key = { it.version.toString() }) { entry -> Notes(entry) }
            }
        }
    }

    @Composable private fun VersionCard(model: UpdateModel) {
        val sky = LocalSky.current.sky
        val tick = selectionTick()
        val checking = model.transfer == Transfer.CHECKING
        val failed = model.error == UpdateError.CHECK
        val status = when {
            checking -> words("Vérification…", "Checking…")
            failed -> words("Vérification impossible", "Could not check for updates")
            model.releases == null -> null
            model.releases.isNullOrEmpty() -> words("Aucune version stable publiée", "No stable releases yet")
            Version.parse(model.installed) == null -> words("Version de test", "Test build")
            model.newer == null -> words("À jour", "Up to date")
            else -> null
        }
        Box(Modifier.fillMaxWidth().clip(Luna.shape).border(1.dp, sky.accent.copy(.2f), Luna.shape)) {
            SkyPicture(sky, Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
                0f to sky.canvas.copy(.98f), .46f to sky.canvas.copy(.79f), 1f to sky.canvas.copy(.05f))))
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                0f to Color.Transparent, 1f to sky.canvas.copy(.63f))))
            Column(Modifier.fillMaxWidth().padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LunaMark(Modifier.size(24.dp), Color.White, sky.accent)
                    Text("Luna Snap", Modifier.padding(start = 8.dp), color = Color.White,
                        fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                }
                Text("v${model.installed}", Modifier.padding(top = 8.dp), fontWeight = FontWeight.Bold,
                    fontSize = 35.sp, lineHeight = 42.sp, letterSpacing = (-1).sp, color = Color.White)
                if (status != null) Text(status, Modifier.padding(top = 6.dp),
                    fontSize = 14.sp, color = if (failed) Luna.gold else Color.White)
                Button(onClick = { tick(); model.checkNow() }, enabled = model.transfer == Transfer.IDLE,
                    modifier = Modifier.padding(top = 16.dp).heightIn(min = 46.dp)) {
                    Icon(Icons.Rounded.Refresh, null, Modifier.size(19.dp))
                    Text(if (failed) words("Réessayer", "Retry") else words("Vérifier", "Check for updates"),
                        Modifier.padding(start = 7.dp))
                }
            }
        }
    }

    @Composable private fun Download(model: UpdateModel, release: Release) {
        val sky = LocalSky.current.sky
        val asset = release.asset
        val ctx = context.androidContext
        val idle = model.transfer == Transfer.IDLE
        val picker = if (LocalActivityResultRegistryOwner.current != null) {
            rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/vnd.android.package-archive")) {
                if (it != null) model.save(ctx, it)
            }
        } else null
        Surface(shape = Luna.shape, color = sky.surface) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(words("Version ${release.version} disponible", "Version ${release.version} available"),
                    fontWeight = FontWeight.Bold, fontSize = 18.sp)
                val notice = when {
                    model.error == UpdateError.CHECK -> words("Dernière vérification en échec", "Last check failed")
                    asset == null -> words("Aucun APK vérifiable", "No verifiable APK")
                    "arm64-v8a" !in Build.SUPPORTED_ABIS -> words("Version ARM64 uniquement", "ARM64 only")
                    picker == null -> words("Ouvre Luna Snap pour télécharger", "Open Luna Snap to download")
                    model.error == UpdateError.INTEGRITY -> words("Fichier refusé · Intégrité non vérifiée", "File rejected · Integrity check failed")
                    model.error == UpdateError.PACKAGE -> words("APK incompatible ou signature différente", "Incompatible APK or different signer")
                    model.error == UpdateError.SAVE -> words("Enregistrement impossible", "Could not save")
                    model.error == UpdateError.DOWNLOAD -> words("Téléchargement interrompu", "Download interrupted")
                    model.saved -> words("APK enregistré", "APK saved")
                    model.ready -> words("APK vérifié", "APK verified")
                    else -> null
                }
                if (notice != null) Text(notice, fontSize = 14.sp, color = when {
                    model.error != null -> Luna.gold
                    model.saved || model.ready -> Luna.mint
                    else -> Luna.muted
                })
                if (asset != null && picker != null && "arm64-v8a" in Build.SUPPORTED_ABIS &&
                    model.error != UpdateError.CHECK && !model.saved) {
                    when (model.transfer) {
                        Transfer.DOWNLOADING -> {
                            LinearProgressIndicator(progress = { model.progress / 100f }, modifier = Modifier.fillMaxWidth())
                            TextButton(onClick = model::cancel) { Text(words("Annuler", "Cancel") + " · ${model.progress} %") }
                        }
                        Transfer.SAVING -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        else -> if (model.ready) {
                            Button(enabled = idle, onClick = {
                                try { picker.launch(asset.name) } catch (_: Exception) { model.noPicker() }
                            }) { Text(words("Enregistrer l’APK", "Save APK")) }
                        } else Button(enabled = idle, onClick = { model.download(ctx) }) {
                            Text(words("Télécharger", "Download") + " · " + Formatter.formatShortFileSize(ctx, asset.size))
                        }
                    }
                }
            }
        }
    }

    @Composable private fun Heading(text: String) {
        Text(text, Modifier.padding(start = 3.dp, top = 5.dp), fontSize = 19.sp, fontWeight = FontWeight.Bold)
    }

    @Composable private fun Highlight(icon: ImageVector, tint: Color, label: String) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically) {
            LunaBadge(icon, tint)
            Text(label, Modifier.padding(start = 13.dp), fontWeight = FontWeight.Medium, fontSize = 15.sp)
        }
    }

    @Composable private fun Notes(release: Release) {
        var open by rememberSaveable(release.version.toString()) { mutableStateOf(false) }
        val tick = selectionTick()
        Surface(shape = Luna.shape, color = LocalSky.current.sky.surface) {
            Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { tick(); open = !open }.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("v${release.version}", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        if (open) words("Replier", "Collapse") else words("Déplier", "Expand"), tint = Luna.muted)
                }
                if (open) Text(release.notes.ifBlank { words("Aucune note de version", "No release notes") },
                    Modifier.padding(top = 10.dp), color = Luna.muted, fontSize = 14.sp, lineHeight = 20.sp)
            }
        }
    }
}
