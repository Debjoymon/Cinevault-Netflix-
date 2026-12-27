package com.cinevault.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinevault.tv.CineVaultApplication
import com.cinevault.tv.data.MAIN_PROFILE
import com.cinevault.tv.data.Profile
import com.cinevault.tv.data.ProfileStore
import com.cinevault.tv.ui.theme.InterFontFamily

private val AvatarColors = listOf(
    Color(0xFF1F80E0), Color(0xFFE5A00D), Color(0xFF2FA56B), Color(0xFFD93A3A), Color(0xFF8A55D7)
)
private const val MAX_PROFILES = 5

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
    val firstFocus = remember { FocusRequester() }
    val focusTargetId = remember(profiles, store.activeId) {
        profiles.firstOrNull { it.id == store.activeId }?.id ?: profiles.firstOrNull()?.id
    }

    LaunchedEffect(editing == null, focusTargetId) {
        if (editing == null && focusTargetId != null) {
            withFrameNanos { }
            runCatching { firstFocus.requestFocus() }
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
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            profiles.forEach { p ->
                Tile(
                    name = p.name,
                    color = AvatarColors[p.color.mod(AvatarColors.size)],
                    modifier = if (p.id == focusTargetId) Modifier.focusRequester(firstFocus) else Modifier,
                    onClick = {
                        if (managing) editing = p else {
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
                Tile("Add profile", Color(0xFF222222), onClick = {
                    editing = Profile("p${System.currentTimeMillis()}", "", profiles.size)
                }) {
                    Icon(Icons.Default.Add, null, tint = Color.Gray, modifier = Modifier.size(56.dp))
                }
            }
        }
        Spacer(Modifier.height(44.dp))
        OutlinedButton(onClick = { managing = !managing }) {
            Text(if (managing) "Done" else "Manage profiles", color = Color.White)
        }
    }

    editing?.let { target ->
        var name by remember(target.id) { mutableStateOf(target.name) }
        var color by remember(target.id) { mutableIntStateOf(target.color) }
        val exists = profiles.any { it.id == target.id }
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
                    OutlinedTextField(name, { name = it.take(14) }, label = { Text("Name") }, singleLine = true)
                    OutlinedButton(onClick = { color = (color + 1) % AvatarColors.size }) {
                        Box(Modifier.size(24.dp).background(AvatarColors[color % AvatarColors.size]))
                        Spacer(Modifier.width(10.dp))
                        Text("Change colour")
                    }
                    if (exists && target.id != MAIN_PROFILE) TextButton(onClick = {
                        CineVaultApplication.instance.libraryStore.deleteProfileData(target.id)
                        if (store.activeId == target.id) {
                            store.activeId = MAIN_PROFILE
                            CineVaultApplication.instance.libraryStore.switchProfile(MAIN_PROFILE)
                        }
                        commit(profiles.filterNot { it.id == target.id })
                    }) { Text("Delete profile and its history") }
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    val saved = target.copy(name = name.trim(), color = color)
                    commit(if (exists) profiles.map { if (it.id == saved.id) saved else it } else profiles + saved)
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } }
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
