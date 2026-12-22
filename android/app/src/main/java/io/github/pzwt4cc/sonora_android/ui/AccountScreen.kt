package io.github.pzwt4cc.sonora_android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.pzwt4cc.sonora_android.R
import io.github.pzwt4cc.sonora_android.i18n.LocalAppStrings
import io.github.pzwt4cc.sonora_android.i18n.stage4StringsFor
import io.github.pzwt4cc.sonora_android.i18n.stage5StringsFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.sonora_ffi.ProviderAccountSummary
import uniffi.sonora_ffi.ProviderSessionSummary
import uniffi.sonora_ffi.listProviderAccounts

@Composable
internal fun AccountScreen(
    dataDir: String,
    activeProvider: MusicProviderOption,
    sessions: Map<String, ProviderSessionSummary>,
    accountsRefreshNonce: Int = 0,
    onBack: () -> Unit,
    onSelectProvider: (MusicProviderOption) -> Unit,
    onSignInProvider: (MusicProviderOption) -> Unit,
    onSignOutProvider: (MusicProviderOption) -> Unit,
    onSwitchAccount: (MusicProviderOption, String) -> Unit = { _, _ -> },
    onRemoveAccount: (MusicProviderOption, String) -> Unit = { _, _ -> },
    onOpenSubsonicFolders: () -> Unit = {},
) {
    val strings = LocalAppStrings.current
    val s4 = remember(strings.localeTag) { stage4StringsFor(strings.localeTag) }
    val s5 = remember(strings.localeTag) { stage5StringsFor(strings.localeTag) }
    val effectiveProvider = if (activeProvider != MusicProviderOption.Offline && sessions[activeProvider.slug] == null) {
        MusicProviderOption.Offline
    } else {
        activeProvider
    }

    var accountsByProvider by remember { mutableStateOf<Map<String, List<ProviderAccountSummary>>>(emptyMap()) }
    LaunchedEffect(dataDir, sessions, accountsRefreshNonce) {
        accountsByProvider = withContext(Dispatchers.IO) {
            MusicProviderOption.entries
                .filter { it != MusicProviderOption.Offline && sessions[it.slug] != null }
                .associate { opt ->
                    opt.slug to runCatching { listProviderAccounts(dataDir, opt.slug) }.getOrDefault(emptyList())
                }
        }
    }

    BackHandler(onBack = onBack)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = SonoraBg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_sonora_chevron_left),
                        contentDescription = strings.back,
                        tint = SonoraTextPrimary,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Spacer(modifier = Modifier.width(2.dp))
                Text(
                    text = s4.accountTitle,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.4).sp,
                    color = SonoraTextPrimary,
                )
            }
            HorizontalDivider(color = SonoraRowDivider, thickness = 1.dp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ProviderProfileCard(
                    provider = effectiveProvider,
                    session = sessions[effectiveProvider.slug],
                    avatarSize = 60.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                )

                HorizontalDivider(color = SonoraRowDivider, thickness = 0.5.dp)

                Text(
                    text = strings.providerGroup,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = SonoraTextSecondary,
                    modifier = Modifier.padding(start = 2.dp),
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MusicProviderOption.entries.forEach { option ->
                        val session = sessions[option.slug]
                        val stored = option == MusicProviderOption.Offline || session != null
                        val selected = option == effectiveProvider
                        val accounts = accountsByProvider[option.slug].orEmpty()
                        AccountProviderTile(
                            option = option,
                            session = session,
                            accounts = accounts,
                            stored = stored,
                            selected = selected,
                            addLabel = s5.addAccountAction,
                            guestLabel = s5.guestBadge,
                            foldersLabel = s5.subsonicFoldersTitle,
                            onCardClick = {
                                if (stored) {
                                    onSelectProvider(option)
                                } else {
                                    onSignInProvider(option)
                                }
                            },
                            onSignInClick = { onSignInProvider(option) },
                            onSignOutClick = { onSignOutProvider(option) },
                            onSwitchAccount = { accId -> onSwitchAccount(option, accId) },
                            onRemoveAccount = { accId -> onRemoveAccount(option, accId) },
                            onOpenFolders = if (option == MusicProviderOption.Subsonic && session != null) {
                                onOpenSubsonicFolders
                            } else {
                                null
                            },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountProviderTile(
    option: MusicProviderOption,
    session: ProviderSessionSummary?,
    accounts: List<ProviderAccountSummary>,
    stored: Boolean,
    selected: Boolean,
    addLabel: String,
    guestLabel: String,
    foldersLabel: String,
    onCardClick: () -> Unit,
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onSwitchAccount: (String) -> Unit,
    onRemoveAccount: (String) -> Unit,
    onOpenFolders: (() -> Unit)?,
) {
    val strings = LocalAppStrings.current
    val shape = RoundedCornerShape(10.dp)
    val fillColor = when {
        selected -> SonoraTableActive
        stored -> SonoraSurface
        else -> Color.Transparent
    }
    val borderColor = if (selected) SonoraPrimary.copy(alpha = 0.72f) else SonoraBorder
    val accountHint = if (session?.isGuest == true) {
        guestLabel
    } else {
        session?.accountDetail?.takeIf { it.isNotBlank() }
            ?: session?.accountLabel?.takeIf { it.isNotBlank() && it != option.label(strings) && it != option.displayName }
    }

    val statusText: String? = when {
        selected && option == MusicProviderOption.Offline -> strings.providerActiveStatus
        selected -> listOfNotNull(
            strings.providerActiveStatus,
            accountHint,
        ).joinToString(" · ")
        session?.isGuest == true -> guestLabel
        session != null -> listOfNotNull(
            strings.providerSignedInStatus,
            accountHint,
        ).joinToString(" · ")
        option == MusicProviderOption.Offline -> strings.providerOfflineDesc
        else -> null
    }

    val iconTint = when {
        option == MusicProviderOption.Offline -> if (selected) SonoraPrimary else SonoraTextSecondary
        selected -> option.brandColor()
        stored -> option.brandColor().copy(alpha = 0.8f)
        else -> SonoraTextMuted.copy(alpha = 0.55f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(fillColor)
            .then(
                if (stored) {
                    Modifier.border(width = 1.dp, color = borderColor, shape = shape)
                } else {
                    Modifier.drawBehind {
                        val strokePx = 1.dp.toPx()
                        val cornerPx = 10.dp.toPx()
                        drawRoundRect(
                            color = borderColor,
                            cornerRadius = CornerRadius(cornerPx, cornerPx),
                            style = Stroke(
                                width = strokePx,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f),
                            ),
                        )
                    }
                },
            )
            .clickable(onClick = onCardClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Icon(
                painter = painterResource(option.iconRes()),
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(22.dp),
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = option.label(strings),
                    fontSize = 15.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (stored) SonoraTextPrimary else SonoraTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!statusText.isNullOrBlank()) {
                    Text(
                        text = statusText,
                        fontSize = 12.sp,
                        color = if (selected) SonoraPrimary else SonoraTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (option != MusicProviderOption.Offline) {
                if (session != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SonoraPopover,
                        border = BorderStroke(1.dp, SonoraBorder),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onSignOutClick),
                    ) {
                        Text(
                            text = strings.signOutAction,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (selected) SonoraTextPrimary else SonoraTextSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                } else {
                    Text(
                        text = strings.signInAction,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = SonoraTextSecondary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onSignInClick)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }
            } else if (selected) {
                Icon(
                    painter = painterResource(R.drawable.ic_sonora_check),
                    contentDescription = null,
                    tint = SonoraPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        if (option != MusicProviderOption.Offline && session != null) {
            HorizontalDivider(
                color = SonoraRowDivider,
                thickness = 0.5.dp,
                modifier = Modifier.padding(horizontal = 14.dp),
            )
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (accounts.size > 1) {
                    accounts.forEach { acc ->
                        val label = acc.accountDetail?.takeIf { it.isNotBlank() }
                            ?: acc.accountLabel?.takeIf { it.isNotBlank() }
                            ?: acc.accountId
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = if (acc.isActive) SonoraPrimary.copy(alpha = 0.16f) else SonoraPopover,
                            border = BorderStroke(1.dp, if (acc.isActive) SonoraPrimary else SonoraBorder),
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .clickable {
                                    if (!acc.isActive) onSwitchAccount(acc.accountId)
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = if (acc.isActive) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (acc.isActive) SonoraPrimary else SonoraTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable { onRemoveAccount(acc.accountId) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_sonora_close),
                                        contentDescription = null,
                                        tint = SonoraTextMuted,
                                        modifier = Modifier.size(11.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = SonoraPopover,
                    border = BorderStroke(1.dp, SonoraBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .clickable(onClick = onSignInClick),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_sonora_plus),
                            contentDescription = null,
                            tint = SonoraTextSecondary,
                            modifier = Modifier.size(11.dp),
                        )
                        Text(
                            text = addLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = SonoraTextSecondary,
                        )
                    }
                }
                if (onOpenFolders != null) {
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = SonoraPopover,
                        border = BorderStroke(1.dp, SonoraBorder),
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .clickable(onClick = onOpenFolders),
                    ) {
                        Text(
                            text = foldersLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = SonoraTextSecondary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}
