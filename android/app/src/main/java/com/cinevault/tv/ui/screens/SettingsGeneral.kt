package com.cinevault.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.cinevault.tv.network.DnsProvider
import com.cinevault.tv.ui.components.CineTVButton
import com.cinevault.tv.ui.theme.CineAccentRed
import com.cinevault.tv.ui.theme.CineBorder
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.CineWarningStrong
import com.cinevault.tv.ui.theme.LayoutModeStore

internal fun LazyListScope.settingsGeneralSection(
    layoutStore: LayoutModeStore,
    autoplayPreviews: Boolean,
    platformsSummary: String,
    platformsRowFocusRequester: FocusRequester,
    onPlatformsRowFocusChanged: (Boolean) -> Unit,
    onOpenPlatformsSettings: () -> Unit,
    activeDnsProvider: DnsProvider,
    customDohUrl: String,
    dnsRowFocusRequester: FocusRequester,
    onDnsRowFocusChanged: (Boolean) -> Unit,
    onOpenDnsPicker: () -> Unit,
    dnsTestStatusText: String,
    isTestingDns: Boolean,
    onTestDns: () -> Unit,
    firstItemFocusRequester: FocusRequester? = null,
    sidebarFocusRequester: FocusRequester? = null
) {
    item(key = "general_previews_header") {
        SettingsGroupHeader(title = "TV Previews")
    }

    item(key = "general_autoplay_previews") {
        SettingsSwitchRow(
            title = "Autoplay previews",
            description = if (autoplayPreviews) {
                "Plays trailers automatically when dwelling on Home cards"
            } else {
                "Shows still backdrop only when cards expand"
            },
            checked = autoplayPreviews,
            onCheckedChange = { enabled -> layoutStore.setAutoplayPreviews(enabled) },
            icon = Icons.Default.Tv,
            modifier = Modifier
                .then(if (firstItemFocusRequester != null) Modifier.focusRequester(firstItemFocusRequester) else Modifier)
                .focusProperties {
                    if (firstItemFocusRequester != null) up = FocusRequester.Cancel
                    if (sidebarFocusRequester != null) left = sidebarFocusRequester
                    right = FocusRequester.Cancel
                }
        )
    }

    item(key = "general_home_header") {
        SettingsGroupHeader(title = "Home Screen")
    }

    item(key = "general_streaming_platforms") {
        SettingsRow(
            title = "Streaming Platforms",
            description = "Reorder or hide streaming platforms for this profile. A custom order overrides automatic most-opened sorting.",
            value = platformsSummary,
            icon = Icons.Default.LiveTv,
            onClick = onOpenPlatformsSettings,
            onFocusStateChange = onPlatformsRowFocusChanged,
            modifier = Modifier
                .focusRequester(platformsRowFocusRequester)
                .focusProperties {
                    if (sidebarFocusRequester != null) left = sidebarFocusRequester
                    right = FocusRequester.Cancel
                }
        )
    }

    item(key = "general_dns_header") {
        SettingsGroupHeader(
            title = "Network & Private DNS",
            subtitle = "Use encrypted DNS-over-HTTPS (DoH) to bypass ISP blocks and speed up add-ons & streams."
        )
    }

    item(key = "general_private_dns") {
        val dnsDesc = if (activeDnsProvider == DnsProvider.CUSTOM && customDohUrl.isNotBlank()) {
            customDohUrl
        } else {
            activeDnsProvider.description
        }
        SettingsRow(
            title = "Private DNS (DoH)",
            description = dnsDesc,
            value = activeDnsProvider.shortLabel,
            icon = Icons.Default.Dns,
            onClick = onOpenDnsPicker,
            onFocusStateChange = onDnsRowFocusChanged,
            modifier = Modifier
                .focusRequester(dnsRowFocusRequester)
                .focusProperties {
                    if (sidebarFocusRequester != null) left = sidebarFocusRequester
                    right = FocusRequester.Cancel
                }
        )
    }

    item(key = "general_test_dns") {
        SettingsRow(
            title = "Test DNS connection",
            description = dnsTestStatusText,
            value = if (isTestingDns) "Testing…" else "Test",
            icon = Icons.Default.NetworkCheck,
            onClick = onTestDns,
            modifier = Modifier.focusProperties {
                down = FocusRequester.Cancel
                if (sidebarFocusRequester != null) left = sidebarFocusRequester
                right = FocusRequester.Cancel
            }
        )
    }
}

@Composable
internal fun CustomDohUrlDialog(
    initialUrl: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    var urlText by remember(initialUrl) {
        mutableStateOf(if (initialUrl.isNotBlank()) initialUrl else "https://")
    }
    var validationError by remember { mutableStateOf<String?>(null) }
    val inputFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { inputFocus.requestFocus() }
    }

    val dialogGlassBrush = remember {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.0f to Color(0xE8161922),
                0.5f to Color(0xE010131A),
                1.0f to Color(0xEE0B0D12)
            )
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .widthIn(min = 380.dp, max = 540.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(dialogGlassBrush)
                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(16.dp))
                .padding(22.dp)
        ) {
            Text(
                text = "Custom DoH URL",
                color = CineTextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Enter an HTTPS DNS-over-HTTPS endpoint (for example, NextDNS or Control D profile URL).",
                color = CineTextSecondary,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
            OutlinedTextField(
                value = urlText,
                onValueChange = {
                    urlText = it
                    validationError = null
                },
                singleLine = true,
                label = { Text("https://.../dns-query") },
                placeholder = { Text("https://dns.nextdns.io/your-id") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CineAccentRed,
                    unfocusedBorderColor = CineBorder,
                    focusedTextColor = CineTextPrimary,
                    unfocusedTextColor = CineTextPrimary,
                    cursorColor = CineAccentRed,
                    focusedLabelColor = CineAccentRed,
                    unfocusedLabelColor = CineTextSecondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(inputFocus)
            )
            if (!validationError.isNullOrBlank()) {
                Text(
                    text = validationError!!,
                    color = CineWarningStrong,
                    fontSize = 12.sp
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                CineTVButton(
                    text = "Save",
                    isPrimary = true,
                    onClick = {
                        val trimmed = urlText.trim()
                        if (!DnsProvider.isValidCustomDohUrl(trimmed)) {
                            validationError = "Enter a valid https:// DoH URL without spaces."
                        } else {
                            onSave(trimmed)
                        }
                    }
                )
                CineTVButton(
                    text = "Cancel",
                    isPrimary = false,
                    onClick = onDismiss
                )
            }
        }
    }
}
