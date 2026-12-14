package me.rhunk.snapenhance.ui.manager.pages.theming

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.navigation.NavBackStackEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.rhunk.snapenhance.common.data.DatabaseTheme
import me.rhunk.snapenhance.common.data.DatabaseThemeContent
import me.rhunk.snapenhance.common.data.ExportedTheme
import me.rhunk.snapenhance.common.ui.AsyncUpdateDispatcher
import me.rhunk.snapenhance.common.ui.rememberAsyncMutableStateList
import me.rhunk.snapenhance.common.ui.transparentTextFieldColors
import me.rhunk.snapenhance.common.util.ktx.getUrlFromClipboard
import me.rhunk.snapenhance.storage.*
import me.rhunk.snapenhance.ui.manager.Routes
import me.rhunk.snapenhance.ui.manager.Luna
import me.rhunk.snapenhance.ui.manager.SkyChooser
import me.rhunk.snapenhance.ui.manager.words
import me.rhunk.snapenhance.ui.util.ActivityLauncherHelper
import me.rhunk.snapenhance.ui.util.openFile
import me.rhunk.snapenhance.ui.util.pagerTabIndicatorOffset
import me.rhunk.snapenhance.ui.util.saveFile
import okhttp3.OkHttpClient

class ThemingRoot: Routes.Route() {
    val localReloadDispatcher = AsyncUpdateDispatcher()
    private lateinit var activityLauncherHelper: ActivityLauncherHelper

    private var currentPage by mutableIntStateOf(0)
    val okHttpClient by lazy { OkHttpClient() }
    val searchFilter = mutableStateOf("")


    private fun exportTheme(theme: DatabaseTheme) {
        context.coroutineScope.launch {
            val exportedTheme = theme.toExportedTheme(context.database.getThemeContent(theme.id) ?: DatabaseThemeContent())

            activityLauncherHelper.saveFile(theme.name.replace(" ", "_").lowercase() + ".json") { uri ->
                runCatching {
                    checkNotNull(context.androidContext.contentResolver.openOutputStream(uri.toUri())).use { outputStream ->
                        outputStream.write(context.gson.toJson(exportedTheme).toByteArray())
                        outputStream.flush()
                    }
                    context.shortToast("Theme exported successfully")
                }.onFailure {
                    context.log.error("Failed to save theme", it)
                    context.longToast("Failed to export theme! Check logs for more details")
                }
            }
        }
    }

    private fun duplicateTheme(theme: DatabaseTheme) {
        context.coroutineScope.launch {
            val themeId = context.database.addOrUpdateTheme(theme.copy(
                updateUrl = null
            ))
            context.database.setThemeContent(themeId, context.database.getThemeContent(theme.id) ?: DatabaseThemeContent())
            context.shortToast("Theme duplicated successfully")
            withContext(Dispatchers.Main) {
                localReloadDispatcher.dispatch()
            }
        }
    }

    suspend fun importTheme(content: String, updateUrl: String? = null) {
        val theme = context.gson.fromJson(content, ExportedTheme::class.java)
        val existingTheme = updateUrl?.let {
            context.database.getThemeIdByUpdateUrl(it)
        }?.let {
            context.database.getThemeInfo(it)
        }
        val databaseTheme = theme.toDatabaseTheme(
            updateUrl = updateUrl,
            enabled = existingTheme?.enabled ?: false
        )

        val themeId = context.database.addOrUpdateTheme(
            themeId = existingTheme?.id,
            theme = databaseTheme
        )

        context.database.setThemeContent(themeId, theme.content)
        context.shortToast("Theme imported successfully")
        withContext(Dispatchers.Main) {
            localReloadDispatcher.dispatch()
        }
    }

    private fun importTheme() {
        activityLauncherHelper.openFile { uri ->
            context.coroutineScope.launch {
                runCatching {
                    val themeJson = context.androidContext.contentResolver.openInputStream(uri.toUri())?.bufferedReader().use {
                        it?.readText()
                    } ?: throw Exception("Failed to read file")

                    importTheme(themeJson)
                }.onFailure {
                    context.log.error("Failed to import theme", it)
                    context.longToast("Failed to import theme! Check logs for more details")
                }
            }
        }
    }

    private suspend fun importFromURL(url: String) {
        val result = okHttpClient.newCall(
            okhttp3.Request.Builder()
                .url(url)
                .build()
        ).execute()

        if (!result.isSuccessful) {
            throw Exception("Failed to fetch theme from URL ${result.message}")
        }

        importTheme(result.body.string(), url)
    }

    override val init: () -> Unit = {
        activityLauncherHelper = ActivityLauncherHelper(context.activity!!)
    }

    override val topBarActions: @Composable (RowScope.() -> Unit) = {
        var showSearchBar by remember { mutableStateOf(false) }
        val focusRequester = remember { FocusRequester() }

        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showSearchBar) {
                OutlinedTextField(
                    value = searchFilter.value,
                    onValueChange = { searchFilter.value = it },
                    placeholder = { Text(words("Rechercher","Search")) },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .onGloballyPositioned {
                            focusRequester.requestFocus()
                        },
                    colors = transparentTextFieldColors()
                )
                DisposableEffect(Unit) {
                    onDispose {
                        searchFilter.value = ""
                    }
                }
            }
            IconButton(onClick = {
                showSearchBar = !showSearchBar
            }) {
                Icon(if (showSearchBar) Icons.Rounded.Close else Icons.Rounded.Search, contentDescription = null)
            }
        }
    }

    private var showImportFromUrlDialog by mutableStateOf(false)

    override val floatingActionButton: @Composable () -> Unit = {

        if (showImportFromUrlDialog) {
            var url by remember { mutableStateOf("") }
            var loading by remember { mutableStateOf(false) }

            AlertDialog(
                onDismissRequest = { showImportFromUrlDialog = false },
                title = { Text(words("Importer un thème par lien","Import theme from URL")) },
                text = {
                    val focusRequester = remember { FocusRequester() }
                    TextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("URL") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .onGloballyPositioned {
                                focusRequester.requestFocus()
                            }
                    )
                    LaunchedEffect(Unit) {
                        context.androidContext.getUrlFromClipboard()?.let {
                            url = it
                        }
                    }
                },
                confirmButton = {
                    Button(
                        enabled = url.isNotBlank() && !loading,
                        onClick = {
                            loading = true
                            context.coroutineScope.launch {
                                runCatching {
                                    importFromURL(url)
                                    withContext(Dispatchers.Main) {
                                        showImportFromUrlDialog = false
                                    }
                                }.onFailure {
                                    context.log.error("Failed to import theme", it)
                                    context.longToast("Failed to import theme! ${it.message}")
                                }
                                withContext(Dispatchers.Main) {
                                    loading = false
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(words("Importer","Import"))
                    }
                }
            )
        }
        if (currentPage == 1) {
            ExtendedFloatingActionButton(
                onClick = { routes.manageRepos.navigate() },
                icon = { Icon(Icons.Rounded.Public, contentDescription = null) },
                text = { Text(words("Gérer les dépôts","Manage repositories")) }
            )
        }
    }

    @Composable
    private fun ThemeTools() {
        Column(Modifier.fillMaxWidth().padding(horizontal=11.dp,vertical=8.dp)) {
            Text(words("Apparence et gestes","Appearance and gestures"),fontSize=20.sp,
                fontWeight=FontWeight.Bold,letterSpacing=(-.4).sp)
            Spacer(Modifier.height(15.dp))
            SkyChooser(context.translation.loadedLocale.language=="fr")
            HorizontalDivider(Modifier.padding(vertical=15.dp))
            Text(words("Thèmes Snapchat","Snapchat themes"),fontSize=20.sp,
                fontWeight=FontWeight.Bold,letterSpacing=(-.4).sp)
            Spacer(Modifier.height(15.dp))
            Button(onClick={routes.editTheme.navigate()},
                modifier=Modifier.fillMaxWidth().heightIn(min=51.dp)) {
                Icon(Icons.Rounded.Add,null,Modifier.size(21.dp))
                Spacer(Modifier.width(7.dp))
                Text(words("Créer un thème","New theme"),fontWeight=FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth().padding(top=10.dp).height(IntrinsicSize.Min),
                horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                listOf(Icons.Rounded.Upload,Icons.Rounded.Link)
                    .forEachIndexed { index, icon ->
                        FilledTonalButton(
                            onClick={if(index==0) importTheme() else showImportFromUrlDialog=true},
                            modifier=Modifier.weight(1f).fillMaxHeight().heightIn(min=48.dp),
                            colors=ButtonDefaults.filledTonalButtonColors(
                                containerColor=MaterialTheme.colorScheme.surface,
                                contentColor=MaterialTheme.colorScheme.onSurface),
                            contentPadding=PaddingValues(horizontal=10.dp,vertical=10.dp)
                        ) {
                            Icon(icon,null,Modifier.size(19.dp),tint=MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(6.dp))
                            Text(if(index==0) words("Depuis un fichier","From a file") else words("Depuis un lien","From a link"), fontSize=13.sp)
                        }
                    }
            }
        }
    }

    @Composable
    private fun InstalledThemes() {
        val themes = rememberAsyncMutableStateList(defaultValue = listOf(), updateDispatcher = localReloadDispatcher, keys = arrayOf(searchFilter.value)) {
            context.database.getThemeList().let {
                val filter = searchFilter.value
                if (filter.isNotBlank()) {
                    it.filter { theme ->
                        theme.name.contains(filter, ignoreCase = true) ||
                        theme.author?.contains(filter, ignoreCase = true) == true ||
                        theme.description?.contains(filter, ignoreCase = true) == true
                    }
                } else it
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize(),
            contentPadding = PaddingValues(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (searchFilter.value.isBlank()) item { ThemeTools() }
            if (themes.isEmpty()) {
                item {
                    Text(if (searchFilter.value.isBlank()) words("Aucun thème installé","No installed themes")
                        else translation["no_themes_hint"], color=Luna.muted,
                        modifier=Modifier.fillMaxWidth().padding(18.dp),fontSize=14.sp,
                        textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
            items(themes, key = { it.id }) { theme ->
                var showSettings by remember(theme) { mutableStateOf(false) }

                ElevatedCard(
                    modifier = Modifier
                        .fillMaxWidth(),
                    onClick = {
                        routes.editTheme.navigate {
                            this["theme_id"] = theme.id.toString()
                        }
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .padding(8.dp)
                            .fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.Palette, contentDescription = null, modifier = Modifier.padding(5.dp))
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(8.dp),
                        ) {
                            Text(text = theme.name, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 20.sp)
                            theme.author?.takeIf { it.isNotBlank() }?.let {
                                Text(text = words("Par $it", "By $it"), lineHeight = 15.sp, fontWeight = FontWeight.Light, fontSize = 12.sp)
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            var state by remember { mutableStateOf(theme.enabled) }

                            IconButton(onClick = {
                                showSettings = true
                            }) {
                                Icon(Icons.Rounded.Settings, contentDescription = null)
                            }

                            Switch(checked = state, onCheckedChange = {
                                state = it
                                context.database.setThemeState(theme.id, it)
                            })
                        }
                    }
                }

                if (showSettings) {
                    val actionsRow = remember {
                        mapOf(
                            ("Duplicate" to Icons.Rounded.ContentCopy) to { duplicateTheme(theme) },
                            ("Export" to Icons.Rounded.Download) to { exportTheme(theme) }
                        )
                    }
                    AlertDialog(
                        onDismissRequest = { showSettings = false },
                        title = { Text(words("Réglages du thème","Theme settings")) },
                        text = {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                actionsRow.forEach { entry ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                showSettings = false
                                                entry.value()
                                            },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(entry.key.second, contentDescription = null, modifier = Modifier.padding(16.dp))
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(entry.key.first)
                                    }
                                }
                            }
                        },
                        confirmButton = {}
                    )
                }
            }
            item {
                Spacer(modifier = Modifier.height(200.dp))
            }
        }
    }


    @OptIn(ExperimentalFoundationApi::class)
    override val content: @Composable (NavBackStackEntry) -> Unit = {
        val coroutineScope = rememberCoroutineScope()
        val titles = listOf(words("Mes thèmes","Installed themes"), words("Catalogue","Catalog"))
        val pagerState = rememberPagerState { titles.size }
        val tick = me.rhunk.snapenhance.ui.manager.selectionTick()
        val animate = me.rhunk.snapenhance.ui.manager.LocalSky.current.animate
        currentPage = pagerState.currentPage

        Column {
            TabRow(selectedTabIndex = pagerState.currentPage, indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    Modifier.pagerTabIndicatorOffset(
                        pagerState = pagerState,
                        tabPositions = tabPositions
                    )
                )
            }) {
                titles.forEachIndexed { index, title ->
                    Tab(
                        selected = pagerState.currentPage == index,
                        onClick = {
                            if (pagerState.currentPage != index) tick()
                            coroutineScope.launch {
                                if (animate) pagerState.animateScrollToPage(index) else pagerState.scrollToPage(index)
                            }
                        },
                        text = {
                            Text(
                                text = title,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            HorizontalPager(
                modifier = Modifier.weight(1f),
                state = pagerState
            ) { page ->
                when (page) {
                    0 -> InstalledThemes()
                    1 -> ThemeCatalog(this@ThemingRoot)
                }
            }
        }
    }
}
