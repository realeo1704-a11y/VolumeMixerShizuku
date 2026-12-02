package io.github.realeo1704.volumemixershizuku.ui

import android.media.AudioDeviceInfo
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.realeo1704.volumemixershizuku.BuildConfig
import io.github.realeo1704.volumemixershizuku.R
import io.github.realeo1704.volumemixershizuku.data.model.AudioOutputInfo
import io.github.realeo1704.volumemixershizuku.data.model.RouteStatusInfo
import io.github.realeo1704.volumemixershizuku.shizuku.ShizukuStatus
import io.github.realeo1704.volumemixershizuku.ui.theme.PlayingGreenDark
import io.github.realeo1704.volumemixershizuku.ui.theme.PlayingGreenLight
import kotlin.math.roundToInt

@Composable
fun VolumeMixerApp(viewModel: MainViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    VolumeMixerScreen(
        state = state,
        onRefresh = viewModel::refresh,
        onRequestPermission = viewModel::requestPermission,
        onOpenShizuku = viewModel::openShizuku,
        onOpenDownload = viewModel::openDownloadPage,
        onOpenGuide = viewModel::openSetupGuide,
        onVolumeChanged = viewModel::onVolumeChanged,
        onToggleMute = viewModel::toggleMute,
        onDismissError = viewModel::dismissError,
        onRouteChosen = viewModel::applyRoute,
        onClearRoute = viewModel::clearRoute,
        onRestartRoute = viewModel::restartRoute,
        onSetSimultaneousPlayback = viewModel::setSimultaneousPlayback,
        onDismissSimultaneousMessage = viewModel::dismissSimultaneousMessage,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VolumeMixerScreen(
    state: MainUiState,
    onRefresh: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenShizuku: () -> Unit,
    onOpenDownload: () -> Unit,
    onOpenGuide: () -> Unit,
    onVolumeChanged: (Int, Float) -> Unit,
    onToggleMute: (Int) -> Unit,
    onDismissError: () -> Unit,
    onRouteChosen: (Int, AudioOutputInfo) -> Unit,
    onClearRoute: (Int) -> Unit,
    onRestartRoute: (Int) -> Unit,
    onSetSimultaneousPlayback: (Boolean) -> Unit,
    onDismissSimultaneousMessage: () -> Unit,
) {
    var showRoutingSheet by rememberSaveable { mutableStateOf(false) }
    var showAboutDialog by rememberSaveable { mutableStateOf(false) }
    var routeTargetUid by rememberSaveable { mutableStateOf<Int?>(null) }
    val darkTheme = isSystemInDarkTheme()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val sourceUrl = stringResource(R.string.source_url)

    val topGlow =
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (darkTheme) 0.38f else 0.6f)
    val background =
        Brush.verticalGradient(
            colors =
                listOf(
                    topGlow,
                    MaterialTheme.colorScheme.surface,
                    MaterialTheme.colorScheme.surface,
                ),
            startY = 0f,
            endY = 1400f,
        )

    Box(
        modifier = Modifier.fillMaxSize().background(background),
    ) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentPadding =
                    PaddingValues(
                        start = 20.dp,
                        top = 18.dp,
                        end = 20.dp,
                        bottom = 36.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "hero") {
                    Column {
                        HeroHeader(onAbout = { showAboutDialog = true })
                        Spacer(Modifier.height(14.dp))
                        StatusPill(state.connection)
                    }
                }

                when (val connection = state.connection) {
                    ShizukuStatus.Checking ->
                        item(key = "checking") {
                            OnboardingCard(
                                icon = Icons.Rounded.Tune,
                                title = stringResource(R.string.checking_title),
                                body = stringResource(R.string.checking_body),
                                loading = true,
                            )
                        }

                    ShizukuStatus.Connecting ->
                        item(key = "connecting") {
                            OnboardingCard(
                                icon = Icons.Rounded.Tune,
                                title = stringResource(R.string.connecting_title),
                                body = stringResource(R.string.connecting_body),
                                loading = true,
                            )
                        }

                    ShizukuStatus.NotInstalled ->
                        item(key = "not-installed") {
                            OnboardingCard(
                                icon = Icons.Rounded.Download,
                                title = stringResource(R.string.not_installed_title),
                                body = stringResource(R.string.not_installed_body),
                                primaryLabel = stringResource(R.string.action_download_shizuku),
                                onPrimary = onOpenDownload,
                                secondaryLabel = stringResource(R.string.action_open_guide),
                                onSecondary = onOpenGuide,
                            )
                        }

                    ShizukuStatus.NotRunning ->
                        item(key = "not-running") {
                            OnboardingCard(
                                icon = Icons.Rounded.PlayArrow,
                                title = stringResource(R.string.not_running_title),
                                body = stringResource(R.string.not_running_body),
                                primaryLabel = stringResource(R.string.action_open_shizuku),
                                onPrimary = onOpenShizuku,
                                secondaryLabel = stringResource(R.string.action_i_started_it),
                                onSecondary = onRefresh,
                            )
                        }

                    is ShizukuStatus.PermissionRequired ->
                        item(key = "permission") {
                            OnboardingCard(
                                icon = Icons.Rounded.Lock,
                                title = stringResource(R.string.permission_title),
                                body =
                                    stringResource(R.string.permission_body) +
                                        if (connection.wasDenied) {
                                            "\n\n" + stringResource(R.string.permission_denied)
                                        } else {
                                            ""
                                        },
                                primaryLabel = stringResource(R.string.action_grant_access),
                                onPrimary = onRequestPermission,
                            )
                        }

                    is ShizukuStatus.Error ->
                        item(key = "error") {
                            OnboardingCard(
                                icon = Icons.Rounded.ErrorOutline,
                                title = stringResource(R.string.error_title),
                                body =
                                    connection.message.ifBlank {
                                        stringResource(R.string.error_service)
                                    },
                                tint = MaterialTheme.colorScheme.error,
                                primaryLabel = stringResource(R.string.action_retry),
                                onPrimary = onRefresh,
                            )
                        }

                    is ShizukuStatus.Connected -> Unit
                }

                state.errorMessage?.let { message ->
                    item(key = "sync-error") {
                        ErrorBanner(message = message, onDismiss = onDismissError)
                    }
                }

                if (state.connection is ShizukuStatus.Connected) {
                    item(key = "section-header") {
                        SectionHeader(
                            count = state.apps.size,
                            refreshing = state.isRefreshing,
                            onRefresh = onRefresh,
                        )
                    }

                    item(key = "simultaneous") {
                        SimultaneousPlaybackCard(
                            enabled = state.simultaneousPlayback,
                            busy = state.simultaneousBusy,
                            message = state.simultaneousPlaybackMessage,
                            onToggle = onSetSimultaneousPlayback,
                            onDismissMessage = onDismissSimultaneousMessage,
                        )
                    }

                    if (state.isInitialLoading && !state.hasLoadedSessions) {
                        item(key = "loading") { LoadingCard() }
                    } else if (state.apps.isEmpty() && state.hasLoadedSessions) {
                        item(key = "empty") { EmptyState() }
                    } else {
                        items(
                            items = state.apps,
                            key = { app -> app.uid },
                        ) { app ->
                            AppAudioCard(
                                app = app,
                                onVolumeChanged = { value -> onVolumeChanged(app.uid, value) },
                                onToggleMute = { onToggleMute(app.uid) },
                                onChooseOutput = { routeTargetUid = app.uid },
                                onClearRoute = { onClearRoute(app.uid) },
                                onRestart = { onRestartRoute(app.uid) },
                            )
                        }
                    }
                }

                item(key = "footer") { FooterCard(onShowRouting = { showRoutingSheet = true }) }
            }
        }

        val pickerApp = state.apps.firstOrNull { it.uid == routeTargetUid }
        if (pickerApp != null) {
            RoutePickerContent(
                app = pickerApp,
                outputs = state.outputs,
                busy = state.routingBusyUid == pickerApp.uid,
                onPick = { output ->
                    routeTargetUid = null
                    if (output == null) {
                        onClearRoute(pickerApp.uid)
                    } else {
                        onRouteChosen(pickerApp.uid, output)
                    }
                },
                onBack = { routeTargetUid = null },
            )
        }
    }

    if (showRoutingSheet) {
        RoutingSheet(
            outputs = state.outputs,
            onDismiss = { showRoutingSheet = false },
        )
    }

    if (showAboutDialog) {
        AboutDialog(
            version = BuildConfig.VERSION_NAME,
            diagnostics = state.diagnostics,
            onDismiss = { showAboutDialog = false },
            onCopyDiagnostics = {
                clipboard.setText(AnnotatedString(state.diagnostics))
                Toast.makeText(
                        context,
                        context.getString(R.string.about_copied),
                        Toast.LENGTH_SHORT,
                    )
                    .show()
            },
            onOpenSource = { runCatching { uriHandler.openUri(sourceUrl) } },
        )
    }
}

@Composable
private fun HeroHeader(onAbout: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier =
                Modifier.size(58.dp)
                    .shadow(10.dp, RoundedCornerShape(18.dp))
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.fillMaxSize().padding(5.dp),
                contentScale = ContentScale.Fit,
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.hero_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = stringResource(R.string.hero_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        FilledTonalIconButton(
            onClick = onAbout,
            modifier = Modifier.size(42.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = stringResource(R.string.action_info),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun StatusPill(status: ShizukuStatus) {
    val green = if (isSystemInDarkTheme()) PlayingGreenDark else PlayingGreenLight
    val label =
        when (status) {
            ShizukuStatus.Checking -> stringResource(R.string.status_checking)
            ShizukuStatus.NotInstalled -> stringResource(R.string.status_not_installed)
            ShizukuStatus.NotRunning -> stringResource(R.string.status_not_running)
            is ShizukuStatus.PermissionRequired ->
                stringResource(R.string.status_permission_required)
            ShizukuStatus.Connecting -> stringResource(R.string.status_connecting)
            is ShizukuStatus.Connected ->
                stringResource(
                    if (status.uid == 0) R.string.status_uid_root else R.string.status_uid_shell,
                    status.uid,
                )
            is ShizukuStatus.Error -> stringResource(R.string.status_error)
        }
    val background =
        when (status) {
            is ShizukuStatus.Connected -> MaterialTheme.colorScheme.primaryContainer
            is ShizukuStatus.PermissionRequired -> MaterialTheme.colorScheme.tertiaryContainer
            is ShizukuStatus.Error -> MaterialTheme.colorScheme.errorContainer
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        }
    val foreground =
        when (status) {
            is ShizukuStatus.Connected -> MaterialTheme.colorScheme.onPrimaryContainer
            is ShizukuStatus.PermissionRequired -> MaterialTheme.colorScheme.onTertiaryContainer
            is ShizukuStatus.Error -> MaterialTheme.colorScheme.onErrorContainer
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
    val dotColor =
        when (status) {
            is ShizukuStatus.Connected -> green
            is ShizukuStatus.PermissionRequired -> MaterialTheme.colorScheme.tertiary
            is ShizukuStatus.Error,
            ShizukuStatus.NotInstalled,
            ShizukuStatus.NotRunning -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.primary
        }

    Surface(
        color = background,
        contentColor = foreground,
        shape = CircleShape,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(
                modifier = Modifier.size(7.dp).clip(CircleShape).background(dotColor),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun OnboardingCard(
    icon: ImageVector,
    title: String,
    body: String,
    tint: Color = MaterialTheme.colorScheme.primary,
    loading: Boolean = false,
    primaryLabel: String? = null,
    onPrimary: (() -> Unit)? = null,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        border =
            BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            ),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier =
                        Modifier.size(44.dp).clip(CircleShape).background(tint.copy(alpha = 0.13f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(21.dp),
                            color = tint,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (primaryLabel != null && onPrimary != null) {
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onPrimary,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = primaryLabel,
                            maxLines = 2,
                            textAlign = TextAlign.Center,
                        )
                    }
                    if (secondaryLabel != null && onSecondary != null) {
                        OutlinedButton(
                            onClick = onSecondary,
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = secondaryLabel,
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    count: Int,
    refreshing: Boolean,
    onRefresh: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Text(
            text = stringResource(R.string.section_title),
            style = MaterialTheme.typography.titleLarge,
        )
        if (count > 0) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = CircleShape,
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        if (refreshing) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp).padding(end = 4.dp),
                strokeWidth = 2.dp,
            )
        } else {
            FilledTonalIconButton(
                onClick = onRefresh,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.action_refresh),
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

@Composable
private fun AppAudioCard(
    app: AppAudioUi,
    onVolumeChanged: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onChooseOutput: () -> Unit,
    onClearRoute: () -> Unit,
    onRestart: () -> Unit,
) {
    val playingColor = if (isSystemInDarkTheme()) PlayingGreenDark else PlayingGreenLight
    val percent = (app.volume * 100f).roundToInt()
    val sliderDescription = stringResource(R.string.volume_slider_description, app.label)
    val shape = RoundedCornerShape(24.dp)

    Card(
        shape = shape,
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        border =
            BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier =
                        Modifier.size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    if (app.icon != null) {
                        Image(
                            bitmap = app.icon,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Apps,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(23.dp),
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier.size(6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (app.isPlaying) playingColor
                                        else MaterialTheme.colorScheme.outline,
                                    ),
                        )
                        Text(
                            text =
                                stringResource(
                                    if (app.isPlaying) R.string.playing else R.string.paused,
                                ),
                            style = MaterialTheme.typography.labelMedium,
                            color =
                                if (app.isPlaying) MaterialTheme.colorScheme.onSurfaceVariant
                                else MaterialTheme.colorScheme.outline,
                        )
                        Text(
                            text = "·",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.outline,
                        )
                        Text(
                            text =
                                pluralStringResource(
                                    R.plurals.session_count,
                                    app.sessionCount,
                                    app.sessionCount,
                                ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.volume_percent, percent),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Spacer(Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FilledTonalIconButton(
                    onClick = onToggleMute,
                    enabled = app.volumeControllable,
                    modifier = Modifier.size(40.dp),
                    colors =
                        IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                ) {
                    Icon(
                        imageVector =
                            if (app.volume > 0.01f) Icons.AutoMirrored.Rounded.VolumeUp
                            else Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription =
                            stringResource(
                                if (app.volume > 0.01f) R.string.mute else R.string.unmute,
                            ),
                        modifier = Modifier.size(20.dp),
                    )
                }

                Slider(
                    value = app.volume,
                    onValueChange = onVolumeChanged,
                    enabled = app.volumeControllable,
                    modifier =
                        Modifier.weight(1f).semantics { contentDescription = sliderDescription },
                    colors =
                        SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor =
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                            // Without a disabled inactive color the track turns red when muted.
                            disabledActiveTrackColor =
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                            disabledInactiveTrackColor =
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                            disabledThumbColor =
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                        ),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AssistChip(
                    onClick = onChooseOutput,
                    label = {
                        Text(
                            text =
                                app.route?.targetDeviceName?.takeIf { it.isNotBlank() }
                                    ?: app.outputName.ifBlank {
                                        stringResource(R.string.output_unknown)
                                    },
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector =
                                if (app.route != null) Icons.Rounded.SpeakerGroup
                                else outputIcon(app.outputType),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    shape = CircleShape,
                    border =
                        BorderStroke(
                            1.dp,
                            if (app.route != null)
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                        ),
                    colors =
                        AssistChipDefaults.assistChipColors(
                            containerColor =
                                if (app.route != null)
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                else Color.Transparent,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            leadingIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    modifier = Modifier.widthIn(max = 230.dp),
                )
                if (app.route != null) {
                    TextButton(
                        onClick = onClearRoute,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.route_clear),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                if (!app.volumeControllable) {
                    Text(
                        text = stringResource(R.string.volume_unavailable),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            val route = app.route
            if (route != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text =
                            when (route.state) {
                            RouteStatusInfo.STATE_ACTIVE ->
                            stringResource(R.string.route_state_active, route.targetDeviceName)
                            RouteStatusInfo.STATE_PENDING_MEDIA ->
                            stringResource(R.string.route_state_pending, route.targetDeviceName)
                            RouteStatusInfo.STATE_FAILED ->
                            stringResource(R.string.route_state_failed, route.note)
                            else -> route.note
                            },
                        style = MaterialTheme.typography.labelSmall,
                        color =
                            if (route.state == RouteStatusInfo.STATE_FAILED) {
                            MaterialTheme.colorScheme.error
                            } else {
                            MaterialTheme.colorScheme.primary
                            },
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (route.needsRestart) {
                        TextButton(
                            onClick = onRestart,
                            contentPadding = PaddingValues(start = 8.dp, end = 0.dp),
                        ) {
                            Text(
                            text = stringResource(R.string.route_restart_action),
                            style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LoadingCard() {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
            )
            Text(
                text = stringResource(R.string.loading_sessions),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EmptyState() {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        border =
            BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
            ),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier =
                    Modifier.size(62.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(28.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.empty_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = stringResource(R.string.empty_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ErrorBanner(message: String, onDismiss: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(start = 16.dp, top = 14.dp, end = 6.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                modifier = Modifier.size(20.dp).padding(top = 1.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.error_banner_title),
                    style = MaterialTheme.typography.labelLarge,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.dismiss),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun FooterCard(onShowRouting: () -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors =
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        border =
            BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
            ),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.LockOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(20.dp).padding(top = 2.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.footer_title),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = stringResource(R.string.footer_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            TextButton(
                onClick = onShowRouting,
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Text(
                    text = stringResource(R.string.footer_limitations),
                    style = MaterialTheme.typography.labelMedium,
                )
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
            }
            HorizontalDivider(
                modifier = Modifier.padding(top = 6.dp, bottom = 10.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "VolumeMixerShizuku",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.app_version_short, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoutingSheet(
    outputs: List<AudioOutputInfo>,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() },
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 24.dp)
                    .navigationBarsPadding(),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    modifier = Modifier.padding(11.dp).size(22.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.routing_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.routing_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(18.dp))
            Text(
                text = stringResource(R.string.routing_outputs),
                style = MaterialTheme.typography.labelLarge,
            )
            Spacer(Modifier.height(8.dp))
            if (outputs.isEmpty()) {
                Text(
                    text = stringResource(R.string.routing_no_outputs),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    outputs.forEach { output ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ) {
                            Row(
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(11.dp),
                            ) {
                                Icon(
                                    imageVector = outputIcon(output.type),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp),
                                )
                                Text(
                                    text = output.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "ID ${output.id}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.outline,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.routing_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.action_close))
            }
        }
    }
}

@Composable
private fun AboutDialog(
    version: String,
    diagnostics: String,
    onDismiss: () -> Unit,
    onCopyDiagnostics: () -> Unit,
    onOpenSource: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = { Text(stringResource(R.string.about_title)) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 430.dp).verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = stringResource(R.string.about_version, version),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.about_architecture_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.about_architecture_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.about_security_title),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.about_security_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (diagnostics.isNotBlank()) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.about_diagnostics),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = diagnostics,
                            modifier =
                                Modifier.horizontalScroll(rememberScrollState()).padding(12.dp),
                            style =
                                MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    lineHeight = 15.sp,
                                ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(
                        onClick = onCopyDiagnostics,
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.about_copy_diagnostics))
                    }
                }
                TextButton(
                    onClick = onOpenSource,
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Code,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.about_source))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) }
        },
    )
}

private fun outputIcon(type: Int): ImageVector =
    when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> Icons.Rounded.Speaker
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> Icons.Rounded.PhoneAndroid
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
        AudioDeviceInfo.TYPE_BLE_HEADSET,
        AudioDeviceInfo.TYPE_BLE_SPEAKER -> Icons.Rounded.BluetoothAudio
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> Icons.Rounded.Headphones
        AudioDeviceInfo.TYPE_USB_DEVICE,
        AudioDeviceInfo.TYPE_USB_HEADSET,
        AudioDeviceInfo.TYPE_USB_ACCESSORY -> Icons.Rounded.Usb
        AudioDeviceInfo.TYPE_HDMI,
        AudioDeviceInfo.TYPE_HDMI_ARC,
        AudioDeviceInfo.TYPE_HDMI_EARC -> Icons.Rounded.Tv
        else -> Icons.AutoMirrored.Rounded.VolumeUp
    }
