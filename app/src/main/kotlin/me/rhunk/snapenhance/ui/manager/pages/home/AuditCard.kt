package me.rhunk.snapenhance.ui.manager.pages.home

import android.content.pm.PackageManager
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.rhunk.snapenhance.RemoteSideContext
import me.rhunk.snapenhance.ui.manager.Luna
import me.rhunk.snapenhance.ui.manager.LunaBadge
import me.rhunk.snapenhance.ui.util.OnLifecycleEvent

internal data class LocalChecks(val audit: FeatureAudit?, val module: ModuleVisibility, val recovery: Boolean)

private fun PackageManager.checkLegacyPackage(): ModuleVisibility = try {
    @Suppress("DEPRECATION")
    getPackageInfo("me.rhunk.snapenhance", 0)
    ModuleVisibility.DETECTED
} catch (_: PackageManager.NameNotFoundException) {
    ModuleVisibility.NOT_VISIBLE
} catch (_: RuntimeException) {
    ModuleVisibility.UNKNOWN
}

@Composable
internal fun RemoteSideContext.localChecks(refresh: Int): LocalChecks? {
    var resumed by remember { mutableIntStateOf(0) }
    OnLifecycleEvent { _, event -> if (event == Lifecycle.Event.ON_RESUME) resumed++ }
    val result by key(refresh, resumed) {
        produceState<LocalChecks?>(null) {
            if (resumed == 0) return@produceState
            val module = withContext(Dispatchers.IO) { androidContext.packageManager.checkLegacyPackage() }
            val recovery = config.needsRecovery
            val audit = if (recovery) null else try {
                FeatureAudit.inspect(config.root, sharedPreferences.getBoolean("debug_disable_feature_loading", false))
            } catch (_: RuntimeException) {
                // Incomplete or invalid settings must never produce an all-clear.
                null
            }
            value = LocalChecks(audit, module, recovery)
        }
    }
    return result
}

private typealias Words = (String, String) -> String

internal fun LegacyCheck.explanation(t: Words) = when (this) {
    LegacyCheck.GALLERY -> t("Menu présent. Luna ne peut pas garantir l’enregistrement dans le chat.",
        "Menu present. Luna cannot guarantee saving in chat.")
    LegacyCheck.PREVENT_SEND -> t("Blocage partiel. Certaines actions dépendent du moteur natif absent.",
        "Partial blocking. Some actions need the missing native engine.")
    LegacyCheck.VIDEO_LENGTH -> t("Le code est présent. La limite réelle reste à vérifier.",
        "Code present. The actual limit is unverified.")
    LegacyCheck.UNSAVEABLE -> t("Inactif sans le moteur natif. Ne compte pas sur cette protection.",
        "Inactive without the native engine. Do not rely on this protection.")
    LegacyCheck.STEALTH -> t("Aucun traitement trouvé pour cette règle. Effet non confirmé.",
        "No handler found for this rule. Effect unconfirmed.")
}

private fun Finding.description(t: Words) = when (this) {
    Finding.LOADING_DISABLED -> t("Le chargement des fonctionnalités est désactivé.", "Feature loading is disabled.")
    Finding.UNKNOWN_MODE -> t("Mode d’envoi inconnu. Vérifie le réglage de la galerie.", "Unknown send mode. Check the gallery setting.")
    Finding.AUTOMATIC_DURATION -> t("Durée automatique de 10 ms dans le code, contre 10 s dans le menu.",
        "Automatic duration is 10 ms in code, compared with 10 s in the menu.")
    Finding.SAVE_UNAVAILABLE -> t("Enregistrement non garanti. La durée automatique diffère aussi du menu.",
        "Saving is not guaranteed. The automatic duration also differs from the menu.")
    Finding.VIDEO_MENU_OFF -> t("Sélecteur vidéo actif, menu d’envoi désactivé.", "Video picker on, send menu off.")
    Finding.CAMERAS_OFF -> t("Les deux caméras sont désactivées.", "Both cameras are disabled.")
    Finding.OVERRIDDEN_RESOLUTION -> t("La résolution globale remplace les réglages par caméra.",
        "Custom resolution overrides the per-camera settings.")
    Finding.SKIP_WITHOUT_BUTTON -> t("Le passage automatique nécessite le bouton « Marquer comme vu ».",
        "Auto-skip needs the Mark as seen button.")
    Finding.DOWNLOAD_WITHOUT_PREVIEW -> t("Le bouton de téléchargement nécessite un aperçu média.",
        "The download button needs a media preview.")
    Finding.CAPTION_WITHOUT_PREVIEW -> t("Les légendes nécessitent un aperçu média.",
        "Captions need a media preview.")
    Finding.SAVE_WITHOUT_READ -> t("L’enregistrement à la lecture nécessite le bouton « Marquer comme lu ».",
        "Saving on read needs the Mark as read button.")
    Finding.UNSAVEABLE_UNAVAILABLE -> t("Luna ne peut pas empêcher l’enregistrement des messages.",
        "Luna cannot prevent saving messages.")
}

@Composable
internal fun AuditCard(checks: LocalChecks, report: DiagnosticReport, t: Words) {
    var open by rememberSaveable { mutableStateOf(false) }
    val audit = checks.audit
    val count = audit?.findings?.size
    val title = t("Envoi et conflits", "Sending and conflicts")
    val mode = when (audit?.gallery) {
        GalleryMode.OFF -> t("Menu désactivé", "Menu off")
        GalleryMode.ASK -> t("Toujours demander", "Always ask")
        GalleryMode.SNAP -> t("Snap automatique", "Automatic Snap")
        GalleryMode.SAVEABLE -> t("Snap enregistrable automatique", "Automatic saveable Snap")
        GalleryMode.AUDIO -> t("Vocal automatique", "Automatic voice note")
        GalleryMode.UNKNOWN -> t("Mode inconnu", "Unknown mode")
        null -> if (checks.recovery) t("Réglages à restaurer", "Restore settings")
            else t("Réglages illisibles", "Cannot read settings")
    }
    val summary = buildList {
        add(mode)
        if (count != null && count > 0) add(t("$count à vérifier", "$count to review"))
        if (checks.module == ModuleVisibility.DETECTED) add(t("SE détecté", "SE detected"))
    }.joinToString(" · ")
    val color = if (count != 0 || checks.module == ModuleVisibility.DETECTED) Luna.gold else Luna.lilac
    val scheme = MaterialTheme.colorScheme
    Surface(shape = Luna.shape, color = scheme.surface, border = BorderStroke(1.dp, scheme.outlineVariant)) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { open = true }.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            LunaBadge(Icons.Rounded.Tune, color)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Text(summary, color = color, fontSize = 13.sp, lineHeight = 18.sp)
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = Luna.muted)
        }
    }
    if (!open) return
    AlertDialog(onDismissRequest = { open = false }, title = { Text(title) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t("Galerie · $mode", "Gallery · $mode"), fontWeight = FontWeight.Bold)
            if (audit != null) {
                Text(t("La Galerie Luna ouvre le partage Android. « Toujours demander » prévoit un menu dans Snapchat pour les envois compatibles.",
                    "Luna Gallery uses Android sharing. With Always ask, the menu is intended to appear in Snapchat for eligible sends."))
                Text(t("Un média à la fois, sauf dans le chat. Le résultat reçu reste à vérifier.",
                    "One item at a time except in chat. The received result is unverified."), color = Luna.muted)
                HorizontalDivider()
                Text(t("Réglages locaux", "Local settings"), fontWeight = FontWeight.Bold)
                if (audit.findings.isEmpty()) Text(t("Aucun conflit relevé parmi les réglages vérifiés.",
                    "No conflicts among the settings checked."), color = Luna.muted)
                audit.findings.forEach { Text(it.description(t), color = Luna.gold) }
            }
            HorizontalDivider()
            Text("SE Extended / SnapEnhance", fontWeight = FontWeight.Bold)
            Text(when (checks.module) {
                ModuleVisibility.DETECTED -> t("Installé. Deux modules actifs sur Snapchat peuvent se gêner. Activation inconnue.",
                    "Installed. Two active modules in Snapchat may conflict. Activation unknown.")
                ModuleVisibility.NOT_VISIBLE -> t("Paquet d’origine non détecté. Les autres variantes ne sont pas vérifiées.",
                    "Original package not detected. Other variants are not checked.")
                ModuleVisibility.UNKNOWN -> t("Vérification indisponible.", "Check unavailable.")
            }, color = if (checks.module == ModuleVisibility.NOT_VISIBLE) Luna.muted else Luna.gold)
            HorizontalDivider()
            Text(t("Fonctions héritées", "Legacy features"), fontWeight = FontWeight.Bold)
            LegacyCheck.entries.forEach { check ->
                report.entries.firstOrNull { it.path == check.path }?.let { row ->
                    Column {
                        Text(row.name, fontWeight = FontWeight.SemiBold)
                        Text(check.explanation(t), color = Luna.muted)
                    }
                }
            }
        }
    }, confirmButton = { TextButton(onClick = { open = false }) { Text(t("Fermer", "Close")) } })
}
