package io.github.nagaraaa.lunasnap.manager

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.apksig.ApkVerifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

internal object Fingerprints {
    fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02X".format(it) }

    fun matches(expected: String, actual: String): Boolean {
        val normalized = expected.filterNot { it == ':' || it.isWhitespace() }
        return normalized.matches(Regex("[a-fA-F0-9]{64}")) && actual.equals(normalized, true)
    }
}

class MainActivity : ComponentActivity() {
    private fun inspect(uri: Uri): String {
        require(uri.scheme == "content")
        val temp = File.createTempFile("luna-", ".apk", cacheDir)
        try {
            checkNotNull(contentResolver.openInputStream(uri)).use { input ->
                temp.outputStream().use { out ->
                    val buffer = ByteArray(65536)
                    var size = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        size += count
                        require(count > 0 && size <= 256L * 1024 * 1024)
                        out.write(buffer, 0, count)
                    }
                }
            }
            val result = ApkVerifier.Builder(temp).setMinCheckedPlatformVersion(28)
                .setMaxCheckedPlatformVersion(35).build().verify()
            check(result.isVerified && result.signerCertificates.size == 1)
            return Fingerprints.sha256(result.signerCertificates.single().encoded)
        } finally {
            temp.delete()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val palette = darkColorScheme(primary = Color(0xFFCAB6FF), onPrimary = Color(0xFF211643),
                background = Color(0xFF0D0F1E), surface = Color(0xFF1E203A), onSurface = Color(0xFFF2EFFF))
            MaterialTheme(colorScheme = palette) {
                val scope = rememberCoroutineScope()
                var state by remember { mutableStateOf("") }
                var busy by remember { mutableStateOf(false) }
                var certificate by remember { mutableStateOf("") }
                var expected by remember { mutableStateOf("") }
                val choose = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                    if (uri != null) {
                        busy = true
                        certificate = ""
                        state = ""
                        scope.launch {
                            val value = withContext(Dispatchers.IO) { runCatching { inspect(uri) }.getOrNull() }
                            certificate = value.orEmpty()
                            state = if (value == null) "Vérification impossible. Un seul signataire est accepté, avec un fichier de 256 Mio maximum."
                                else "Signature valide · Empreinte SHA-256 du certificat"
                            busy = false
                        }
                    }
                }
                Surface(Modifier.fillMaxSize(), color = palette.background) {
                    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Icon(painterResource(R.drawable.luna_icon), null, Modifier.size(72.dp), tint = Color.Unspecified)
                        Text("LUNA SNAP   /   MANAGER", color = Color(0xFF97E7E4), letterSpacing = 2.sp, fontSize = 12.sp)
                        Text("Vérifier un APK", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                        Text("Le fichier reste sur cet appareil. Pour identifier l’éditeur, compare le certificat avec une empreinte obtenue auprès d’une source de confiance.")
                        Button(onClick = { choose.launch("application/vnd.android.package-archive") },
                            enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp)) {
                            Text(if (busy) "Vérification…" else "Choisir un fichier APK")
                        }
                        if (state.isNotEmpty()) Surface(shape = RoundedCornerShape(22.dp)) {
                            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                Text(state)
                                if (certificate.isNotEmpty()) {
                                    SelectionContainer { Text(certificate.chunked(8).joinToString(" "), color = palette.primary) }
                                    OutlinedTextField(expected, { expected = it.take(128) }, modifier = Modifier.fillMaxWidth(),
                                        label = { Text("Empreinte de référence") })
                                    if (expected.isNotBlank()) {
                                        val ok = Fingerprints.matches(expected, certificate)
                                        Text(if (ok) "Les empreintes correspondent." else "Empreintes différentes ou incomplètes.",
                                            color = if (ok) Color(0xFF97E7E4) else palette.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
