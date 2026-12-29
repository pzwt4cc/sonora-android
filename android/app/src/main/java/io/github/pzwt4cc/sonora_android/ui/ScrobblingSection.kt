package io.github.pzwt4cc.sonora_android.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.pzwt4cc.sonora_android.i18n.AppStrings
import io.github.pzwt4cc.sonora_android.i18n.Stage4Strings
import io.github.pzwt4cc.sonora_android.i18n.stage5StringsFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import uniffi.sonora_ffi.ScrobbleServiceStatus
import uniffi.sonora_ffi.scrobbleCompleteAudioscrobbler
import uniffi.sonora_ffi.scrobbleConnectListenbrainz
import uniffi.sonora_ffi.scrobbleConnectMaloja
import uniffi.sonora_ffi.scrobbleConnectTealfm
import uniffi.sonora_ffi.scrobbleDisconnect
import uniffi.sonora_ffi.scrobbleGetAuthUrl
import uniffi.sonora_ffi.scrobbleListServices
import uniffi.sonora_ffi.scrobbleSetEnabled
import uniffi.sonora_ffi.scrobbleValidateLastfmKeys

@Composable
internal fun ScrobblingSection(
    dataDir: String,
    strings: AppStrings,
    s4: Stage4Strings,
    scrobbleProvidersDisabled: Set<String>,
    onToggleProviderDisabled: (String, Boolean) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var services by remember { mutableStateOf<List<ScrobbleServiceStatus>>(emptyList()) }
    var refreshNonce by remember { mutableIntStateOf(0) }
    var connectingServiceId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(dataDir, refreshNonce) {
        services = withContext(Dispatchers.IO) {
            runCatching { scrobbleListServices(dataDir) }.getOrDefault(emptyList())
        }
    }

    fun serviceTitle(id: String): String = when (id) {
        "lastfm" -> s4.scrobbleLastfm
        "librefm" -> s4.scrobbleLibrefm
        "listenbrainz" -> s4.scrobbleListenbrainz
        "maloja" -> s4.scrobbleMaloja
        "tealfm" -> s4.scrobbleTealfm
        else -> id
    }

    fun serviceSubtitle(svc: ScrobbleServiceStatus): String? {
        if (svc.linked) {
            if (svc.keyRefused) return s4.scrobbleKeyRefused
            return if (svc.accountName.isNotBlank()) s4.formatScrobbleAs(svc.accountName) else s4.scrobbleOn
        }
        return when (svc.id) {
            "lastfm" -> s4.scrobbleLastfmDetail
            "listenbrainz" -> s4.scrobbleListenbrainzDetail
            "maloja" -> s4.scrobbleMalojaDetail
            "tealfm" -> s4.scrobbleTealfmDetail
            else -> null
        }
    }

    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
    SettingsGroup(title = s4.scrobblingGroup) {
        if (services.isEmpty()) {
            listOf("lastfm", "librefm", "listenbrainz", "maloja", "tealfm").forEachIndexed { idx, id ->
                if (idx > 0) SettingsDivider()
                ScrobbleServiceRow(
                    title = serviceTitle(id),
                    subtitle = null,
                    linked = false,
                    enabled = false,
                    keyRefused = false,
                    connectLabel = s4.scrobbleConnect,
                    disconnectLabel = s4.scrobbleDisconnect,
                    onConnect = { connectingServiceId = id },
                    onToggleEnabled = {},
                    onDisconnect = {},
                )
            }
        } else {
            services.forEachIndexed { idx, svc ->
                if (idx > 0) SettingsDivider()
                ScrobbleServiceRow(
                    title = serviceTitle(svc.id),
                    subtitle = serviceSubtitle(svc),
                    linked = svc.linked,
                    enabled = svc.enabled,
                    keyRefused = svc.keyRefused,
                    connectLabel = s4.scrobbleConnect,
                    disconnectLabel = s4.scrobbleDisconnect,
                    onConnect = { connectingServiceId = svc.id },
                    onToggleEnabled = { on ->
                        scope.launch {
                            withContext(Dispatchers.IO) { scrobbleSetEnabled(dataDir, svc.id, on) }
                            refreshNonce++
                        }
                    },
                    onDisconnect = {
                        scope.launch {
                            withContext(Dispatchers.IO) { scrobbleDisconnect(dataDir, svc.id) }
                            refreshNonce++
                        }
                    },
                )
            }
        }
    }

    val providerSlugs = remember(strings.providerOfflineLabel) {
        listOf(
            "local" to strings.providerOfflineLabel,
            "youtube" to "YouTube Music",
            "tidal" to "TIDAL",
            "deezer" to "Deezer",
            "soundcloud" to "SoundCloud",
            "subsonic" to "Subsonic",
            "jellyfin" to "Jellyfin",
            "plex" to "Plex",
        )
    }

    SettingsGroup(title = s5.scrobbleSourcesGroup) {
        providerSlugs.forEachIndexed { idx, (slug, name) ->
            if (idx > 0) SettingsDivider()
            val allowed = slug !in scrobbleProvidersDisabled
            SettingsSwitchRow(
                title = s4.formatScrobbleProvider(name),
                subtitle = s4.formatScrobbleProviderDetail(name),
                checked = allowed,
                onCheckedChange = { checked ->
                    onToggleProviderDisabled(slug, !checked)
                },
            )
        }
    }
    }

    val targetId = connectingServiceId
    if (targetId != null) {
        ScrobbleConnectDialog(
            serviceId = targetId,
            serviceName = serviceTitle(targetId),
            dataDir = dataDir,
            s4 = s4,
            cancelLabel = strings.cancelAction,
            onOpenUrl = { url ->
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            },
            onConnected = {
                connectingServiceId = null
                refreshNonce++
            },
            onDismiss = { connectingServiceId = null },
        )
    }
}

@Composable
private fun ScrobbleServiceRow(
    title: String,
    subtitle: String?,
    linked: Boolean,
    enabled: Boolean,
    keyRefused: Boolean,
    connectLabel: String,
    disconnectLabel: String,
    onConnect: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onDisconnect: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 38.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = SonoraTextPrimary,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = if (keyRefused) SonoraDanger else SonoraTextSecondary,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (linked) {
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = SonoraOnPrimary,
                        checkedTrackColor = SonoraPrimary,
                        checkedBorderColor = SonoraPrimary,
                        uncheckedThumbColor = SonoraTextSecondary,
                        uncheckedTrackColor = SonoraMuted,
                        uncheckedBorderColor = SonoraBorder,
                    ),
                )
            } else {
                Box(
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(SonoraSurface)
                        .border(1.dp, SonoraBorder, RoundedCornerShape(8.dp))
                        .clickable(onClick = onConnect)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = connectLabel,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = SonoraTextPrimary,
                    )
                }
            }
        }
        if (linked) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onDisconnect)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = disconnectLabel,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = SonoraDanger,
                    )
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ScrobbleConnectDialog(
    serviceId: String,
    serviceName: String,
    dataDir: String,
    s4: Stage4Strings,
    cancelLabel: String,
    onOpenUrl: (String) -> Unit,
    onConnected: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var field1 by remember(serviceId) { mutableStateOf("") }
    var field2 by remember(serviceId) { mutableStateOf("") }
    var isBusy by remember(serviceId) { mutableStateOf(false) }
    var errorMsg by remember(serviceId) { mutableStateOf<String?>(null) }
    var authWebUrl by remember(serviceId) { mutableStateOf<String?>(null) }
    var completingToken by remember(serviceId) { mutableStateOf(false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = SonoraSurface,
        unfocusedContainerColor = SonoraSurface,
        focusedBorderColor = SonoraTextPrimary,
        unfocusedBorderColor = SonoraBorder,
        focusedTextColor = SonoraTextPrimary,
        unfocusedTextColor = SonoraTextPrimary,
        cursorColor = SonoraTextPrimary,
        focusedLabelColor = SonoraTextSecondary,
        unfocusedLabelColor = SonoraTextMuted,
    )

    if (authWebUrl != null) {
        AlertDialog(
            onDismissRequest = { if (!completingToken) onDismiss() },
            containerColor = SonoraPopover,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
            title = {
                Text(
                    text = s4.formatScrobbleTitle(serviceName),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SonoraTextPrimary,
                )
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (completingToken) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(2.dp),
                            color = SonoraPrimary,
                            trackColor = SonoraMuted,
                        )
                    }
                    errorMsg?.let { err ->
                        Text(
                            text = err,
                            fontSize = 12.sp,
                            color = SonoraDanger,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    AndroidView(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(380.dp),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.cacheMode = WebSettings.LOAD_DEFAULT
                                webChromeClient = WebChromeClient()
                                val handleCallback = fun(url: String?): Boolean {
                                    if (url == null || !url.startsWith("http://127.0.0.1:8990/scrobble")) {
                                        return false
                                    }
                                    if (completingToken) return true
                                    val token = runCatching { Uri.parse(url).getQueryParameter("token") }
                                        .getOrNull()
                                        .orEmpty()
                                    if (token.isBlank()) {
                                        errorMsg = s4.scrobbleFailed
                                        return true
                                    }
                                    completingToken = true
                                    errorMsg = null
                                    scope.launch {
                                        val res = withContext(Dispatchers.IO) {
                                            scrobbleCompleteAudioscrobbler(
                                                dataDir,
                                                serviceId,
                                                field1.trim(),
                                                field2.trim(),
                                                token,
                                            )
                                        }
                                        completingToken = false
                                        if (res.ok) {
                                            onConnected()
                                        } else {
                                            errorMsg = if (res.keyRefused) s4.scrobbleKeyRefused else res.error ?: s4.scrobbleFailed
                                        }
                                    }
                                    return true
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): Boolean = handleCallback(request?.url?.toString())

                                    override fun onPageStarted(
                                        view: WebView?,
                                        url: String?,
                                        favicon: android.graphics.Bitmap?,
                                    ) {
                                        handleCallback(url)
                                    }
                                }
                                loadUrl(authWebUrl.orEmpty())
                            }
                        },
                        onRelease = { view ->
                            view.stopLoading()
                            view.destroy()
                        },
                    )
                }
            },
            confirmButton = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    TextButton(shape = SonoraButtonShape, onClick = onDismiss) {
                        Text(cancelLabel, color = SonoraTextSecondary)
                    }
                }
            },
        )
        return
    }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        containerColor = SonoraPopover,
        titleContentColor = SonoraTextPrimary,
        textContentColor = SonoraTextSecondary,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.border(1.dp, SonoraPopupBorderColor, RoundedCornerShape(12.dp)),
        title = {
            Text(
                text = s4.formatScrobbleTitle(serviceName),
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (serviceId) {
                    "lastfm", "librefm" -> {
                        OutlinedTextField(
                            value = field1,
                            onValueChange = { field1 = it },
                            label = { Text(s4.apiKey) },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = field2,
                            onValueChange = { field2 = it },
                            label = { Text(s4.scrobbleSecret) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        val keyUrl = if (serviceId == "lastfm") {
                            "https://www.last.fm/api/account/create"
                        } else {
                            "https://libre.fm/api/account/create"
                        }
                        Text(
                            text = s4.scrobbleGetKey,
                            fontSize = 12.sp,
                            color = SonoraTextPrimary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { onOpenUrl(keyUrl) }
                                .padding(vertical = 4.dp),
                        )
                    }
                    "listenbrainz" -> {
                        OutlinedTextField(
                            value = field1,
                            onValueChange = { field1 = it },
                            label = { Text(s4.scrobbleToken) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = field2,
                            onValueChange = { field2 = it },
                            label = { Text(s4.scrobbleServerOptional) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = s4.scrobbleGetToken,
                            fontSize = 12.sp,
                            color = SonoraTextPrimary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { onOpenUrl("https://listenbrainz.org/settings/") }
                                .padding(vertical = 4.dp),
                        )
                    }
                    "maloja" -> {
                        OutlinedTextField(
                            value = field1,
                            onValueChange = { field1 = it },
                            label = { Text(s4.scrobbleServerOptional) },
                            placeholder = { Text("https://maloja.example.com", color = SonoraTextMuted) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = field2,
                            onValueChange = { field2 = it },
                            label = { Text(s4.apiKey) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    "tealfm" -> {
                        OutlinedTextField(
                            value = field1,
                            onValueChange = { field1 = it },
                            label = { Text(s4.scrobbleHandle) },
                            placeholder = { Text("alice.bsky.social", color = SonoraTextMuted) },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = field2,
                            onValueChange = { field2 = it },
                            label = { Text(s4.scrobbleAppPassword) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            text = s4.scrobbleCreatePassword,
                            fontSize = 12.sp,
                            color = SonoraTextPrimary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { onOpenUrl("https://bsky.app/settings/app-passwords") }
                                .padding(vertical = 4.dp),
                        )
                    }
                }
                errorMsg?.let { err ->
                    Text(
                        text = err,
                        fontSize = 12.sp,
                        color = SonoraDanger,
                    )
                }
            }
        },
        confirmButton = {
            SonoraDialogButtonRow(
                dismissLabel = cancelLabel,
                onDismiss = onDismiss,
                dismissEnabled = !isBusy,
                confirmLabel = s4.scrobbleConnect,
                confirmEnabled = !isBusy,
                confirmFilled = true,
                onConfirm = {
                    isBusy = true
                    errorMsg = null
                    scope.launch {
                        when (serviceId) {
                            "lastfm", "librefm" -> {
                                val key = field1.trim()
                                val secret = field2.trim()
                                val validRes = if (serviceId == "lastfm") {
                                    withContext(Dispatchers.IO) {
                                        scrobbleValidateLastfmKeys(key, secret)
                                    }
                                } else {
                                    null
                                }
                                if (validRes != null && !validRes.ok) {
                                    isBusy = false
                                    errorMsg = if (validRes.keyRefused) s4.scrobbleKeyRefused else validRes.error ?: s4.scrobbleFailed
                                    return@launch
                                }
                                val url = scrobbleGetAuthUrl(serviceId, key)
                                isBusy = false
                                if (url != null) {
                                    authWebUrl = url
                                } else {
                                    errorMsg = s4.scrobbleFailed
                                }
                            }
                            "listenbrainz" -> {
                                val res = withContext(Dispatchers.IO) {
                                    scrobbleConnectListenbrainz(dataDir, field1.trim(), field2.trim())
                                }
                                isBusy = false
                                if (res.ok) onConnected() else errorMsg = res.error ?: s4.scrobbleFailed
                            }
                            "maloja" -> {
                                val res = withContext(Dispatchers.IO) {
                                    scrobbleConnectMaloja(dataDir, field1.trim(), field2.trim())
                                }
                                isBusy = false
                                if (res.ok) onConnected() else errorMsg = res.error ?: s4.scrobbleFailed
                            }
                            "tealfm" -> {
                                val res = withContext(Dispatchers.IO) {
                                    scrobbleConnectTealfm(dataDir, field1.trim(), field2.trim())
                                }
                                isBusy = false
                                if (res.ok) onConnected() else errorMsg = res.error ?: s4.scrobbleFailed
                            }
                            else -> isBusy = false
                        }
                    }
                },
            )
        },
    )
}
