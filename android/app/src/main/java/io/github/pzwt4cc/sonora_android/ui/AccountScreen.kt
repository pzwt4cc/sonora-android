package io.github.pzwt4cc.sonora_android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.remember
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
import uniffi.sonora_ffi.ProviderSessionSummary

@Composable
internal fun AccountScreen(
    activeProvider: MusicProviderOption,
    sessions: Map<String, ProviderSessionSummary>,
    onBack: () -> Unit,
    onSelectProvider: (MusicProviderOption) -> Unit,
    onSignInProvider: (MusicProviderOption) -> Unit,
    onSignOutProvider: (MusicProviderOption) -> Unit,
) {
    val strings = LocalAppStrings.current
    val s4 = remember(strings.localeTag) { stage4StringsFor(strings.localeTag) }
    val effectiveProvider = if (activeProvider != MusicProviderOption.Offline && sessions[activeProvider.slug] == null) {
        MusicProviderOption.Offline
    } else {
        activeProvider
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
                        AccountProviderTile(
                            option = option,
                            session = session,
                            stored = stored,
                            selected = selected,
                            onCardClick = {
                                if (stored) {
                                    onSelectProvider(option)
                                } else {
                                    onSignInProvider(option)
                                }
                            },
                            onSignInClick = { onSignInProvider(option) },
                            onSignOutClick = { onSignOutProvider(option) },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun AccountProviderTile(
    option: MusicProviderOption,
    session: ProviderSessionSummary?,
    stored: Boolean,
    selected: Boolean,
    onCardClick: () -> Unit,
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val shape = RoundedCornerShape(10.dp)
    val fillColor = when {
        selected -> SonoraTableActive
        stored -> SonoraSurface
        else -> Color.Transparent
    }
    val borderColor = if (selected) SonoraPrimary.copy(alpha = 0.72f) else SonoraBorder
    val accountHint = session?.accountDetail?.takeIf { it.isNotBlank() }
        ?: session?.accountLabel?.takeIf { it.isNotBlank() && it != option.label(strings) && it != option.displayName }

    val statusText: String? = when {
        selected && option == MusicProviderOption.Offline -> strings.providerActiveStatus
        selected -> listOfNotNull(
            strings.providerActiveStatus,
            accountHint,
        ).joinToString(" · ")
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

    Box(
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
    }
}
