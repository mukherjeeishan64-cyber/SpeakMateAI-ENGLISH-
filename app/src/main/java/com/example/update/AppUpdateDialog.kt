package com.example.update

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ui.theme.ClayButton
import com.example.ui.theme.ClayCard
import com.example.ui.theme.ClayPillBadge
import com.example.ui.theme.Coral500
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Rose500
import com.example.ui.theme.Sapphire800
import com.example.ui.theme.Teal500
import java.util.Locale

/**
 * Premium Material 3 / SpeakMate Clay dialog for automatic app updates.
 * Supports optional and mandatory (blocking) updates, live DownloadManager
 * progress, package verification status, unknown-app-sources permission flow,
 * and friendly localized error feedback.
 */
@Composable
fun AppUpdateDialog(
    state: UpdateUiState,
    onUpdateNow: () -> Unit,
    onLater: () -> Unit,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    onInstallNow: () -> Unit
) {
    if (state is UpdateUiState.Hidden) return

    val isMandatory = when (state) {
        is UpdateUiState.UpdateAvailable -> state.isMandatory
        is UpdateUiState.Downloading -> state.isMandatory
        is UpdateUiState.Verifying -> state.isMandatory
        is UpdateUiState.PermissionRequired -> state.isMandatory
        is UpdateUiState.ReadyToInstall -> state.isMandatory
        is UpdateUiState.Error -> state.isMandatory
        UpdateUiState.Hidden -> false
    }

    val context = LocalContext.current
    val appIconBitmap = remember(context.packageName) {
        try {
            val drawable = context.packageManager.getApplicationIcon(context.packageName)
            drawable.toSafeImageBitmap(sizePx = 128)
        } catch (_: Exception) {
            null
        }
    }

    Dialog(
        onDismissRequest = {
            if (!isMandatory) {
                onLater()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = !isMandatory,
            dismissOnClickOutside = !isMandatory,
            usePlatformDefaultWidth = false
        )
    ) {
        ClayCard(
            cornerRadius = 30.dp,
            shadowElevation = 18.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .testTag("app_update_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // App Icon Header
                UpdateHeaderIcon(
                    appIconBitmap = appIconBitmap,
                    state = state,
                    isMandatory = isMandatory
                )

                when (state) {
                    is UpdateUiState.UpdateAvailable -> {
                        if (state.isMandatory) {
                            ClayPillBadge(
                                text = stringResource(R.string.update_badge_required),
                                accentColor = Rose500,
                                icon = Icons.Default.Lock
                            )
                        }
                        Text(
                            text = if (state.isMandatory) {
                                stringResource(R.string.update_dialog_title_mandatory)
                            } else {
                                stringResource(R.string.update_dialog_title)
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("app_update_title")
                        )
                        Text(
                            text = if (state.isMandatory) {
                                stringResource(R.string.update_dialog_subtitle_mandatory)
                            } else {
                                stringResource(R.string.update_dialog_subtitle)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        VersionComparisonRow(
                            currentVersion = state.currentVersionName,
                            latestVersion = state.config.versionName
                        )

                        if (state.config.releaseNotes.isNotEmpty()) {
                            ReleaseNotesCard(notes = state.config.releaseNotes)
                        }

                        Spacer(Modifier.height(2.dp))
                        ClayButton(
                            text = stringResource(R.string.update_action_now),
                            containerColor = if (state.isMandatory) Coral500 else Teal500,
                            contentColor = Color.White,
                            height = 50.dp,
                            onClick = onUpdateNow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("update_now_button")
                        )
                        if (!state.isMandatory) {
                            OutlinedButton(
                                onClick = onLater,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("update_later_button")
                            ) {
                                Text(stringResource(R.string.update_action_later))
                            }
                        }
                    }

                    is UpdateUiState.Downloading -> {
                        Text(
                            text = stringResource(R.string.update_downloading_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        VersionComparisonRow(
                            currentVersion = state.currentVersionName,
                            latestVersion = state.config.versionName
                        )
                        val progressFraction = (state.progressPercent / 100f).coerceIn(0f, 1f)
                        if (state.totalBytes > 0L) {
                            LinearProgressIndicator(
                                progress = { progressFraction },
                                color = Teal500,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .testTag("update_progress_bar")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.update_downloading_progress, state.progressPercent),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Teal500
                                )
                                Text(
                                    text = stringResource(
                                        R.string.update_downloading_bytes,
                                        formatBytesMb(state.bytesDownloaded),
                                        formatBytesMb(state.totalBytes)
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LinearProgressIndicator(
                                color = Teal500,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .testTag("update_progress_bar")
                            )
                        }
                        if (!state.isMandatory) {
                            OutlinedButton(
                                onClick = onLater,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("update_later_button")
                            ) {
                                Text(stringResource(R.string.update_action_later))
                            }
                        }
                    }

                    is UpdateUiState.Verifying -> {
                        CircularProgressIndicator(
                            color = Teal500,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = stringResource(R.string.update_verifying_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.update_verifying_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }

                    is UpdateUiState.PermissionRequired -> {
                        Text(
                            text = stringResource(R.string.update_permission_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.update_permission_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        ClayButton(
                            text = stringResource(R.string.update_action_allow_install),
                            containerColor = Sapphire800,
                            contentColor = Color.White,
                            height = 50.dp,
                            onClick = onOpenSettings,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("update_allow_install_button")
                        )
                        if (!state.isMandatory) {
                            OutlinedButton(
                                onClick = onLater,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            ) {
                                Text(stringResource(R.string.update_action_later))
                            }
                        }
                    }

                    is UpdateUiState.ReadyToInstall -> {
                        Text(
                            text = stringResource(R.string.update_ready_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.update_ready_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        ClayButton(
                            text = stringResource(R.string.update_action_install),
                            containerColor = Emerald500,
                            contentColor = Color.White,
                            height = 50.dp,
                            onClick = onInstallNow,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("update_install_now_button")
                        )
                        if (!state.isMandatory) {
                            OutlinedButton(
                                onClick = onLater,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                            ) {
                                Text(stringResource(R.string.update_action_later))
                            }
                        }
                    }

                    is UpdateUiState.Error -> {
                        val isUpToDate = state.errorKind == UpdateErrorKind.NO_UPDATE_AVAILABLE
                        Text(
                            text = if (isUpToDate) {
                                stringResource(R.string.update_up_to_date_title)
                            } else {
                                stringResource(R.string.update_error_title)
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = when (state.errorKind) {
                                UpdateErrorKind.NO_UPDATE_AVAILABLE ->
                                    stringResource(R.string.update_up_to_date_desc, state.currentVersionName)
                                UpdateErrorKind.DOWNLOAD_FAILED ->
                                    stringResource(R.string.update_error_download)
                                UpdateErrorKind.INVALID_APK ->
                                    stringResource(R.string.update_error_invalid_apk)
                                UpdateErrorKind.PACKAGE_MISMATCH ->
                                    stringResource(R.string.update_error_package_mismatch)
                                UpdateErrorKind.SIGNATURE_MISMATCH ->
                                    stringResource(R.string.update_error_signature_mismatch)
                                UpdateErrorKind.CHECKSUM_MISMATCH ->
                                    stringResource(R.string.update_error_checksum_mismatch)
                                UpdateErrorKind.UNTRUSTED_URL ->
                                    stringResource(R.string.update_error_untrusted_url)
                                UpdateErrorKind.INSTALLER_FAILED ->
                                    stringResource(R.string.update_error_installer)
                                UpdateErrorKind.NETWORK_ERROR ->
                                    stringResource(R.string.update_error_network)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (!isUpToDate && state.config != null) {
                            ClayButton(
                                text = stringResource(R.string.update_action_retry),
                                icon = Icons.Default.Refresh,
                                containerColor = Teal500,
                                contentColor = Color.White,
                                height = 50.dp,
                                onClick = onRetry,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("update_retry_button")
                            )
                        }
                        if (!state.isMandatory) {
                            OutlinedButton(
                                onClick = onLater,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("update_close_button")
                            ) {
                                Text(stringResource(R.string.update_action_close))
                            }
                        }
                    }

                    UpdateUiState.Hidden -> Unit
                }
            }
        }
    }
}

@Composable
private fun UpdateHeaderIcon(
    appIconBitmap: ImageBitmap?,
    state: UpdateUiState,
    isMandatory: Boolean
) {
    val badgeColor = when (state) {
        is UpdateUiState.Error -> if (state.errorKind == UpdateErrorKind.NO_UPDATE_AVAILABLE) Emerald500 else Rose500
        is UpdateUiState.ReadyToInstall -> Emerald500
        else -> if (isMandatory) Coral500 else Teal500
    }

    Box(contentAlignment = Alignment.BottomEnd) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (appIconBitmap != null) {
                Image(
                    bitmap = appIconBitmap,
                    contentDescription = stringResource(R.string.update_icon_cd),
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.update_icon_cd),
                    tint = badgeColor,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(badgeColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = when (state) {
                    is UpdateUiState.ReadyToInstall -> Icons.Default.CheckCircle
                    is UpdateUiState.Error -> if (state.errorKind == UpdateErrorKind.NO_UPDATE_AVAILABLE) {
                        Icons.Default.CheckCircle
                    } else {
                        Icons.Default.Warning
                    }
                    else -> if (isMandatory) Icons.Default.Lock else Icons.Default.Refresh
                },
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun VersionComparisonRow(
    currentVersion: String,
    latestVersion: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(horizontalAlignment = Alignment.Start) {
            Text(
                text = stringResource(R.string.update_current_version),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "v$currentVersion",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = "→",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold,
            color = Teal500
        )
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = stringResource(R.string.update_latest_version),
                style = MaterialTheme.typography.labelSmall,
                color = Teal500
            )
            Text(
                text = "v$latestVersion",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = Teal500
            )
        }
    }
}

@Composable
private fun ReleaseNotesCard(notes: List<String>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = stringResource(R.string.update_whats_new),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 150.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            notes.forEach { note ->
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = Emerald500,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(16.dp)
                    )
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

private fun Drawable.toSafeImageBitmap(sizePx: Int): ImageBitmap? {
    return try {
        if (this is BitmapDrawable && bitmap != null && !bitmap.isRecycled) {
            return bitmap.asImageBitmap()
        }
        val w = intrinsicWidth.takeIf { it > 0 } ?: sizePx
        val h = intrinsicHeight.takeIf { it > 0 } ?: sizePx
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        setBounds(0, 0, canvas.width, canvas.height)
        draw(canvas)
        bmp.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}

private fun formatBytesMb(bytes: Long): String {
    val mb = bytes.coerceAtLeast(0L) / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}
