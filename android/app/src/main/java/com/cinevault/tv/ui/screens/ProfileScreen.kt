package com.cinevault.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.data.MAIN_PROFILE
import com.cinevault.tv.data.Profile
import com.cinevault.tv.data.ProfileStore
import com.cinevault.tv.ui.components.CineInteractiveSurface
import com.cinevault.tv.ui.components.CineProfileAvatar
import com.cinevault.tv.ui.components.CineProfilePalette
import com.cinevault.tv.ui.components.CineTVButtonRole
import com.cinevault.tv.ui.components.CineTVDialog
import com.cinevault.tv.ui.components.CineTVDialogButton
import com.cinevault.tv.ui.components.ScreenSessionCache
import com.cinevault.tv.ui.components.cineProfileSwatch
import com.cinevault.tv.ui.components.tvTextFieldFocusEscape
import com.cinevault.tv.ui.theme.CineBackgroundDeep
import com.cinevault.tv.ui.theme.CineCard
import com.cinevault.tv.ui.theme.CineObsidian
import com.cinevault.tv.ui.theme.CineTextPrimary
import com.cinevault.tv.ui.theme.CineTextSecondary
import com.cinevault.tv.ui.theme.DisplayFontFamily
import com.cinevault.tv.ui.theme.InterFontFamily

private const val MAX_PROFILES = 5

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ProfileScreen(
    onSelected: () -> Unit,
    onCancel: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val store = remember { ProfileStore(context) }
    var profiles by remember { mutableStateOf(store.load()) }
    var managing by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Profile?>(null) }
    val tileRequesters = remember { mutableMapOf<String, FocusRequester>() }
    val addProfileFocus = remember { FocusRequester() }
    var dialogOriginKey by remember { mutableStateOf<String?>(null) }
    var hasInitialFocus by remember { mutableStateOf(false) }
    val focusTargetId = remember(profiles, store.activeId) {
        profiles.firstOrNull { it.id == store.activeId }?.id ?: profiles.firstOrNull()?.id
    }

    LaunchedEffect(editing == null, focusTargetId) {
        if (editing == null) {
            val origin = dialogOriginKey
            if (origin != null) {
                dialogOriginKey = null
                withFrameNanos { }
                val targetRequester = if (origin == "__add__") {
                    if (profiles.size < MAX_PROFILES) addProfileFocus else focusTargetId?.let { tileRequesters[it] }
                } else {
                    tileRequesters[origin] ?: focusTargetId?.let { tileRequesters[it] }
                }
                val restored = targetRequester?.let { runCatching { it.requestFocus() }.isSuccess } == true
                if (!restored && focusTargetId != null) {
                    tileRequesters[focusTargetId]?.let { runCatching { it.requestFocus() } }
                }
            } else if (!hasInitialFocus && focusTargetId != null) {
                hasInitialFocus = true
                withFrameNanos { }
                tileRequesters[focusTargetId]?.let { runCatching { it.requestFocus() } }
            }
        }
    }
    BackHandler(enabled = managing || onCancel != null) {
        if (managing) managing = false else onCancel?.invoke()
    }

    val backdropBrush = remember {
        Brush.radialGradient(
            colors = listOf(CineCard, CineBackgroundDeep, CineObsidian),
            radius = 1100f
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(backdropBrush),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (managing) "MANAGE PROFILES" else "PROFILES",
            color = CineTextSecondary,
            fontFamily = InterFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.6.sp
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = if (managing) "Select a profile to edit" else "Who's watching?",
            color = CineTextPrimary,
            fontFamily = DisplayFontFamily,
            fontSize = 36.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.6).sp
        )
        Spacer(Modifier.height(42.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(26.dp),
            modifier = Modifier.focusRestorer()
        ) {
            profiles.forEach { p ->
                val requester = tileRequesters.getOrPut(p.id) { FocusRequester() }
                ProfileTile(
                    name = p.name,
                    modifier = Modifier.focusRequester(requester),
                    onClick = {
                        if (managing) {
                            dialogOriginKey = p.id
                            editing = p
                        } else {
                            if (store.activeId != p.id) {
                                store.activeId = p.id
                                ScreenSessionCache.clearAll()
                                CineVaultApplication.instance.libraryStore.switchProfile(p.id)
                            }
                            onSelected()
                        }
                    }
                ) {
                    CineProfileAvatar(
                        name = p.name,
                        colorIndex = p.color,
                        monogramSize = 48.sp,
                        cornerRadius = 6.dp,
                        maxChars = 2,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (managing) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.62f))
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color.Black.copy(alpha = 0.72f))
                                    .border(1.dp, Color.White.copy(alpha = 0.42f), RoundedCornerShape(4.dp))
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = "Edit",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
            if (profiles.size < MAX_PROFILES) {
                ProfileTile(
                    name = "Add profile",
                    modifier = Modifier.focusRequester(addProfileFocus),
                    onClick = {
                        dialogOriginKey = "__add__"
                        editing = Profile("p${System.currentTimeMillis()}", "", profiles.size)
                    }
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(CineCard)
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Add profile",
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(48.dp))
        CineTVDialogButton(
            text = if (managing) "Done" else "Manage profiles",
            role = if (managing) CineTVButtonRole.PRIMARY else CineTVButtonRole.SECONDARY,
            onClick = { managing = !managing }
        )
    }

    editing?.let { target ->
        var name by remember(target.id) { mutableStateOf(target.name) }
        var color by remember(target.id) { mutableIntStateOf(target.color) }
        val exists = profiles.any { it.id == target.id }
        val nameFieldFocus = remember(target.id) { FocusRequester() }
        val dialogFocusManager = LocalFocusManager.current
        val keyboardController = LocalSoftwareKeyboardController.current

        LaunchedEffect(target.id) {
            withFrameNanos { }
            runCatching { nameFieldFocus.requestFocus() }
        }

        fun commit(list: List<Profile>) {
            profiles = list
            store.save(list)
            editing = null
        }

        CineTVDialog(
            title = if (exists) "Edit profile" else "New profile",
            subtitle = "Choose a display name and monogram color.",
            onDismissRequest = { editing = null },
            maxWidth = 540.dp,
            content = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    CineProfileAvatar(
                        name = name.ifBlank { "P" },
                        colorIndex = color,
                        monogramSize = 36.sp,
                        cornerRadius = 6.dp,
                        maxChars = 2,
                        modifier = Modifier.size(92.dp)
                    )
                    Column(
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it.take(14) },
                            label = {
                                Text(
                                    "Profile name",
                                    fontFamily = InterFontFamily,
                                    fontSize = 12.sp
                                )
                            },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = CineTextPrimary,
                                fontFamily = InterFontFamily,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            shape = RoundedCornerShape(4.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = CineBackgroundDeep,
                                unfocusedContainerColor = CineBackgroundDeep,
                                focusedBorderColor = Color.White,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.20f),
                                focusedLabelColor = Color.White,
                                unfocusedLabelColor = CineTextSecondary,
                                cursorColor = Color.White
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    keyboardController?.hide()
                                    dialogFocusManager.moveFocus(FocusDirection.Down)
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(nameFieldFocus)
                                .tvTextFieldFocusEscape()
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CineProfilePalette.indices.forEach { idx ->
                                ProfileColorSwatch(
                                    colorIndex = idx,
                                    selected = color.mod(CineProfilePalette.size) == idx,
                                    onClick = { color = idx }
                                )
                            }
                        }
                    }
                }
            },
            footerStart = if (exists && target.id != MAIN_PROFILE) {
                {
                    CineTVDialogButton(
                        text = "Delete profile",
                        role = CineTVButtonRole.DESTRUCTIVE,
                        onClick = {
                            CineVaultApplication.instance.libraryStore.deleteProfileData(target.id)
                            if (store.activeId == target.id) {
                                store.activeId = MAIN_PROFILE
                                ScreenSessionCache.clearAll()
                                CineVaultApplication.instance.libraryStore.switchProfile(MAIN_PROFILE)
                            }
                            commit(profiles.filterNot { it.id == target.id })
                        }
                    )
                }
            } else null,
            actions = {
                CineTVDialogButton(
                    text = "Cancel",
                    role = CineTVButtonRole.SECONDARY,
                    onClick = { editing = null }
                )
                CineTVDialogButton(
                    text = "Save",
                    role = CineTVButtonRole.PRIMARY,
                    enabled = name.isNotBlank(),
                    onClick = {
                        val saved = target.copy(name = name.trim(), color = color)
                        commit(if (exists) profiles.map { if (it.id == saved.id) saved else it } else profiles + saved)
                    }
                )
            }
        )
    }
}

@Composable
private fun ProfileColorSwatch(
    colorIndex: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    val swatch = cineProfileSwatch(colorIndex)
    val shape = RoundedCornerShape(4.dp)
    CineInteractiveSurface(
        onClick = onClick,
        shape = shape,
        containerColor = swatch.base,
        focusedContainerColor = swatch.base,
        borderWidth = if (selected) 2.dp else 1.dp,
        borderColor = if (selected) Color.White else Color.White.copy(alpha = 0.22f),
        focusedBorderWidth = 2.5.dp,
        focusedBorderColor = Color.White,
        glowColor = Color.Transparent,
        focusedScale = 1.12f,
        focusedElevation = 0.dp,
        restingElevation = 0.dp,
        cornerRadius = 4.dp,
        modifier = Modifier.size(34.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.linearGradient(listOf(swatch.base, swatch.deep)))
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = swatch.label,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ProfileTile(
    name: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.08f else 1f,
        animationSpec = tween(durationMillis = 150),
        label = "profileTileScale"
    )
    val outerShape = RoundedCornerShape(8.dp)
    val innerShape = RoundedCornerShape(6.dp)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    ) {
        Box(
            modifier = modifier
                .size(136.dp)
                .onFocusChanged { focused = it.isFocused }
                .border(
                    width = if (focused) 2.5.dp else 0.dp,
                    color = if (focused) Color.White else Color.Transparent,
                    shape = outerShape
                )
                .padding(4.dp)
                .clip(innerShape)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
            content = content
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = name,
            color = if (focused) Color.White else CineTextSecondary,
            fontFamily = InterFontFamily,
            fontSize = 16.sp,
            fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
