package me.rhunk.snapenhance.ui.manager.pages.scripting

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.rhunk.snapenhance.scripting.*
import me.rhunk.snapenhance.ui.manager.*
import androidx.compose.foundation.text.selection.SelectionContainer
import me.rhunk.snapenhance.common.scripting.type.ModuleInfo

internal fun Routes.Route.explain(issue: ScriptIssue): String = when (issue.problem) {
    ScriptProblem.HEADER -> words("En-tête SE incomplet ou incorrect", "Incomplete or invalid SE header")
    ScriptProblem.NAME -> words("Nom requis en minuscules, avec _ uniquement", "Use lowercase letters and underscores for name")
    ScriptProblem.VERSION -> words("Champ version manquant", "Missing version field")
    ScriptProblem.AUTHOR -> words("Champ author manquant", "Missing author field")
    ScriptProblem.DUPLICATE -> words("Nom de module déjà utilisé", "Duplicate module name")
    ScriptProblem.READ -> words("Lecture impossible. Vérifie le dossier et l’encodage UTF-8.", "Check folder access and UTF-8 encoding.")
    ScriptProblem.SYNTAX -> words("Erreur de syntaxe JavaScript", "JavaScript syntax error")
    ScriptProblem.NESTING -> words("Trop de blocs imbriqués", "Too many nested blocks")
    ScriptProblem.LIMIT -> words("Le script dépasse 1 Mo", "Script larger than 1 MB")
    ScriptProblem.CHANGED -> words("Fichier modifié ou nom déjà pris", "File changed or name already in use")
    ScriptProblem.WRITE -> words("Écriture impossible", "Write failed")
    ScriptProblem.LOAD -> words("Échec du chargement dans Luna", "Failed to load in Luna")
    ScriptProblem.RUNTIME -> words("Erreur signalée pendant l’exécution dans Luna", "Runtime error reported in Luna")
}

internal fun Routes.Route.location(issue: ScriptIssue): String = buildString {
    if (issue.line > 0) append(words("Ligne ", "Line ") + issue.line)
    if (issue.column > 0) append(words(" · colonne ", " · column ") + issue.column)
}

internal fun Routes.Route.noticeText(notice: String) = when (notice) {
    "unstable" -> words("Version instable", "Unstable version")
    "ban_risk" -> words("Risque de bannissement", "Risk of a ban")
    "internal_behavior" -> words("Peut perturber Snapchat", "May disrupt Snapchat")
    else -> notice
}

private fun Routes.Route.targets(info: ModuleInfo): String =
    (info.executionSides ?: listOf("manager", "core")).joinToString { side ->
        when (side) {
            "manager" -> "Luna Snap"
            "core" -> "Snapchat"
            else -> words("Inconnu", "Unknown") + " ($side)"
        }
    }

@Composable
internal fun Routes.Route.ScriptAccess(
    file: ScriptFile,
    close: () -> Unit,
    reviewSource: () -> Unit,
    change: ((Boolean) -> Unit)?
) {
    val info = file.info ?: return
    val hasTarget = info.executionSides?.any { it == "manager" || it == "core" } != false
    val canAllow = !file.draft && file.issue == null && hasTarget && change != null
    val permissions = info.grantedPermissions.filter { it.isNotBlank() }.distinct()
    AlertDialog(
        onDismissRequest = close,
        title = { Text(words("Accès du script", "Script access"), fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(file.path + "  ·  v" + info.version, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                Text(info.name + "  ·  " + info.author)
                Text(words("Exécution", "Runs in"), fontWeight = FontWeight.Bold)
                Text(targets(info))
                Text(words("Accès déclarés", "Declared access"), fontWeight = FontWeight.Bold)
                if (permissions.isEmpty()) Text(words("Aucun accès déclaré", "None declared"))
                permissions.forEach {
                    Text(if (it == "unsafe-classloader") words("Accès direct aux classes Java", "Direct access to Java classes") else it,
                        color = Luna.gold)
                }
                info.notice.forEach { Text(noticeText(it), color = Luna.rose) }
                if (!hasTarget) Text(words("Aucune cible reconnue", "No recognized target"), color = Luna.rose)
                Text(words("Même sans accès déclaré, le code peut lire tes données et utiliser le réseau. L’autorisation vaut pour tout le script.",
                    "Even with no declared access, code can read your data and use the network. Approval covers the whole script."),
                    color = Luna.gold, lineHeight = 19.sp)
                Text("SHA-256", fontWeight = FontWeight.Bold)
                SelectionContainer { Text(file.digest.orEmpty(), fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 16.sp) }
                if (change != null) {
                    TextButton(onClick = reviewSource) { Text(words("Lire le code", "Read code")) }
                }
                if (canAllow && !file.approved) Text(words("Confirmer peut lancer cette version immédiatement dans Luna.",
                    "Confirming may run this version in Luna immediately."))
            }
        },
        confirmButton = {
            if (canAllow) {
                TextButton(onClick = { change?.invoke(!file.approved) }) {
                    Text(if (file.approved) words("Révoquer", "Revoke") else words("Autoriser", "Allow"))
                }
            }
        },
        dismissButton = { TextButton(onClick = close) { Text(words("Fermer", "Close")) } }
    )
}
