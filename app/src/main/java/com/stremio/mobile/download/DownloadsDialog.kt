package com.stremio.mobile.download

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.io.File

/**
 * Ana menudeki "Downloads" sekmesinin icerigi.
 * Ustte devam eden indirmeler (canli yuzde), altta bitmis dosyalar.
 */
@Composable
fun DownloadsSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var files by remember { mutableStateOf(StreamDownloader.list(context)) }

    // Liste kendi kendine tazelensin
    LaunchedEffect(Unit) {
        while (true) {
            delay(2000)
            files = StreamDownloader.list(context)
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "İndirilenler",
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 8.dp, top = 4.dp)
        )

        StreamDownloader.active.forEach { item ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
            ) {
                Text(
                    text = item.name,
                    color = Color.White,
                    fontSize = 14.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.status + "  ·  " + StreamDownloader.progressText(item),
                        color = Color(0xFF9D92AD),
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    if (item.finished) {
                        TextButton(onClick = {
                            StreamDownloader.forget(item)
                            files = StreamDownloader.list(context)
                        }) {
                            Text("Tamam", color = Color(0xFF9B87FF), fontSize = 13.sp)
                        }
                    } else {
                        TextButton(onClick = { StreamDownloader.cancel(item) }) {
                            Text("İptal", color = Color(0xFFFF7B7B), fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        if (files.isEmpty() && StreamDownloader.active.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 40.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Henüz indirilen bir şey yok.\nBir bölüm oynatıp İndir'e bas.",
                    color = Color(0xFF9D92AD),
                    fontSize = 14.sp
                )
            }
        }

        files.forEach { file: File ->
            DownloadRow(
                file = file,
                onOpen = { StreamDownloader.open(context, file) },
                onDelete = {
                    StreamDownloader.delete(file)
                    files = StreamDownloader.list(context)
                }
            )
        }
    }
}

@Composable
private fun DownloadRow(
    file: File,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0x14FFFFFF))
            .clickable(onClick = onOpen)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.name,
                color = Color.White,
                fontSize = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = StreamDownloader.readableSize(file.length()),
                color = Color(0xFF9D92AD),
                fontSize = 12.sp
            )
        }
        TextButton(onClick = onDelete) {
            Text("Sil", color = Color(0xFFFF7B7B), fontSize = 13.sp)
        }
    }
}
