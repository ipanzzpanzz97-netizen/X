package com.example.ui.screens.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.local.GeneratedImageEntity
import com.example.ui.i18n.NovaStrings
import com.example.ui.theme.LocalNovaColors
import java.io.File

@Composable
fun GalleryScreen(
  viewModel: GalleryViewModel,
  strings: NovaStrings,
  onOpenStudio: () -> Unit,
  onEditInStudio: (GeneratedImageEntity) -> Unit,
  modifier: Modifier = Modifier,
) {
  val images by viewModel.images.collectAsStateWithLifecycle()
  val activeFilter by viewModel.filter.collectAsStateWithLifecycle()
  val exportMsg by viewModel.exportMessage.collectAsStateWithLifecycle()
  val novaColors = LocalNovaColors.current

  var selectedImage by remember { mutableStateOf<GeneratedImageEntity?>(null) }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(MaterialTheme.colorScheme.background),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier = Modifier
        .widthIn(max = 900.dp)
        .fillMaxSize()
        .padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
      Text(
        text = strings.galleryTitle,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onBackground,
      )
      Spacer(modifier = Modifier.height(10.dp))

      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val filters = listOf(
          GalleryFilter.ALL to strings.galleryAll,
          GalleryFilter.GENERATED to strings.galleryGenerated,
          GalleryFilter.EDITED to strings.galleryEdited,
        )
        filters.forEach { (f, label) ->
          val active = activeFilter == f
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(8.dp))
              .background(if (active) novaColors.accentMuted else novaColors.surfaceElevated)
              .border(
                1.dp,
                if (active) MaterialTheme.colorScheme.primary else novaColors.border,
                RoundedCornerShape(8.dp),
              )
              .clickable { viewModel.setFilter(f) }
              .padding(horizontal = 12.dp, vertical = 7.dp),
          ) {
            Text(
              text = label,
              style = MaterialTheme.typography.labelMedium,
              color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      if (images.isEmpty()) {
        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.Center,
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(24.dp),
          ) {
            Icon(
              imageVector = Icons.Outlined.PhotoLibrary,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(40.dp),
            )
            Text(
              text = strings.galleryEmptyTitle,
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
              text = strings.galleryEmptyBody,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
              onClick = onOpenStudio,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.testTag("gallery_open_studio_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
              )
              Spacer(modifier = Modifier.size(6.dp))
              Text(strings.openStudio)
            }
          }
        }
      } else {
        LazyVerticalGrid(
          columns = GridCells.Adaptive(minSize = 156.dp),
          contentPadding = PaddingValues(bottom = 16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(images, key = { it.id }) { item ->
            Column(
              modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, novaColors.border, RoundedCornerShape(12.dp))
                .clickable { selectedImage = item },
            ) {
              AsyncImage(
                model = File(item.outputImagePath),
                contentDescription = item.prompt,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                  .fillMaxWidth()
                  .aspectRatio(1f),
              )
              Column(modifier = Modifier.padding(10.dp)) {
                Text(
                  text = item.prompt,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurface,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = "${item.aspectRatio} • ${item.modelId}",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                )
              }
            }
          }
        }
      }
    }
  }

  selectedImage?.let { item ->
    AlertDialog(
      onDismissRequest = {
        selectedImage = null
        viewModel.clearExportMessage()
      },
      title = {
        Text(
          text = item.modelId,
          style = MaterialTheme.typography.titleMedium,
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          AsyncImage(
            model = File(item.outputImagePath),
            contentDescription = item.prompt,
            contentScale = ContentScale.Fit,
            modifier = Modifier
              .fillMaxWidth()
              .height(220.dp)
              .clip(RoundedCornerShape(10.dp)),
          )
          Text(
            text = item.prompt,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          if (exportMsg != null) {
            Text(
              text = exportMsg!!,
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = {
                selectedImage = null
                onEditInStudio(item)
              },
              modifier = Modifier.weight(1f),
            ) {
              Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.size(4.dp))
              Text(strings.galleryEditInStudio, maxLines = 1)
            }
            OutlinedButton(
              onClick = { viewModel.exportImage(item, strings.studioDownloaded) },
              modifier = Modifier.weight(1f),
            ) {
              Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.size(4.dp))
              Text(strings.studioDownload, maxLines = 1)
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = {
          viewModel.deleteImage(item.id)
          selectedImage = null
        }) {
          Icon(
            Icons.Outlined.DeleteOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(16.dp),
          )
          Spacer(modifier = Modifier.size(4.dp))
          Text(strings.delete, color = MaterialTheme.colorScheme.error)
        }
      },
      dismissButton = {
        TextButton(onClick = { selectedImage = null }) {
          Text(strings.cancel)
        }
      },
    )
  }
}
