package com.example.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.database.ContentObserver
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.MainActivity
import com.example.R
import com.example.data.local.PlayerAudioSettings

class LunaPlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var equalizer: Equalizer? = null
    private var audioManager: AudioManager? = null
    private var volumeObserver: ContentObserver? = null
    private var bluetoothDeviceCallback: AudioDeviceCallback? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val dynamicHttpFactory = androidx.media3.datasource.DataSource.Factory {
            val headerConfig = StreamHeaders.current
            val baseFactory = DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(8_000)
                .setReadTimeoutMs(15_000)
                .setUserAgent(headerConfig.userAgent)
                .setDefaultRequestProperties(headerConfig.headers)
            YouTubeChunkedDataSource(baseFactory.createDataSource())
        }

        val dataSourceFactory = DefaultDataSource.Factory(this, dynamicHttpFactory)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 12_000,
                /* maxBufferMs = */ 45_000,
                /* bufferForPlaybackMs = */ 220,
                /* bufferForPlaybackAfterRebufferMs = */ 600,
            )
            .build()

        val initialSettings = PlayerAudioRuntimeBridge.currentSettings
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(if (initialSettings.keepCpuAwake) C.WAKE_MODE_NETWORK else C.WAKE_MODE_LOCAL)
            .build()
        exoPlayer = player
        player.skipSilenceEnabled = initialSettings.skipSilence
        PlayerAudioRuntimeBridge.activeAudioSessionId = player.audioSessionId

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                PlayerAudioRuntimeBridge.activeAudioSessionId = audioSessionId
                attachAudioEffects(audioSessionId, PlayerAudioRuntimeBridge.currentSettings)
            }
        })
        attachAudioEffects(player.audioSessionId, initialSettings)
        PlayerAudioRuntimeBridge.onSettingsUpdated = { updated ->
            Handler(Looper.getMainLooper()).post {
                applyAudioSettings(updated)
            }
        }
        PlayerAudioRuntimeBridge.onApplyEqPreset = { presetIndex ->
            runCatching {
                val eq = equalizer ?: return@runCatching
                if (presetIndex < 0) {
                    eq.enabled = false
                } else {
                    eq.enabled = true
                    if (presetIndex in 0 until eq.numberOfPresets) {
                        eq.usePreset(presetIndex.toShort())
                    }
                }
            }
        }
        registerAudioEnvironmentMonitors(player)

        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val sessionPlayer = LunaForwardingPlayer(player)

        mediaSession = MediaSession.Builder(this, sessionPlayer)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId(CHANNEL_ID)
                .setChannelName(R.string.playback_channel_name)
                .build()
                .apply {
                    setSmallIcon(R.drawable.ic_luna_moon)
                },
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    @OptIn(UnstableApi::class)
    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        super.onUpdateNotification(
            session,
            startInForegroundRequired || PlaybackTransportBridge.isTransitioning,
        )
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (PlayerAudioRuntimeBridge.currentSettings.stopOnTaskClear) {
            runCatching {
                player?.pause()
                player?.stop()
                player?.clearMediaItems()
            }
            stopSelf()
            return
        }
        if (!PlaybackTransportBridge.isTransitioning &&
            (player == null || !player.playWhenReady || player.mediaItemCount == 0 ||
                player.playbackState == Player.STATE_ENDED)
        ) {
            stopSelf()
        }
    }

    private fun attachAudioEffects(sessionId: Int, settings: PlayerAudioSettings) {
        if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId <= 0) return
        runCatching {
            loudnessEnhancer?.release()
            loudnessEnhancer = LoudnessEnhancer(sessionId).apply {
                setTargetGain(600)
                enabled = settings.audioNormalization
            }
        }
        runCatching {
            equalizer?.release()
            equalizer = Equalizer(0, sessionId).apply {
                val preset = PlayerAudioRuntimeBridge.selectedEqPreset
                if (preset >= 0 && preset < numberOfPresets) {
                    enabled = true
                    usePreset(preset.toShort())
                } else {
                    enabled = false
                }
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun applyAudioSettings(settings: PlayerAudioSettings) {
        val player = exoPlayer ?: return
        player.skipSilenceEnabled = settings.skipSilence
        player.setWakeMode(if (settings.keepCpuAwake) C.WAKE_MODE_NETWORK else C.WAKE_MODE_LOCAL)
        runCatching {
            if (loudnessEnhancer == null) {
                attachAudioEffects(player.audioSessionId, settings)
            } else {
                loudnessEnhancer?.enabled = settings.audioNormalization
            }
        }
    }

    private fun registerAudioEnvironmentMonitors(player: ExoPlayer) {
        val am = getSystemService(AudioManager::class.java) ?: return
        audioManager = am

        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                if (!PlayerAudioRuntimeBridge.currentSettings.pauseWhenVolumeZero) return
                val vol = runCatching { am.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(1)
                if (vol == 0 && player.isPlaying) {
                    player.pause()
                }
            }
        }
        volumeObserver = observer
        runCatching {
            contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, observer)
        }

        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                if (!PlayerAudioRuntimeBridge.currentSettings.autoStartOnBluetooth) return
                val isBtAudio = addedDevices.any { info ->
                    info.isSink && (
                        info.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                            info.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                (info.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                                    info.type == AudioDeviceInfo.TYPE_BLE_SPEAKER))
                        )
                }
                if (isBtAudio && player.mediaItemCount > 0 && !player.isPlaying) {
                    player.play()
                }
            }
        }
        bluetoothDeviceCallback = callback
        runCatching {
            am.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        }
    }

    override fun onDestroy() {
        PlayerAudioRuntimeBridge.onSettingsUpdated = null
        PlayerAudioRuntimeBridge.onApplyEqPreset = null
        volumeObserver?.let { obs ->
            runCatching { contentResolver.unregisterContentObserver(obs) }
        }
        volumeObserver = null
        bluetoothDeviceCallback?.let { cb ->
            runCatching { audioManager?.unregisterAudioDeviceCallback(cb) }
        }
        bluetoothDeviceCallback = null
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
        runCatching { equalizer?.release() }
        equalizer = null
        exoPlayer = null
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.playback_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Background audio controls for Luna Music"
                setShowBadge(false)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "luna_playback_channel"
    }
}

/**
 * Splits googlevideo.com requests into bounded Range chunks (2 MB) so tracks
 * buffer quickly and avoid mid-song 403 rejections or throttling.
 * Non-googlevideo URLs pass straight through untouched.
 */
@OptIn(UnstableApi::class)
private class YouTubeChunkedDataSource(
    private val delegate: androidx.media3.datasource.DataSource,
    private val chunkSizeBytes: Long = 2L * 1024L * 1024L,
) : androidx.media3.datasource.DataSource {
    private var baseDataSpec: androidx.media3.datasource.DataSpec? = null
    private var chunkingActive = false
    private var nextPosition = 0L
    private var remainingBytes = C.LENGTH_UNSET.toLong()
    private var totalKnownLength = C.LENGTH_UNSET.toLong()
    private var chunkBytesRead = 0L
    private var currentChunkLength = C.LENGTH_UNSET.toLong()

    override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
        delegate.addTransferListener(transferListener)
    }

    override fun open(dataSpec: androidx.media3.datasource.DataSpec): Long {
        val host = dataSpec.uri.host.orEmpty()
        val uriString = dataSpec.uri.toString()
        val isHlsUri = host.contains("manifest.googlevideo.com", ignoreCase = true) ||
            uriString.contains(".m3u8", ignoreCase = true)
        val isGoogleVideo = host.contains("googlevideo.com", ignoreCase = true) && !isHlsUri
        if (!isGoogleVideo) {
            baseDataSpec = null
            chunkingActive = false
            return delegate.open(dataSpec)
        }

        baseDataSpec = dataSpec
        chunkingActive = true
        nextPosition = dataSpec.position
        remainingBytes = dataSpec.length
        totalKnownLength = C.LENGTH_UNSET.toLong()

        val firstLen = if (remainingBytes != C.LENGTH_UNSET.toLong()) {
            minOf(remainingBytes, chunkSizeBytes)
        } else {
            chunkSizeBytes
        }
        val chunkSpec = dataSpec.buildUpon()
            .setPosition(nextPosition)
            .setLength(firstLen)
            .build()
        val openedLen = delegate.open(chunkSpec)
        chunkBytesRead = 0L
        currentChunkLength = openedLen

        val contentRangeTotal = parseTotalLengthFromContentRange(delegate.responseHeaders)
        if (contentRangeTotal != C.LENGTH_UNSET.toLong()) {
            totalKnownLength = contentRangeTotal
            val bytesFromStart = (totalKnownLength - dataSpec.position).coerceAtLeast(0L)
            return if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                minOf(dataSpec.length, bytesFromStart)
            } else {
                bytesFromStart
            }
        }

        // Server did not return Content-Range (likely 200 full body); disable chunk loop
        chunkingActive = false
        return openedLen
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (!chunkingActive) {
            return delegate.read(buffer, offset, length)
        }
        if (remainingBytes == 0L) {
            return C.RESULT_END_OF_INPUT
        }
        val bytesRead = delegate.read(buffer, offset, length)
        if (bytesRead != C.RESULT_END_OF_INPUT) {
            chunkBytesRead += bytesRead
            nextPosition += bytesRead
            if (remainingBytes != C.LENGTH_UNSET.toLong()) {
                remainingBytes = (remainingBytes - bytesRead).coerceAtLeast(0L)
            }
            return bytesRead
        }

        // End of current chunk — check if more bytes remain in stream
        if (remainingBytes == 0L || (totalKnownLength != C.LENGTH_UNSET.toLong() && nextPosition >= totalKnownLength)) {
            return C.RESULT_END_OF_INPUT
        }
        if (chunkBytesRead == 0L) {
            return C.RESULT_END_OF_INPUT
        }

        val spec = baseDataSpec ?: return C.RESULT_END_OF_INPUT
        delegate.close()
        val nextLen = when {
            remainingBytes != C.LENGTH_UNSET.toLong() -> minOf(remainingBytes, chunkSizeBytes)
            totalKnownLength != C.LENGTH_UNSET.toLong() -> minOf(totalKnownLength - nextPosition, chunkSizeBytes)
            else -> chunkSizeBytes
        }
        if (nextLen <= 0L) return C.RESULT_END_OF_INPUT

        val nextSpec = spec.buildUpon()
            .setPosition(nextPosition)
            .setLength(nextLen)
            .build()
        currentChunkLength = delegate.open(nextSpec)
        chunkBytesRead = 0L
        val retryRead = delegate.read(buffer, offset, length)
        if (retryRead != C.RESULT_END_OF_INPUT) {
            chunkBytesRead += retryRead
            nextPosition += retryRead
            if (remainingBytes != C.LENGTH_UNSET.toLong()) {
                remainingBytes = (remainingBytes - retryRead).coerceAtLeast(0L)
            }
        }
        return retryRead
    }

    override fun getUri(): android.net.Uri? = delegate.uri

    override fun getResponseHeaders(): Map<String, List<String>> = delegate.responseHeaders

    override fun close() {
        chunkingActive = false
        baseDataSpec = null
        delegate.close()
    }

    private fun parseTotalLengthFromContentRange(headers: Map<String, List<String>>): Long {
        val value = headers.entries
            .firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }
            ?.value?.firstOrNull()
            ?: return C.LENGTH_UNSET.toLong()
        val slashIndex = value.lastIndexOf('/')
        if (slashIndex < 0) return C.LENGTH_UNSET.toLong()
        return value.substring(slashIndex + 1).trim().toLongOrNull() ?: C.LENGTH_UNSET.toLong()
    }
}

data class StreamHeaderConfig(
    val userAgent: String,
    val headers: Map<String, String> = emptyMap(),
)

object StreamHeaders {
    @Volatile
    var current: StreamHeaderConfig = StreamHeaderConfig(
        userAgent = "com.google.android.apps.youtube.vr.oculus/1.71.26 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
        headers = emptyMap(),
    )
}

object PlaybackTransportBridge {
    @Volatile
    var onSkipNext: (() -> Unit)? = null

    @Volatile
    var onSkipPrevious: (() -> Unit)? = null

    @Volatile
    var isTransitioning: Boolean = false
}

object PlayerAudioRuntimeBridge {
    @Volatile
    var currentSettings: PlayerAudioSettings = PlayerAudioSettings()

    @Volatile
    var activeAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET

    @Volatile
    var selectedEqPreset: Int = -1

    @Volatile
    var onSettingsUpdated: ((PlayerAudioSettings) -> Unit)? = null

    @Volatile
    var onApplyEqPreset: ((Int) -> Unit)? = null

    fun update(settings: PlayerAudioSettings) {
        currentSettings = settings
        onSettingsUpdated?.invoke(settings)
    }

    fun applyEqPreset(presetIndex: Int) {
        selectedEqPreset = presetIndex
        onApplyEqPreset?.invoke(presetIndex)
    }
}

/**
 * Exposes Previous and Next track commands unconditionally to Media3 notifications,
 * lock screen, and Bluetooth controls even though ExoPlayer loads one resolved stream at a time.
 */
@OptIn(UnstableApi::class)
private class LunaForwardingPlayer(player: Player) : ForwardingPlayer(player) {
    override fun getAvailableCommands(): Player.Commands {
        return super.getAvailableCommands().buildUpon()
            .add(Player.COMMAND_SEEK_TO_NEXT)
            .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            .add(Player.COMMAND_SEEK_TO_PREVIOUS)
            .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            .build()
    }

    override fun isCommandAvailable(command: Int): Boolean {
        return when (command) {
            Player.COMMAND_SEEK_TO_NEXT,
            Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_PREVIOUS,
            Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
            -> true
            else -> super.isCommandAvailable(command)
        }
    }

    override fun hasNextMediaItem(): Boolean = true

    override fun hasPreviousMediaItem(): Boolean = true

    override fun seekToNext() {
        PlaybackTransportBridge.isTransitioning = true
        PlaybackTransportBridge.onSkipNext?.invoke()
    }

    override fun seekToNextMediaItem() {
        PlaybackTransportBridge.isTransitioning = true
        PlaybackTransportBridge.onSkipNext?.invoke()
    }

    override fun seekToPrevious() {
        if (currentPosition > 3000L) {
            seekTo(0L)
        } else {
            PlaybackTransportBridge.isTransitioning = true
            PlaybackTransportBridge.onSkipPrevious?.invoke()
        }
    }

    override fun seekToPreviousMediaItem() {
        PlaybackTransportBridge.isTransitioning = true
        PlaybackTransportBridge.onSkipPrevious?.invoke()
    }
}
