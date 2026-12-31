package com.example.ui.modals

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ChannelWithCount
import com.example.data.DEFAULT_TAGS
import com.example.data.ParsedYouTubeLink
import com.example.data.YouTubeContentType
import com.example.data.YouTubeParseResult
import com.example.data.YouTubeParser
import kotlinx.coroutines.launch

@Composable
fun AddLinkModal(
    initialUrl: String = "",
    channels: List<ChannelWithCount>,
    availableTags: List<String> = DEFAULT_TAGS,
    isSyncing: Boolean = false,
    onSaveVideo: (
        parsed: ParsedYouTubeLink,
        title: String,
        note: String,
        channelName: String,
        tag: String,
        isHiddenInVault: Boolean,
    ) -> Unit,
    onImportChannel: (parsed: ParsedYouTubeLink, customName: String, tag: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var rawUrl by remember { mutableStateOf(initialUrl) }
    var title by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var channelName by remember { mutableStateOf("") }
    var selectedTag by remember { mutableStateOf(availableTags.firstOrNull() ?: "Belajar") }
    var saveToVault by remember { mutableStateOf(false) }
    var isFetchingMeta by remember { mutableStateOf(false) }
    var metaMessage by remember { mutableStateOf<String?>(null) }

    val parseResult = remember(rawUrl) {
        if (rawUrl.isBlank()) null else YouTubeParser.parse(rawUrl)
    }
    val parsedLink = (parseResult as? YouTubeParseResult.Success)?.link
    val isChannelLink = parsedLink?.type == YouTubeContentType.CHANNEL

    fun fetchMetadata(targetUrl: String) {
        val parsed = (YouTubeParser.parse(targetUrl) as? YouTubeParseResult.Success)?.link ?: return
        if (parsed.type == YouTubeContentType.CHANNEL) return
        scope.launch {
            isFetchingMeta = true
            metaMessage = null
            val meta = YouTubeParser.fetchMetadata(parsed)
            if (meta != null) {
                if (!meta.title.isNullOrBlank()) title = meta.title
                if (!meta.authorName.isNullOrBlank() && channelName.isBlank()) {
                    channelName = meta.authorName
                }
                metaMessage = "Info video berhasil diambil otomatis"
            } else {
                metaMessage = "Gagal mengambil judul otomatis. Anda dapat mengisi manual."
            }
            isFetchingMeta = false
        }
    }

    LaunchedEffect(initialUrl) {
        if (initialUrl.isNotBlank()) {
            fetchMetadata(initialUrl)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .imePadding(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 4.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 680.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = if (isChannelLink) "Hubungkan Channel" else "Tambah Tautan YouTube",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Video, Shorts, Playlist, atau URL Channel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Tutup",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                OutlinedTextField(
                    value = rawUrl,
                    onValueChange = {
                        rawUrl = it
                        metaMessage = null
                    },
                    label = { Text("Link YouTube") },
                    placeholder = { Text("https://youtu.be/... atau /@channel") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val pasted = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                                if (pasted.isNotBlank()) {
                                    val extracted = YouTubeParser.extractUrlFromText(pasted)
                                    rawUrl = extracted
                                    fetchMetadata(extracted)
                                }
                            },
                            modifier = Modifier.testTag("add_link_paste_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentPaste,
                                contentDescription = "Tempel dari clipboard",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_link_url_input"),
                )

                if (parseResult is YouTubeParseResult.Error) {
                    Text(
                        text = parseResult.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else if (parsedLink != null && !isChannelLink) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = metaMessage ?: "Tipe: ${parsedLink.type.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = { fetchMetadata(rawUrl) },
                            enabled = !isFetchingMeta,
                            modifier = Modifier.testTag("fetch_metadata_button"),
                        ) {
                            if (isFetchingMeta) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ambil Info")
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(if (isChannelLink) "Nama Channel (Opsional)" else "Judul Video") },
                    placeholder = {
                        Text(if (isChannelLink) "Biarkan kosong untuk otomatis" else "Judul tampilan di YukTube")
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_link_title_input"),
                )

                if (!isChannelLink) {
                    OutlinedTextField(
                        value = channelName,
                        onValueChange = { channelName = it },
                        label = { Text("Channel / Sumber") },
                        placeholder = { Text("Misal: Edukasi, Gadget, dll.") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (channels.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            channels.take(8).forEach { c ->
                                FilterChip(
                                    selected = channelName.equals(c.channel.name, ignoreCase = true),
                                    onClick = { channelName = c.channel.name },
                                    label = { Text(c.channel.name, maxLines = 1) },
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "Kategori",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    availableTags.forEach { tag ->
                        FilterChip(
                            selected = selectedTag.equals(tag, ignoreCase = true),
                            onClick = { selectedTag = tag },
                            label = { Text(tag, maxLines = 1) },
                        )
                    }
                }

                if (!isChannelLink) {
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Catatan Pribadi (Opsional)") },
                        placeholder = { Text("Kenapa video ini ingin Anda simpan?") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (saveToVault) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        border = BorderStroke(
                            1.dp,
                            if (saveToVault) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = null,
                                    tint = if (saveToVault) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column {
                                    Text(
                                        text = "Simpan ke Ruang Rahasia",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Disembunyikan dari Beranda & terkunci PIN",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Switch(
                                checked = saveToVault,
                                onCheckedChange = { saveToVault = it },
                                modifier = Modifier.testTag("save_to_vault_switch"),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Batal")
                    }
                    Button(
                        onClick = {
                            val link = parsedLink ?: return@Button
                            if (isChannelLink) {
                                onImportChannel(link, title, selectedTag)
                            } else {
                                onSaveVideo(link, title, note, channelName, selectedTag, saveToVault)
                            }
                        },
                        enabled = parsedLink != null && !isSyncing,
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag("add_link_save_button"),
                    ) {
                        if (isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Text(if (isChannelLink) "Hubungkan & Tarik" else "Simpan")
                        }
                    }
                }
            }
        }
    }
}
