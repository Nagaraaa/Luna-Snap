package me.rhunk.snapenhance.ui.manager.pages.home

import android.os.Build
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavBackStackEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.rhunk.snapenhance.RemoteSideContext
import me.rhunk.snapenhance.common.BuildConfig
import me.rhunk.snapenhance.common.config.FeatureNotice
import me.rhunk.snapenhance.ui.manager.*

class DiagnosticSection : Routes.Route() {
    private val panel by lazy { DiagnosticPanel(context) }
    override val title: @Composable () -> Unit = { panel.Title() }
    override val topBarActions: @Composable RowScope.() -> Unit = { panel.Refresh() }
    override val content: @Composable (NavBackStackEntry) -> Unit = { panel.Content() }
}

/** Available before setup permissions. Closing the dialog leaves the setup step untouched. */
@Composable
internal fun SetupDiagnosticButton(context: RemoteSideContext, french: Boolean) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = { open = true }) {
            Icon(Icons.Rounded.MonitorHeart, null, Modifier.size(19.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (french) "Diagnostic" else "Diagnostics")
        }
    }
    if (open) Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val panel = remember(context) { DiagnosticPanel(context) }
        LunaMaterial(context) {
            Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                Column(Modifier.safeDrawingPadding()) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { open = false }) {
                            Icon(Icons.Rounded.Close, if (french) "Fermer" else "Close")
                        }
                        Box(Modifier.weight(1f)) { panel.Title() }
                        panel.Refresh()
                    }
                    panel.Content()
                }
            }
        }
    }
}

private class DiagnosticPanel(private val context: RemoteSideContext) {
    private var reload by mutableIntStateOf(0)
    private fun words(fr: String, en: String) = if (context.translation.loadedLocale.language == "fr") fr else en

    @Composable
    fun Title() {
        Text(words("Diagnostic", "Diagnostics"), fontSize = 24.sp, fontWeight = FontWeight.Bold)
    }

    @Composable
    fun Refresh() {
        IconButton(onClick = { reload++ }) {
            Icon(Icons.Rounded.Refresh, words("Actualiser la version", "Refresh version"))
        }
    }

    @Composable
    fun Content() {
        val installed = context.detectSnapchat(reload)
        val locale = context.translation.loadedLocale
        var simulated by rememberSaveable { mutableStateOf<Long?>(null) }
        var choose by remember { mutableStateOf(false) }
        var filter by rememberSaveable { mutableStateOf(DiagnosticFilter.VERSION) }
        var query by rememberSaveable { mutableStateOf("") }
        var detail by remember { mutableStateOf<String?>(null) }
        val code = simulated ?: installed?.code
        val report by key(code, locale) {
            produceState<DiagnosticReport?>(null) {
                value = withContext(Dispatchers.Default) {
                    DiagnosticReport.scan(context.config.root, code, context.translation::getOrNull)
                }
            }
        }
        val list = rememberLazyListState()
        LaunchedEffect(simulated, filter, query) {
            list.scrollToItem(if (query.isBlank()) 0 else 1)
        }

        Column(Modifier.fillMaxSize().imePadding()) {
            if (simulated != null) {
                Row(Modifier.fillMaxWidth().background(Luna.gold.copy(.10f)).padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Simulation · $simulated", color = Luna.gold, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f), fontSize = 14.sp)
                    TextButton(onClick = { simulated = null }) { Text(words("Quitter", "Exit")) }
                }
            }
            val data = report
            if (data == null || installed == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            } else {
                val rows = remember(data, filter, query) { data.select(filter, query) }
                LazyColumn(Modifier.fillMaxSize(), state = list,
                    contentPadding = PaddingValues(18.dp, 8.dp, 18.dp, 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        Overview(installed, simulated, data) { choose = true }
                    }
                    item {
                        Filters(data, filter, query, { filter = it }, { query = it })
                    }
                    if (rows.isEmpty()) item {
                        LunaEmpty(Icons.Rounded.Search, Luna.lilac, words("Aucun résultat", "No results"),
                            words("Essaie un autre filtre ou un autre mot.", "Try another filter or search term."))
                    }
                    items(rows, key = { it.path }) { row ->
                        FeatureRow(row) { detail = row.path }
                    }
                    item {
                        Text(words("Ces indications viennent des règles de Luna. Seul un essai peut confirmer le fonctionnement dans Snapchat.",
                            "These results use Luna’s rules. Actual behavior in Snapchat requires testing."),
                            color = Luna.muted, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(vertical = 6.dp))
                    }
                }
                data.entries.firstOrNull { it.path == detail }?.let {
                    Details(it, code, simulated != null) { detail = null }
                }
            }
        }
        if (choose) VersionDialog(simulated, { choose = false }) {
            simulated = it
            filter = DiagnosticFilter.VERSION
            query = ""
            choose = false
        }
    }

    @Composable
    private fun Overview(installed: SnapchatVersion, simulated: Long?, data: DiagnosticReport, choose: () -> Unit) {
        val sky = LocalSky.current.sky
        val code = simulated ?: installed.code
        val name = when {
            simulated == DiagnosticReport.SAMPLE_CODE -> DiagnosticReport.SAMPLE_NAME
            simulated != null -> "Code $simulated"
            installed.failed -> words("Version inconnue", "Unknown version")
            code == null -> words("Non détecté", "Not detected")
            else -> installed.name ?: "Code $code"
        }
        Box(Modifier.fillMaxWidth().clip(Luna.shape).background(sky.surface)) {
            Image(painterResource(sky.art), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
                listOf(Color(0xFA0C1024), Color(0xBE0C1024), Color(0x230C1024)))))
            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                Text(if (simulated == null) "SNAPCHAT" else "SNAPCHAT  ·  SIMULATION",
                    color = if (simulated == null) sky.accent else Luna.gold, fontSize = 11.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                Text(name, Modifier.padding(vertical = 4.dp), color = Color.White,
                    fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 30.sp)
                val prefix = if (code != null && !name.startsWith("Code ")) "Code $code  ·  " else ""
                Text("${prefix}Android ${Build.VERSION.RELEASE}  ·  Luna ${BuildConfig.VERSION_NAME}",
                    color = Color(0xFFE0DEFA), fontSize = 13.sp, lineHeight = 18.sp)
                Spacer(Modifier.height(12.dp))
                Button(onClick = choose) {
                    Icon(Icons.AutoMirrored.Rounded.CompareArrows, null, Modifier.size(19.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(if (simulated == null) words("Simuler une version", "Simulate a version")
                        else words("Changer de version", "Change version"))
                }
            }
        }
        val total = data.select(DiagnosticFilter.VERSION).size
        val summary = when {
            total == 0 -> words("Aucune règle de version définie.", "No version rules defined.")
            code == null -> words("Version inconnue. Les restrictions restent en place.",
                "Unknown version. Restrictions still apply.")
            data.blocked + data.warnings == 0 -> words("Les $total règles de version sont respectées.",
                "All $total version rules are satisfied.")
            else -> listOfNotNull(
                when (data.blocked) {
                    0 -> null
                    1 -> words("1 réglage bloqué", "1 blocked setting")
                    else -> words("${data.blocked} réglages bloqués", "${data.blocked} blocked settings")
                },
                when (data.warnings) {
                    0 -> null
                    1 -> words("1 avertissement", "1 warning")
                    else -> words("${data.warnings} avertissements", "${data.warnings} warnings")
                }
            ).joinToString("  ·  ")
        }
        Text(summary, Modifier.padding(top = 16.dp), fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 22.sp)
        val hint = when {
            simulated != null -> words("Aucun réglage ne sera modifié.", "Settings stay unchanged.")
            installed.changed ->
                words("Version modifiée. Relance Luna pour actualiser les réglages.", "Version changed. Restart Luna to refresh settings.")
            code == null -> words("Tu peux tester un code de version sans installer Snapchat.", "Try a version code without installing Snapchat.")
            else -> words("Les règles concernent $total réglages sur ${data.entries.size}.",
                "Version rules cover $total of ${data.entries.size} settings.")
        }
        Text(hint, Modifier.padding(top = 3.dp), color = Luna.muted, fontSize = 13.sp, lineHeight = 18.sp)
    }

    @Composable
    private fun Filters(data: DiagnosticReport, filter: DiagnosticFilter, query: String,
                        select: (DiagnosticFilter) -> Unit, search: (String) -> Unit) {
        val focus = LocalFocusManager.current
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (option in DiagnosticFilter.entries) {
                val label = when (option) {
                    DiagnosticFilter.VERSION -> "Version"
                    DiagnosticFilter.UNSTABLE -> words("Instables", "Unstable")
                    DiagnosticFilter.ALL -> words("Tout", "All")
                }
                FilterChip(selected = option == filter, onClick = { select(option) },
                    label = { Text("$label  ${data.select(option).size}", fontSize = 13.sp) }, shape = CircleShape)
            }
        }
        OutlinedTextField(value = query, onValueChange = search, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp), shape = CircleShape,
            placeholder = { Text(words("Filtrer les réglages", "Filter settings"), fontSize = 15.sp) },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = if (query.isBlank()) null else {{
                IconButton(onClick = { search("") }) {
                    Icon(Icons.Rounded.Close, words("Effacer la recherche", "Clear search"))
                }
            }},
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface))
    }

    private fun statusText(row: FeatureDiagnostic) = when (row.status) {
        VersionStatus.BLOCKED -> words("Bloqué", "Blocked")
        VersionStatus.WARNING -> words("Avertissement", "Warning")
        VersionStatus.UNKNOWN -> if (row.rule?.isDisabled == true)
            words("Verrouillé par précaution", "Locked as a precaution") else words("À vérifier", "Unknown")
        VersionStatus.IN_RANGE -> words("Dans la plage prévue", "Within range")
        VersionStatus.NO_RULE -> words("Sans règle de version", "No version rule")
    }

    private fun statusColor(status: VersionStatus) = when (status) {
        VersionStatus.BLOCKED -> Luna.rose
        VersionStatus.WARNING -> Luna.gold
        VersionStatus.UNKNOWN -> Luna.sky
        VersionStatus.IN_RANGE -> Luna.mint
        VersionStatus.NO_RULE -> Luna.muted
    }

    @Composable
    private fun FeatureRow(row: FeatureDiagnostic, open: () -> Unit) {
        val scheme = MaterialTheme.colorScheme
        val color = statusColor(row.status)
        Row(Modifier.fillMaxWidth().clip(Luna.shape).background(scheme.surface)
            .border(1.dp, scheme.outlineVariant, Luna.shape).clickable(role = Role.Button, onClick = open)
            .padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            val icon = when (row.status) {
                VersionStatus.BLOCKED -> Icons.Rounded.Lock
                VersionStatus.WARNING -> Icons.Rounded.WarningAmber
                VersionStatus.UNKNOWN -> Icons.AutoMirrored.Rounded.HelpOutline
                VersionStatus.IN_RANGE -> Icons.Rounded.Check
                VersionStatus.NO_RULE -> Icons.Rounded.Info
            }
            LunaBadge(icon, color)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(row.section, color = Luna.muted, fontSize = 12.sp, lineHeight = 16.sp)
                Text(row.name, modifier = Modifier.padding(vertical = 2.dp), fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp, lineHeight = 19.sp)
                val notice = when {
                    row.unstableGroup != null -> words("  ·  Catégorie instable", "  ·  Unstable category")
                    FeatureNotice.UNSTABLE in row.notices -> words("  ·  Instable", "  ·  Unstable")
                    else -> ""
                }
                Text(statusText(row) + notice,
                    color = color, fontSize = 13.sp, lineHeight = 18.sp)
            }
            Icon(Icons.Rounded.ChevronRight, null, tint = Luna.muted)
        }
    }

    @Composable
    private fun Details(row: FeatureDiagnostic, code: Long?, simulated: Boolean, close: () -> Unit) {
        AlertDialog(onDismissRequest = close, title = {
            Text(row.name, fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
        }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(row.section, color = Luna.muted)
                Text(if (simulated) "Simulation · $code" else code?.let { "Snapchat · $it" }
                    ?: words("Version inconnue", "Unknown version"))
                Text(statusText(row), color = statusColor(row.status), fontWeight = FontWeight.Bold)
                val rule = row.rule
                if (rule == null) {
                    Text(words("Luna ne précise aucune version pour ce réglage. Sa compatibilité reste à vérifier.",
                        "Luna lists no version for this setting. Compatibility is unverified."))
                } else {
                    rule.minVersion?.let { (name, bound) ->
                        Text(words("Après $name (code > $bound)", "After $name (code > $bound)"))
                    }
                    rule.maxVersion?.let { (name, bound) ->
                        Text(words("Avant $name (code < $bound)", "Before $name (code < $bound)"))
                    }
                    Text(when {
                        row.status == VersionStatus.IN_RANGE -> words("La version respecte la règle. Le fonctionnement reste à vérifier.",
                            "The version meets the rule. Actual behavior is unverified.")
                        rule.isDisabled -> words("Luna verrouille ce réglage hors de cette plage ou si la version est inconnue.",
                            "Luna locks this setting outside the range or when the version is unknown.")
                        else -> words("Cette règle est indicative. Elle laisse le réglage accessible.",
                            "This rule is advisory. The setting stays available.")
                    })
                }
                if (row.notices.isNotEmpty()) HorizontalDivider()
                row.notices.forEach { notice ->
                    val warning = when (notice) {
                        FeatureNotice.UNSTABLE -> row.unstableGroup?.let {
                            words("La catégorie « $it » est signalée comme instable.", "The “$it” category is marked unstable.")
                        } ?: words("Ce réglage est signalé comme instable.", "This setting is marked unstable.")
                        else -> context.translation["features.notices.${notice.key}"]
                    }
                    Text(warning, color = Luna.gold)
                }
            }
        }, confirmButton = { TextButton(onClick = close) { Text(words("Fermer", "Close")) } })
    }

    @Composable
    private fun VersionDialog(current: Long?, cancel: () -> Unit, apply: (Long) -> Unit) {
        var input by rememberSaveable { mutableStateOf(current?.toString().orEmpty()) }
        val parsed = DiagnosticReport.parseCode(input)
        val invalid = input.isNotEmpty() && parsed == null
        AlertDialog(onDismissRequest = cancel, title = { Text(words("Simuler une version", "Simulate a version")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(words("Entre le code numérique de Snapchat ou choisis l’exemple.",
                        "Enter Snapchat’s numeric version code or select the example."))
                    OutlinedTextField(value = input, onValueChange = { input = it }, singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp), isError = invalid,
                        label = { Text(words("Code de version", "Version code")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { parsed?.let(apply) }))
                    if (invalid) Text(words("Utilise un entier positif.", "Enter a positive integer."),
                        color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { input = DiagnosticReport.SAMPLE_CODE.toString() }) {
                        Text("${DiagnosticReport.SAMPLE_NAME}  ·  ${DiagnosticReport.SAMPLE_CODE}")
                    }
                    Text(words("La simulation ne modifie aucun réglage.", "Simulation leaves all settings unchanged."),
                        color = Luna.muted, fontSize = 13.sp)
                }
            }, confirmButton = {
                Button(enabled = parsed != null, onClick = { parsed?.let(apply) }) { Text(words("Simuler", "Simulate")) }
            }, dismissButton = { TextButton(onClick = cancel) { Text(words("Annuler", "Cancel")) } })
    }
}
