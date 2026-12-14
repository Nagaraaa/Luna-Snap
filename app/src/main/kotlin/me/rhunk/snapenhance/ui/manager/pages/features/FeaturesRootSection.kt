package me.rhunk.snapenhance.ui.manager.pages.features

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import me.rhunk.snapenhance.maintenance.Incident
import me.rhunk.snapenhance.common.config.*
import me.rhunk.snapenhance.common.ui.rememberAsyncMutableStateList
import me.rhunk.snapenhance.ui.manager.words
import me.rhunk.snapenhance.ui.manager.MainActivity
import me.rhunk.snapenhance.ui.manager.Routes
import me.rhunk.snapenhance.ui.manager.Luna
import me.rhunk.snapenhance.ui.manager.LunaBadge
import me.rhunk.snapenhance.ui.manager.LunaPage
import me.rhunk.snapenhance.ui.util.*

class FeaturesRootSection : Routes.Route() {
    private val alertDialogs by lazy { AlertDialogs(context.translation) }

    companion object {
        const val FEATURE_CONTAINER_ROUTE = "feature_container/{name}"
        const val QUICK_SEARCH_ROUTE = "luna_feature_search"
        const val SEARCH_FEATURE_ROUTE = "search_feature/{keyword}"
    }

    internal val index by lazy { FeatureIndex(context.config.root) }
    internal var favorites by mutableStateOf<Set<String>>(emptySet())
        private set
    internal var editRevision by mutableIntStateOf(0)
        private set

    private fun toggleFavorite(path: String) {
        favorites = index.toggle(favorites, path)
        context.sharedPreferences.edit().putStringSet("feature_favorites_v1", favorites).apply()
    }

    private var saveJob: Job? = null

    private fun saveConfig(flush: Boolean = false) {
        if (context.config.needsRecovery) return
        saveJob?.cancel()
        saveJob = context.coroutineScope.launch(Dispatchers.IO) {
            if (!flush) delay(240)
            try {
                context.config.writeConfig()
                if (context.config.backupFailed) context.maintenance.report(Incident.BACKUP)
            } catch (_: Exception) {
                context.maintenance.report(Incident.SAVE)
                context.shortToast(words("Enregistrement impossible", "Could not save settings"))
            }
        }
    }

    private fun edited() {
        editRevision++
        saveConfig()
    }

    private var activityLauncherHelper: ActivityLauncherHelper? = null

    private val allContainers by lazy {
        val containers = mutableMapOf<String, PropertyPair<*>>()
        fun queryContainerRecursive(container: ConfigContainer) {
            container.properties.forEach {
                if (it.key.dataType.type == DataProcessors.Type.CONTAINER) {
                    containers[it.key.name] = PropertyPair(it.key, it.value)
                    queryContainerRecursive(it.value.get() as ConfigContainer)
                }
            }
        }
        queryContainerRecursive(context.config.root)
        containers
    }

    private val allProperties by lazy {
        val properties = mutableMapOf<PropertyKey<*>, PropertyValue<*>>()
        allContainers.values.forEach {
            val container = it.value.get() as ConfigContainer
            container.properties.forEach { property ->
                properties[property.key] = property.value
            }
        }
        properties
    }

    private fun matchingProperties(query: String): List<PropertyPair<*>> =
        allProperties.filter { (key, _) ->
            key.name.contains(query, ignoreCase = true) ||
                context.translation[key.propertyName()].contains(query, ignoreCase = true) ||
                context.translation[key.propertyDescription()].contains(query, ignoreCase = true)
        }.map { PropertyPair(it.key, it.value) }

    override val init: () -> Unit = {
        activityLauncherHelper = ActivityLauncherHelper(context.activity!!)
        favorites = index.validPins(context.sharedPreferences.getStringSet("feature_favorites_v1", emptySet()).orEmpty())
    }

    private fun activityLauncher(block: ActivityLauncherHelper.() -> Unit) {
        activityLauncherHelper?.let(block) ?: run {
            //open manager if activity launcher is null
            val intent = Intent(context.androidContext, MainActivity::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            intent.putExtra("route", routeInfo.id)
            context.androidContext.startActivity(intent)
        }
    }

    override val content: @Composable (NavBackStackEntry) -> Unit = {
        FeatureBrowser()
    }

    override val customComposables: NavGraphBuilder.() -> Unit = {
        routeInfo.childIds.addAll(listOf(FEATURE_CONTAINER_ROUTE, SEARCH_FEATURE_ROUTE, QUICK_SEARCH_ROUTE))

        composable(FEATURE_CONTAINER_ROUTE, enterTransition = {
            slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Left, animationSpec = tween(100))
        }, exitTransition = {
            slideOutOfContainer(AnimatedContentTransitionScope.SlideDirection.Right, animationSpec = tween(300))
        }) { backStackEntry ->
            backStackEntry.arguments?.getString("name")?.let { containerName ->
                allContainers[containerName]?.let {
                    LunaPage(nested=true) { Container(it.value.get() as ConfigContainer) }
                }
            }
        }

        composable(QUICK_SEARCH_ROUTE) { LunaPage(nested=true) { FeatureBrowser(startSearching = true) } }

        composable(SEARCH_FEATURE_ROUTE) { backStackEntry ->
            backStackEntry.arguments?.getString("keyword")?.let { keyword ->
                LunaPage(nested=true) { PropertiesView(remember(keyword) { matchingProperties(keyword) }) }
            }
        }
    }

    @Composable
    private fun PropertyAction(property: PropertyPair<*>, registerClickCallback: RegisterClickCallback) {
        var showDialog by remember { mutableStateOf(false) }
        var dialogComposable by remember { mutableStateOf<@Composable () -> Unit>({}) }

        fun registerDialogOnClickCallback() = registerClickCallback { showDialog = true }
        fun finishEdit() {
            showDialog = false
            edited()
        }

        if (showDialog) {
            Dialog(
                properties = DialogProperties(
                    usePlatformDefaultWidth = false
                ),
                onDismissRequest = { finishEdit() },
            ) {
                dialogComposable()
            }
        }

        val propertyValue = property.value

        if (property.key.params.flags.contains(ConfigFlag.USER_IMPORT)) {
            registerDialogOnClickCallback()
            dialogComposable = {
                var isEmpty by remember { mutableStateOf(false) }
                val files = rememberAsyncMutableStateList(defaultValue = listOf()) {
                    context.fileHandleManager.getStoredFiles {
                        property.key.params.filenameFilter?.invoke(it.name) == true
                    }.also {
                        isEmpty = it.isEmpty()
                        if (isEmpty) {
                            propertyValue.setAny(null)
                        }
                    }
                }
                var selectedFile by remember(files.size) { mutableStateOf(files.firstOrNull { it.name == propertyValue.getNullable() }.also {
                    if (files.isNotEmpty() && it == null) propertyValue.setAny(null)
                }?.name) }

                Card(
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .fillMaxWidth(),
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                    ) {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = context.translation["manager.dialogs.file_imports.settings_select_file_hint"],
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (isEmpty) {
                                    Text(
                                        text = context.translation["manager.dialogs.file_imports.no_files_settings_hint"],
                                        fontSize = 16.sp,
                                        modifier = Modifier.padding(top = 10.dp),
                                    )
                                }
                            }
                        }
                        items(files, key = { it.name }) { file ->
                            Row(
                                modifier = Modifier
                                    .clickable {
                                        selectedFile =
                                            if (selectedFile == file.name) null else file.name
                                        propertyValue.setAny(selectedFile)
                                    }
                                    .padding(5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.padding(5.dp))
                                Text(
                                    text = file.name,
                                    modifier = Modifier
                                        .padding(3.dp)
                                        .weight(1f),
                                    fontSize = 14.sp,
                                    lineHeight = 16.sp
                                )
                                if (selectedFile == file.name) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.padding(5.dp))
                                }
                            }
                        }
                    }
                }
            }

            Icon(Icons.Rounded.AttachFile, contentDescription = null)
            return
        }

        if (property.key.params.flags.contains(ConfigFlag.FOLDER)) {
            IconButton(onClick = registerClickCallback {
                activityLauncher {
                    chooseFolder { uri ->
                        propertyValue.setAny(uri)
                        edited()
                    }
                }
            }.let { { it.invoke(true) } }) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null)
            }
            return
        }

        when (val dataType = remember { property.key.dataType.type }) {
            DataProcessors.Type.BOOLEAN -> {
                val state = propertyValue.get() as Boolean
                Switch(
                    checked = state,
                    onCheckedChange = registerClickCallback {
                        propertyValue.setAny(!state)
                        edited()
                    }
                )
            }

            DataProcessors.Type.MAP_COORDINATES -> {
                registerDialogOnClickCallback()
                dialogComposable = {
                    alertDialogs.ChooseLocationDialog(property) {
                        finishEdit()
                    }
                }

                Text(
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                    modifier = Modifier.widthIn(0.dp, 120.dp),
                    text = (propertyValue.get() as Pair<*, *>).let {
                        "${it.first.toString().toFloatOrNull() ?: 0F}, ${it.second.toString().toFloatOrNull() ?: 0F}"
                    }
                )
            }

            DataProcessors.Type.STRING_UNIQUE_SELECTION -> {
                registerDialogOnClickCallback()

                dialogComposable = {
                    alertDialogs.UniqueSelectionDialog(property)
                }

                Text(
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                    modifier = Modifier.widthIn(0.dp, 120.dp),
                    text = (propertyValue.getNullable() as? String ?: "null").let {
                        property.key.propertyOption(context.translation, it)
                    }
                )
            }

            DataProcessors.Type.STRING_MULTIPLE_SELECTION, DataProcessors.Type.STRING, DataProcessors.Type.INTEGER, DataProcessors.Type.FLOAT -> {
                dialogComposable = {
                    when (dataType) {
                        DataProcessors.Type.STRING_MULTIPLE_SELECTION -> {
                            alertDialogs.MultipleSelectionDialog(property)
                        }
                        DataProcessors.Type.STRING, DataProcessors.Type.INTEGER, DataProcessors.Type.FLOAT -> {
                            alertDialogs.KeyboardInputDialog(property) { finishEdit() }
                        }
                        else -> {}
                    }
                }

                registerDialogOnClickCallback().let { { it.invoke(true) } }.also {
                    if (dataType == DataProcessors.Type.INTEGER ||
                        dataType == DataProcessors.Type.FLOAT) {
                        FilledIconButton(onClick = it) {
                            Text(
                                text = propertyValue.get().toString(),
                                modifier = Modifier.wrapContentWidth(),
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        IconButton(onClick = it) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null)
                        }
                    }
                }
            }

            DataProcessors.Type.INT_COLOR -> {
                dialogComposable = {
                    alertDialogs.ColorPickerPropertyDialog(property) {
                        finishEdit()
                    }
                }

                registerDialogOnClickCallback().let { { it.invoke(true) } }.also {
                    CircularAlphaTile(selectedColor = (propertyValue.getNullable() as? Int)?.let { Color(it) })
                }
            }

            DataProcessors.Type.CONTAINER -> {
                val container = propertyValue.get() as ConfigContainer

                registerClickCallback {
                    routes.navController.navigate(FEATURE_CONTAINER_ROUTE.replace("{name}", property.name))
                }

                if (!container.hasGlobalState) {
                    Icon(Icons.Rounded.ChevronRight,null,tint=Luna.muted,modifier=Modifier.size(20.dp))
                    return
                }

                val state = container.globalState == true

                Box(
                    modifier = Modifier
                        .padding(end = 5.dp),
                ) {

                    Box(modifier = Modifier
                        .height(50.dp)
                        .width(1.dp)
                        .background(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(5.dp)
                        ))
                }

                Switch(
                    checked = state,
                    onCheckedChange = {
                        container.globalState = it
                        edited()
                    }
                )
            }
        }

    }

    @Composable
    internal fun PropertyCard(property: PropertyPair<*>, section: String? = null) {
        val feature = index.byKey.getValue(property.key)
        val pinned = feature.path in favorites
        var clickCallback by remember { mutableStateOf<ClickCallback?>(null) }
        val noticeColorMap = mapOf(
            FeatureNotice.UNSTABLE.key to Color(0xFFFFFB87),
            FeatureNotice.BAN_RISK.key to Color(0xFFFF8585),
            FeatureNotice.INTERNAL_BEHAVIOR.key to Color(0xFFFFFB87),
            FeatureNotice.REQUIRE_NATIVE_HOOKS.key to Luna.gold,
        )

        val version = context.config.snapchatVersion
        val versionCheckPair = version?.let { property.key.params.versionCheck?.checkVersion(it) }
        val isComponentDisabled = property.key.params.unavailableFor(version) || context.config.needsRecovery

        ElevatedCard(
            shape = Luna.shape,
            colors = CardDefaults.elevatedCardColors(containerColor=MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.elevatedCardElevation(0.dp),
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isComponentDisabled) Modifier.graphicsLayer(alpha = 0.5f)
                    else Modifier
                )
                .padding(horizontal=16.dp,vertical=5.dp)
                .border(1.dp, if (pinned) Luna.gold.copy(.44f) else MaterialTheme.colorScheme.outlineVariant, Luna.shape)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(enabled = !isComponentDisabled) {
                        clickCallback?.invoke(true)
                    }
                    .padding(horizontal=6.dp,vertical=5.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                property.key.params.icon?.let { icon ->
                    LunaBadge(icon, Luna.color(property.key.name),
                        Modifier.align(Alignment.CenterVertically).padding(start=8.dp,end=3.dp))
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .weight(1f, fill = true)
                        .padding(all = 10.dp)
                ) {
                    if (!section.isNullOrBlank()) {
                        Text(section, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, lineHeight = 16.sp)
                    }
                    Text(
                        text = context.translation[property.key.propertyName()],
                        fontSize = 16.sp, lineHeight = 21.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = context.translation[property.key.propertyDescription()],
                        modifier = Modifier.padding(top=3.dp), color=Luna.muted,
                        fontSize = 13.sp,
                        lineHeight = 17.sp
                    )
                    RestartHint(feature)
                    property.key.params.notices.also {
                        if (it.isNotEmpty()) Spacer(modifier = Modifier.height(5.dp))
                    }.forEach {
                        Text(
                            text = context.translation["features.notices.${it.key}"],
                            color = noticeColorMap[it.key] ?: Color(0xFFFFFB87),
                            fontSize = 12.sp,
                            lineHeight = 15.sp
                        )
                    }

                    if (isComponentDisabled && version == null) {
                        Text(translation["unknown_version"], color = Luna.gold, fontSize = 12.sp)
                    }
                    if (versionCheckPair != null) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = context.translation.format(
                                "manager.sections.features.${versionCheckPair.second.key}",
                                "version" to versionCheckPair.first.first
                            ),
                            color = Color(0xFFFF8585),
                            fontSize = 12.sp,
                            lineHeight = 15.sp
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .padding(end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (feature.canPin) {
                        val label = context.translation[property.key.propertyName()]
                        IconToggleButton(checked = pinned, onCheckedChange = { toggleFavorite(feature.path) }) {
                            Icon(if (pinned) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                if (pinned) words("Retirer des favoris · $label", "Unpin · $label")
                                else words("Ajouter aux favoris · $label", "Pin · $label"),
                                tint = if (pinned) Luna.gold else Luna.muted.copy(.8f), modifier = Modifier.size(22.dp))
                        }
                    }
                    if (isComponentDisabled) {
                        Icon(Icons.Rounded.Lock, null, tint = Luna.muted)
                    } else key(editRevision) {
                        PropertyAction(property, registerClickCallback = { callback ->
                            if (property.key.propertyTranslationPath().startsWith("rules.properties")) {
                                clickCallback = {
                                    routes.manageRuleFeature.navigate {
                                        put("rule_type", property.key.name)
                                    }
                                }
                                return@PropertyAction clickCallback!!
                            }
                            clickCallback = callback
                            callback
                        })
                    }
                }
            }
        }
    }

    override val topBarActions: @Composable (RowScope.() -> Unit) = topBarActions@{
        if (routes.currentDestination == QUICK_SEARCH_ROUTE) return@topBarActions
        if (routes.currentDestination != "main_" + routeInfo.id) IconButton(onClick = { routes.navController.navigate(QUICK_SEARCH_ROUTE) }) {
            Icon(Icons.Rounded.Search,contentDescription=words("Rechercher","Search"))
        }
        var showExportDropdownMenu by remember { mutableStateOf(false) }
        var showResetConfirmationDialog by remember { mutableStateOf(false) }
        var showExportDialog by remember { mutableStateOf(false) }

        if (showResetConfirmationDialog) {
            AlertDialog(
                title = { Text(text = context.translation["manager.dialogs.reset_config.title"]) },
                text = { Text(text = context.translation["manager.dialogs.reset_config.content"]) },
                onDismissRequest = { showResetConfirmationDialog = false },
                confirmButton = {
                    Button(
                        onClick = {
                            showResetConfirmationDialog = false
                            context.coroutineScope.launch(Dispatchers.IO) {
                                runCatching { context.config.reset() }.onSuccess {
                                    withContext(Dispatchers.Main) {
                                        editRevision++
                                        context.shortToast(context.translation["manager.dialogs.reset_config.success_toast"])
                                    }
                                }.onFailure {
                                    context.maintenance.report(Incident.SAVE)
                                    context.shortToast(words("Réinitialisation impossible", "Reset failed"))
                                }
                            }
                        }
                    ) {
                        Text(text = context.translation["button.positive"])
                    }
                },
                dismissButton = {
                    Button(
                        onClick = {
                            showResetConfirmationDialog = false
                        }
                    ) {
                        Text(text = context.translation["button.negative"])
                    }
                }
            )
        }

        if (showExportDialog) {
            fun exportConfig(
                exportSensitiveData: Boolean
            ) {
                showExportDialog = false
                activityLauncher {
                    saveFile("config.json", "application/json") { uri ->
                        context.coroutineScope.launch(Dispatchers.IO) {
                            runCatching {
                                val content = context.config.exportToString(exportSensitiveData).toByteArray()
                                checkNotNull(context.androidContext.contentResolver.openOutputStream(Uri.parse(uri))).use {
                                    it.write(content)
                                }
                            }.onSuccess {
                                context.shortToast(translation["config_export_success_toast"])
                            }.onFailure {
                                context.maintenance.report(Incident.STORAGE)
                                context.shortToast(words("Export impossible", "Export failed"))
                            }
                        }
                    }
                }
            }

            AlertDialog(
                title = { Text(text = context.translation["manager.dialogs.export_config.title"]) },
                text = { Text(text = context.translation["manager.dialogs.export_config.content"]) },
                onDismissRequest = { showExportDialog = false },
                confirmButton = {
                    Button(
                        onClick = { exportConfig(true) }
                    ) {
                        Text(text = context.translation["button.positive"])
                    }
                },
                dismissButton = {
                    Button(
                        onClick = { exportConfig(false) }
                    ) {
                        Text(text = context.translation["button.negative"])
                    }
                }
            )
        }

        val actions = remember {
            mapOf(
                words("Diagnostic", "Diagnostics") to { routes.diagnostic.navigate() },
                words("Profils", "Profiles") to { routes.profiles.navigate() },
                translation["export_option"] to { showExportDialog = true },
                translation["import_option"] to {
                    activityLauncher {
                        openFile("application/json") { uri ->
                            context.coroutineScope.launch(Dispatchers.IO) {
                                val adjusted = runCatching {
                                    val source = checkNotNull(context.androidContext.contentResolver.openInputStream(Uri.parse(uri)))
                                        .use(ConfigArchive::readImport)
                                    context.config.loadFromString(source)
                                }.getOrElse {
                                    context.maintenance.report(Incident.IMPORT)
                                    context.longToast(words("Import refusé. Vérifie le format JSON et la taille (2 Mio maximum).",
                                        "Import failed. Check the JSON format and size (2 MiB maximum)."))
                                    return@launch
                                }
                                if (adjusted > 0) {
                                    context.longToast(translation.format("import_adjusted", "count" to adjusted.toString()))
                                } else context.shortToast(translation["config_import_success_toast"])
                                withContext(Dispatchers.Main) {
                                    if (routes.currentRoute == this@FeaturesRootSection) navigateReload()
                                }
                            }
                        }
                    }
                },
                translation["reset_option"] to { showResetConfirmationDialog = true }
            )
        }

        if (context.activity != null) {
            IconButton(onClick = { showExportDropdownMenu = !showExportDropdownMenu}) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = words("Options des fonctions", "Feature options")
                )
            }
        }

        if (showExportDropdownMenu) {
            DropdownMenu(expanded = true, onDismissRequest = { showExportDropdownMenu = false }) {
                actions.forEach { (name, action) ->
                    DropdownMenuItem(
                        text = {
                            Text(text = name)
                        },
                        onClick = {
                            action()
                            showExportDropdownMenu = false
                        }
                    )
                }
            }
        }
    }

    @Composable
    private fun PropertiesView(
        properties: List<PropertyPair<*>>
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            modifier = Modifier.fillMaxSize(),
            content = { innerPadding ->
                LazyColumn(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(innerPadding),
                    //save button space
                    contentPadding = PaddingValues(top = 10.dp, bottom = 110.dp),
                    verticalArrangement = Arrangement.Top
                ) {
                    items(properties, key = { it.key.propertyName() }) {
                        PropertyCard(it)
                    }
                }
            }
        )
    }

    override val floatingActionButton: @Composable () -> Unit = {
        OnLifecycleEvent { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                saveConfig(flush = true)
            }
        }

        DisposableEffect(Unit) {
            onDispose {
                saveConfig(flush = true)
            }
        }
    }


    @Composable
    private fun Container(
        configContainer: ConfigContainer
    ) {
        PropertiesView(remember {
            configContainer.properties.map { PropertyPair(it.key, it.value) }
        })
    }
}
