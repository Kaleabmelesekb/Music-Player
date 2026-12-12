package dev.sonara.player.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.sonara.player.MusicViewModel
import dev.sonara.player.VideoActivity
import dev.sonara.player.data.NetBrowse
import dev.sonara.player.data.NetEntry
import dev.sonara.player.data.NetSource
import dev.sonara.player.data.NetStore
import dev.sonara.player.data.NetType
import dev.sonara.player.player.PlayerHub
import kotlinx.coroutines.launch

/** Servers on the network: add one, browse its folders, tap a video to play it. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun NetworkScreen(vm: MusicViewModel, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val sources = remember { mutableStateListOf<NetSource>().also { it.addAll(NetStore.load(PlayerHub.store)) } }
    var open by remember { mutableStateOf<NetSource?>(null) }
    val trail = remember { mutableStateListOf<String>() }
    var entries by remember { mutableStateOf<List<NetEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<List<NetSource>?>(null) }
    var removing by remember { mutableStateOf<NetSource?>(null) }

    fun persist() = NetStore.save(PlayerHub.store, sources.toList())

    fun load(src: NetSource, path: String) {
        loading = true
        error = null
        scope.launch {
            try {
                entries = NetBrowse.list(src, path)
            } catch (e: Throwable) {
                entries = emptyList()
                error = e.message?.takeIf { it.isNotBlank() } ?: "Could not open that folder"
            }
            loading = false
        }
    }

    fun openSource(src: NetSource) {
        open = src
        trail.clear()
        val start = NetBrowse.startPath(src)
        trail.add(start)
        load(src, start)
    }

    fun up() {
        val src = open ?: return
        if (trail.size > 1) {
            trail.removeAt(trail.lastIndex)
            load(src, trail.last())
        } else {
            open = null
            entries = emptyList()
            error = null
        }
    }

    BackHandler(enabled = open != null) { up() }

    Column(modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 8.dp, top = 8.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (open != null) up() else vm.back() }) { Icon(Icons.Rounded.ArrowBack, "Back") }
            Column(Modifier.weight(1f)) {
                Text(open?.name ?: "Network", style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (open != null && trail.isNotEmpty()) {
                    val where = trail.last().let { if (open?.type == NetType.DLNA) "" else it.substringAfter("://").trimEnd('/') }
                    if (where.isNotBlank()) Text(where, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (open == null) {
                IconButton(onClick = {
                    scanning = true
                    scope.launch { found = NetBrowse.discover(ctx); scanning = false }
                }) { Icon(Icons.Rounded.Search, "Find media servers") }
                IconButton(onClick = { adding = true }) { Icon(Icons.Rounded.Add, "Add a server") }
            }
        }

        if (open == null) {
            if (scanning) Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Text("Looking for media servers…", Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium)
            }
            if (sources.isEmpty() && !scanning) {
                Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center) {
                    Text("No servers yet", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Add a Windows share, FTP, SFTP or WebDAV server, or tap the magnifier to find media servers (DLNA) on your Wi-Fi.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(sources, key = { it.id }) { s ->
                    Row(
                        Modifier.fillMaxWidth().combinedClickable(onClick = { openSource(s) }, onLongClick = { removing = s }).padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Cloud, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
                        Column(Modifier.padding(start = 16.dp).weight(1f)) {
                            Text(s.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${s.type.label} · ${s.subtitle}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { removing = s }) { Icon(Icons.Rounded.Delete, "Remove", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
                item { Spacer(Modifier.height(96.dp)) }
            }
        } else {
            val src = open!!
            when {
                loading -> Row(Modifier.fillMaxWidth().padding(32.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() }
                error != null -> Column(Modifier.padding(24.dp)) {
                    Text("Couldn't open this", style = MaterialTheme.typography.titleMedium)
                    Text(error.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                    TextButton(onClick = { load(src, trail.last()) }) { Text("Try again") }
                }
                entries.isEmpty() -> Text("No videos or folders here.", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(entries, key = { it.url + it.path + it.name }) { e ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                if (e.dir) {
                                    trail.add(e.path)
                                    load(src, e.path)
                                } else {
                                    VideoActivity.startUrl(ctx, e.url)
                                }
                            }.padding(horizontal = 20.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                if (e.dir) Icons.Rounded.Folder else Icons.Rounded.Movie, null,
                                tint = if (e.dir) androidx.compose.ui.graphics.Color(0xFFFFC107) else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(26.dp),
                            )
                            Column(Modifier.padding(start = 16.dp).weight(1f)) {
                                Text(e.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (!e.dir && e.size > 0) Text(fmtSize(e.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    item { Spacer(Modifier.height(96.dp)) }
                }
            }
        }
    }

    if (adding) AddServerDialog(onDismiss = { adding = false }) { s ->
        sources.add(s)
        persist()
        adding = false
    }
    found?.let { list ->
        AlertDialog(
            onDismissRequest = { found = null },
            title = { Text(if (list.isEmpty()) "No servers found" else "Media servers") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (list.isEmpty()) Text("Nothing answered on this Wi-Fi. Check that the server is on and that DLNA sharing is enabled.")
                    list.forEach { s ->
                        val added = sources.any { it.host == s.host }
                        Row(Modifier.fillMaxWidth().clickable(enabled = !added) { sources.add(s); persist() }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(s.name, style = MaterialTheme.typography.titleSmall)
                                Text(s.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(if (added) "Added" else "Add", color = MaterialTheme.colorScheme.primary)
                        }
                        HorizontalDivider()
                    }
                }
            },
            confirmButton = { TextButton(onClick = { found = null }) { Text("Done") } },
        )
    }
    removing?.let { s ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove ${s.name}?") },
            text = { Text("The saved address and login are deleted from this phone. Nothing on the server changes.") },
            confirmButton = { TextButton(onClick = { sources.remove(s); persist(); removing = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun AddServerDialog(onDismiss: () -> Unit, onSave: (NetSource) -> Unit) {
    var type by remember { mutableStateOf(NetType.SMB) }
    var name by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var root by remember { mutableStateOf("") }
    val web = type == NetType.WEBDAV
    val ok = host.isNotBlank() && (!web || host.startsWith("http://") || host.startsWith("https://"))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a server") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(NetType.SMB, NetType.FTP, NetType.SFTP, NetType.WEBDAV).forEach { t ->
                        FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label.substringBefore(" (").let { if (t == NetType.SMB) "SMB" else it }, maxLines = 1, softWrap = false) })
                    }
                }
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Name (optional)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    host, { host = it.trim() }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    label = { Text(if (web) "Address, e.g. https://nas:5006/dav" else "Host or IP, e.g. 192.168.1.20") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                if (!web) {
                    OutlinedTextField(
                        port, { port = it.filter(Char::isDigit).take(5) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        label = { Text("Port (default ${type.defaultPort})") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    OutlinedTextField(root, { root = it }, singleLine = true, label = { Text(if (type == NetType.SMB) "Share, e.g. Movies (optional)" else "Start folder (optional)") }, modifier = Modifier.fillMaxWidth())
                }
                OutlinedTextField(user, { user = it }, singleLine = true, label = { Text("User (blank for guest)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    pass, { pass = it }, singleLine = true, label = { Text("Password") }, modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                Text("The login is kept on this phone only.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(enabled = ok, onClick = {
                val label = name.ifBlank { host.substringAfter("://").substringBefore('/') }
                onSave(NetSource("src-" + System.currentTimeMillis(), label, type, host, port.toIntOrNull() ?: 0, user, pass, root))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
