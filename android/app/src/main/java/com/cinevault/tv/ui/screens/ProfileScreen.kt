package com.cinevault.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.data.MAIN_PROFILE
import com.cinevault.tv.data.Profile
import com.cinevault.tv.data.ProfileStore
import com.cinevault.tv.ui.components.tvDialogButtonFocusHighlight
import com.cinevault.tv.ui.components.tvTextFieldFocusEscape
import com.cinevault.tv.ui.theme.InterFontFamily

private val AvatarColors = listOf(
    Color(0xFF1F80E0), Color(0xFFE5A00D), Color(0xFF2FA56B), Color(0xFFD93A3A), Color(0xFF8A55D7)
)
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

    Column(
        Modifier.fillMaxSize().background(Color.Black),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            if (managing) "Manage profiles" else "Who's watching?",
            color = Color.White, fontSize = 36.sp, fontFamily = InterFontFamily
        )
        Spacer(Modifier.height(36.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(28.dp),
            modifier = Modifier.focusRestorer()
        ) {
            profiles.forEach { p ->
                val requester = tileRequesters.getOrPut(p.id) { FocusRequester() }
                Tile(
                    name = p.name,
                    color = AvatarColors[p.color.mod(AvatarColors.size)],
                    modifier = Modifier.focusRequester(requester),
                    onClick = {
                        if (managing) {
                            dialogOriginKey = p.id
                            editing = p
                        } else {
                            store.activeId = p.id
                            CineVaultApplication.instance.libraryStore.switchProfile(p.id)
                            onSelected()
                        }
                    }
                ) {
                    Face()
                    if (managing) Icon(
                        Icons.Default.Edit, "Edit", tint = Color.White,
                        modifier = Modifier.fillMaxSize().background(Color(0x99000000)).padding(40.dp)
                    )
                }
            }
            if (profiles.size < MAX_PROFILES) {
                Tile(
                    name = "Add profile",
                    color = Color(0xFF222222),
                    modifier = Modifier.focusRequester(addProfileFocus),
                    onClick = {
                        dialogOriginKey = "__add__"
                        editing = Profile("p${System.currentTimeMillis()}", "", profiles.size)
                    }
                ) {
                    Icon(Icons.Default.Add, null, tint = Color.Gray, modifier = Modifier.size(56.dp))
                }
            }
        }
        Spacer(Modifier.height(44.dp))
        OutlinedButton(
            onClick = { managing = !managing },
            modifier = Modifier.tvDialogButtonFocusHighlight()
        ) {
            Text(if (managing) "Done" else "Manage profiles", color = Color.White)
        }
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
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (exists) "Edit profile" else "Add profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(14) },
                        label = { Text("Name") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                keyboardController?.hide()
                                dialogFocusManager.moveFocus(FocusDirection.Down)
                            }
                        ),
                        modifier = Modifier
                            .focusRequester(nameFieldFocus)
                            .tvTextFieldFocusEscape()
                    )
                    OutlinedButton(
                        onClick = { color = (color + 1) % AvatarColors.size },
                        modifier = Modifier.tvDialogButtonFocusHighlight()
                    ) {
                        Box(Modifier.size(24.dp).background(AvatarColors[color % AvatarColors.size]))
                        Spacer(Modifier.width(10.dp))
                        Text("Change colour")
                    }
                    if (exists && target.id != MAIN_PROFILE) TextButton(
                        onClick = {
                            CineVaultApplication.instance.libraryStore.deleteProfileData(target.id)
                            if (store.activeId == target.id) {
                                store.activeId = MAIN_PROFILE
                                CineVaultApplication.instance.libraryStore.switchProfile(MAIN_PROFILE)
                            }
                            commit(profiles.filterNot { it.id == target.id })
                        },
                        modifier = Modifier.tvDialogButtonFocusHighlight()
                    ) { Text("Delete profile and its history") }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        val saved = target.copy(name = name.trim(), color = color)
                        commit(if (exists) profiles.map { if (it.id == saved.id) saved else it } else profiles + saved)
                    },
                    modifier = Modifier.tvDialogButtonFocusHighlight()
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(
                    onClick = { editing = null },
                    modifier = Modifier.tvDialogButtonFocusHighlight()
                ) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun Tile(
    name: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    content: @Composable BoxScope.() -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(6.dp)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier
                .scale(if (focused) 1.12f else 1f)
                .size(128.dp)
                .onFocusChanged { focused = it.isFocused }
                .border(3.dp, if (focused) Color.White else Color.Transparent, shape)
                .clip(shape)
                .background(color)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
            content = content
        )
        Spacer(Modifier.height(18.dp))
        Text(name, color = if (focused) Color.White else Color.Gray, fontSize = 18.sp)
    }
}

@Composable
private fun Face() {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        drawCircle(Color.White, w * 0.055f, Offset(w * 0.3f, w * 0.4f))
        drawCircle(Color.White, w * 0.055f, Offset(w * 0.7f, w * 0.4f))
        drawArc(
            Color.White, 20f, 140f, false,
            topLeft = Offset(w * 0.28f, w * 0.4f), size = Size(w * 0.44f, w * 0.34f),
            style = Stroke(w * 0.055f, cap = StrokeCap.Round)
        )
    }
}
