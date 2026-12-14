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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Keep unsaved text during rotation without putting script contents in the Activity's saved-state Bundle.
internal class ScriptEditorState : ViewModel() {
    var document by mutableStateOf<EditingScript?>(null)
}

internal class EditingScript(
    name: String, text: String, digest: String?, val copy: Boolean, issue: ScriptIssue? = null
) {
    var path by mutableStateOf(name)
    var saved by mutableStateOf(text)
    var expected by mutableStateOf(digest)
    var value by mutableStateOf(TextFieldValue(text, TextRange(issue?.let { ScriptInspector.offset(text, it) } ?: text.length)))
    var check by mutableStateOf<ScriptFile?>(null)
    val dirty get() = value.text != saved || (expected == null && path != initialName)
    private val initialName = name
}

internal fun starter(name: String): String {
    val id = name.removeSuffix(".js").lowercase().map {
        when (it) {
            in 'a'..'z' -> it
            in '0'..'9' -> 'a' + (it - '0')
            else -> '_'
        }
    }.joinToString("")
    return """// ==SE_module==
        |// name: $id
        |// author: Luna
        |// version: 1.0
        |// executionSides: manager
        |// ==/SE_module==
        |
        |function greeting(name) {
        |    return "Hello, " + name
        |}
    """.trimMargin()
}

private object JavaScriptColors : VisualTransformation {
    private val tokens = Regex("""//[^\n]*|"[^"\n]*"|'[^'\n]*'|\b(?:const|let|var|function|return|if|else|for|while|true|false|null|new|throw|try|catch)\b""")

    override fun filter(text: AnnotatedString): TransformedText {
        if (text.length > 32_000) return TransformedText(text, OffsetMapping.Identity)
        val code = buildAnnotatedString {
            append(text)
            for (hit in tokens.findAll(text.text)) {
                val color = when (hit.value.first()) {
                    '/' -> Luna.sky
                    '"', '\'' -> Luna.gold
                    else -> Luna.lilac
                }
                addStyle(SpanStyle(color = color), hit.range.first, hit.range.last + 1)
            }
        }
        return TransformedText(code, OffsetMapping.Identity)
    }
}

@Composable
internal fun Routes.Route.ScriptEditor(
    doc: EditingScript,
    close: () -> Unit,
    saved: () -> Unit,
    export: (String, String) -> Unit
) {
    var confirmExit by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var access by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val manager = context.scriptManager
    val sky = LocalSky.current.sky
    val issue = doc.check?.issue
    val canSave = ScriptDrafts.validName(doc.path)
    val text = doc.value.text
    val position = doc.value.selection.start
    val line = remember(text, position) {
        var row = 1
        for (i in 0 until position) if (text[i] == '\n') row++
        row
    }
    val column = position - text.lastIndexOf('\n', position - 1)

    fun leave() {
        if (busy) return
        if (doc.dirty) confirmExit = true else close()
    }

    fun inspect(save: Boolean = false) {
        if (busy) return
        val path = doc.path
        val expected = doc.expected
        busy = true
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val bytes = text.encodeToByteArray(throwOnInvalidSequence = true)
                    val review = ScriptInspector.inspect(path, bytes).copy(draft = true)
                    if (save && bytes.size <= ScriptReview.LIMIT) manager.drafts.save(path, text, expected)
                    review
                }
                doc.check = result
                result.issue?.let { manager.console.report(path, true, it) }
                if (save && result.digest != null) {
                    doc.expected = result.digest
                    doc.saved = text
                    saved()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                val problem = if (e is IllegalStateException) ScriptProblem.CHANGED else ScriptProblem.WRITE
                val error = ScriptIssue(problem)
                manager.console.report(path, true, error)
                context.shortToast(explain(error))
            } finally {
                busy = false
            }
        }
    }

    fun update(next: TextFieldValue) {
        if (busy) return
        if (next.text != doc.value.text) doc.check = null
        doc.value = next
    }

    Dialog(onDismissRequest = { leave() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = sky.canvas) {
            Column(Modifier.safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { leave() }) { Icon(Icons.Rounded.Close, words("Fermer", "Close")) }
                    Text(words("Éditeur", "Editor"), Modifier.weight(1f), fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    IconButton(enabled = !busy && doc.check?.issue == null && doc.check?.info != null,
                        onClick = { access = true }) { Icon(Icons.Rounded.Shield, words("Accès du script", "Script access")) }
                    IconButton(enabled = !busy && canSave && doc.check?.issue == null && doc.check?.info != null,
                        onClick = { export(doc.path, text) }) {
                        Icon(Icons.Rounded.FileUpload, words("Exporter une copie", "Export a copy"))
                    }
                    IconButton(enabled = canSave && !busy && (doc.expected == null || doc.dirty), onClick = { inspect(true) }) {
                        Icon(Icons.Rounded.Save, words("Enregistrer le brouillon", "Save draft"), tint = if (doc.dirty || doc.expected == null) sky.accent else Luna.muted)
                    }
                }
                Row(Modifier.padding(horizontal = 16.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Javascript, null, Modifier.size(32.dp), tint = Luna.gold)
                    if (doc.expected == null) {
                        BasicTextField(doc.path, {
                            if (!busy && it.length <= 80) {
                                doc.path = it
                                doc.check = null
                            }
                        }, Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 10.dp), singleLine = true,
                            textStyle = TextStyle(color = if (canSave) sky.accent else Luna.rose, fontSize = 16.sp, fontFamily = FontFamily.Monospace),
                            cursorBrush = SolidColor(sky.accent))
                    } else {
                        Text(doc.path, Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 10.dp),
                            color = sky.accent, fontSize = 16.sp, fontFamily = FontFamily.Monospace)
                    }
                    Text(if (doc.dirty) words("Modifié", "Modified") else if (doc.expected != null) words("Enregistré", "Saved")
                        else words("Brouillon", "Draft"), color = Luna.muted, fontSize = 12.sp)
                }
                if (!canSave || (doc.copy && doc.expected == null)) {
                    Text(if (!canSave) words("Nom attendu, par exemple luna.js", "Choose a name like luna.js")
                        else words("Copie privée. Le fichier d’origine reste intact.", "Private copy. The original stays unchanged."),
                        Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        fontSize = 12.sp, color = if (canSave) Luna.muted else Luna.rose)
                }
                Surface(Modifier.padding(horizontal = 12.dp).weight(1f).fillMaxWidth(), shape = Luna.shape, color = sky.surface) {
                    Column {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("JavaScript  ·  ES6", Modifier.weight(1f), color = Luna.muted, fontSize = 12.sp)
                            Text(words("Ligne $line   Col $column", "Ln $line   Col $column"), color = sky.accent, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        }
                        HorizontalDivider(color = sky.accent.copy(.12f))
                        BasicTextField(doc.value, ::update,
                            Modifier.fillMaxWidth().weight(1f).padding(14.dp).focusRequester(focus),
                            textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontFamily = FontFamily.Monospace,
                                fontSize = 14.sp, lineHeight = 22.sp),
                            cursorBrush = SolidColor(sky.accent), visualTransformation = JavaScriptColors,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false))
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 5.dp)) {
                            for (symbol in listOf("↹", "{", "}", "(", ")", "[", "]", "=", ";", ".", "/", ":", "\"")) {
                                Box(Modifier.size(44.dp, 48.dp).clip(CircleShape).clickable(enabled = !busy) {
                                    val range = doc.value.selection
                                    val insert = if (symbol == "↹") "    " else symbol
                                    update(TextFieldValue(text.replaceRange(range.min, range.max, insert), TextRange(range.min + insert.length)))
                                    focus.requestFocus()
                                }, contentAlignment = Alignment.Center) {
                                    Text(symbol, fontFamily = FontFamily.Monospace, color = sky.accent, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f).clickable(enabled = issue != null && issue.line > 0) {
                        if (issue != null) {
                            update(doc.value.copy(selection = TextRange(ScriptInspector.offset(text, issue))))
                            focus.requestFocus()
                        }
                    }) {
                        Text(when {
                            issue != null -> explain(issue)
                            doc.check != null -> words("Syntaxe valide", "Valid syntax")
                            else -> words("Analyse locale", "Local check")
                        }, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold,
                            color = if (issue != null) Luna.rose else sky.accent)
                        Text(if (issue != null && issue.line > 0) location(issue) else words("Sans exécution", "No execution"),
                            fontSize = 12.sp, color = Luna.muted)
                    }
                    Button(onClick = { inspect() }, enabled = !busy) {
                        Text(words("Vérifier", "Check"))
                    }
                }
            }
        }
        if (access) doc.check?.let { ScriptAccess(it, { access = false }, {}, null) }
        if (confirmExit) AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text(words("Quitter sans enregistrer ?", "Leave without saving?")) },
            text = { Text(words("Les modifications du brouillon seront perdues.", "Your draft changes will be lost.")) },
            confirmButton = { TextButton(onClick = close) { Text(words("Quitter", "Discard")) } },
            dismissButton = { TextButton(onClick = { confirmExit = false }) { Text(words("Continuer", "Keep editing")) } }
        )
    }
}
