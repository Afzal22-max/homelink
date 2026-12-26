package com.example.platform

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.PlaybackParams
import android.media.ToneGenerator
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.sqrt

data class RecordedVoiceClip(
    val filePath: String,
    val durationSec: Long,
    val waveformSamples: List<Float>,
    val timestampMs: Long
)

class AudioIntercomManager(private val context: Context) {
    private val appContext = context.applicationContext
    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    private var audioRecord: AudioRecord? = null
    private var toneGenerator: ToneGenerator? = null
    private var activeRecordingFile: File? = null
    private var recordingStartMs: Long = 0L
    private var meterJob: Job? = null
    private var pttJob: Job? = null

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _recordingDurationSec = MutableStateFlow(0L)
    val recordingDurationSec: StateFlow<Long> = _recordingDurationSec.asStateFlow()

    private val _liveWaveform = MutableStateFlow<List<Float>>(emptyList())
    val liveWaveform: StateFlow<List<Float>> = _liveWaveform.asStateFlow()

    private val _lastRecordedClip = MutableStateFlow<RecordedVoiceClip?>(null)
    val lastRecordedClip: StateFlow<RecordedVoiceClip?> = _lastRecordedClip.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val _playbackVolume = MutableStateFlow(0.85f)
    val playbackVolume: StateFlow<Float> = _playbackVolume.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isSpeakerphone = MutableStateFlow(true)
    val isSpeakerphone: StateFlow<Boolean> = _isSpeakerphone.asStateFlow()

    private val _pttMicLevel = MutableStateFlow(0f)
    val pttMicLevel: StateFlow<Float> = _pttMicLevel.asStateFlow()

    private val _isAlarmActive = MutableStateFlow(false)
    val isAlarmActive: StateFlow<Boolean> = _isAlarmActive.asStateFlow()

    fun startRecordingVoiceNote(scope: CoroutineScope): Boolean {
        stopRecordingVoiceNote()
        val outFile = File(appContext.cacheDir, "homelink_voice_${System.currentTimeMillis()}.m4a")
        return try {
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(appContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioSamplingRate(44100)
            mr.setAudioEncodingBitRate(96000)
            mr.setOutputFile(outFile.absolutePath)
            mr.prepare()
            mr.start()

            recorder = mr
            activeRecordingFile = outFile
            recordingStartMs = System.currentTimeMillis()
            _isRecording.value = true
            _recordingDurationSec.value = 0L
            _liveWaveform.value = emptyList()

            meterJob = scope.launch(Dispatchers.Default) {
                while (isActive && _isRecording.value) {
                    val amp = try {
                        (recorder?.maxAmplitude ?: 0) / 32767f
                    } catch (_: Exception) {
                        0f
                    }
                    _liveWaveform.value = (_liveWaveform.value + amp.coerceIn(0.08f, 1f)).takeLast(32)
                    _recordingDurationSec.value = ((System.currentTimeMillis() - recordingStartMs) / 1000L).coerceAtLeast(1L)
                    delay(150L)
                }
            }
            true
        } catch (e: Exception) {
            Log.e("AudioIntercom", "Failed to start recording", e)
            stopRecordingVoiceNote()
            false
        }
    }

    fun stopRecordingVoiceNote(): RecordedVoiceClip? {
        meterJob?.cancel()
        meterJob = null
        val wasRecording = _isRecording.value
        _isRecording.value = false
        val file = activeRecordingFile
        val duration = ((System.currentTimeMillis() - recordingStartMs) / 1000L).coerceAtLeast(1L)
        val wave = _liveWaveform.value.ifEmpty { listOf(0.2f, 0.4f, 0.6f, 0.3f) }
        try {
            recorder?.stop()
        } catch (_: Exception) {
        }
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        activeRecordingFile = null
        if (wasRecording && file != null && file.exists() && file.length() > 0L) {
            val clip = RecordedVoiceClip(
                filePath = file.absolutePath,
                durationSec = duration,
                waveformSamples = wave,
                timestampMs = System.currentTimeMillis()
            )
            _lastRecordedClip.value = clip
            return clip
        }
        return null
    }

    fun playVoiceClip(path: String) {
        stopPlayback()
        val file = File(path)
        if (!file.exists()) return
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                prepare()
                val vol = if (_isMuted.value) 0f else _playbackVolume.value
                setVolume(vol, vol)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    playbackParams = PlaybackParams().setSpeed(_playbackSpeed.value)
                }
                setOnCompletionListener {
                    _isPlaying.value = false
                }
                start()
            }
            player = mp
            _isPlaying.value = true
        } catch (e: Exception) {
            Log.e("AudioIntercom", "Playback error", e)
            _isPlaying.value = false
        }
    }

    fun stopPlayback() {
        try {
            player?.stop()
        } catch (_: Exception) {
        }
        try {
            player?.release()
        } catch (_: Exception) {
        }
        player = null
        _isPlaying.value = false
    }

    fun setPlaybackSpeed(speed: Float) {
        _playbackSpeed.value = speed
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && _isPlaying.value) {
            try {
                player?.playbackParams = PlaybackParams().setSpeed(speed)
            } catch (_: Exception) {
            }
        }
    }

    fun setPlaybackVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _playbackVolume.value = clamped
        val effective = if (_isMuted.value) 0f else clamped
        try {
            player?.setVolume(effective, effective)
        } catch (_: Exception) {
        }
    }

    fun toggleMute() {
        _isMuted.value = !_isMuted.value
        val effective = if (_isMuted.value) 0f else _playbackVolume.value
        try {
            player?.setVolume(effective, effective)
        } catch (_: Exception) {
        }
    }

    fun toggleSpeakerphone() {
        val next = !_isSpeakerphone.value
        _isSpeakerphone.value = next
        try {
            val am = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            am?.mode = if (next) AudioManager.MODE_NORMAL else AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            am?.isSpeakerphoneOn = next
        } catch (_: Exception) {
        }
    }

    @SuppressLint("MissingPermission")
    fun startPttMicMeter(scope: CoroutineScope) {
        stopPttMicMeter()
        pttJob = scope.launch(Dispatchers.IO) {
            val sampleRate = 16000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) return@launch
            val rec = try {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                )
            } catch (_: Exception) {
                return@launch
            }
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                rec.release()
                return@launch
            }
            audioRecord = rec
            val buffer = ShortArray(minBuf)
            try {
                rec.startRecording()
                while (isActive) {
                    val read = rec.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        var sum = 0.0
                        for (i in 0 until read) {
                            val sample = buffer[i] / 32768.0
                            sum += sample * sample
                        }
                        val rms = sqrt(sum / read).toFloat()
                        _pttMicLevel.value = (rms * 5f).coerceIn(0f, 1f)
                    }
                    delay(80L)
                }
            } catch (_: Exception) {
            } finally {
                try {
                    rec.stop()
                } catch (_: Exception) {
                }
                rec.release()
                audioRecord = null
                _pttMicLevel.value = 0f
            }
        }
    }

    fun stopPttMicMeter() {
        pttJob?.cancel()
        pttJob = null
        _pttMicLevel.value = 0f
    }

    fun playEmergencyTonePreview(scope: CoroutineScope) {
        stopEmergencyTone()
        _isAlarmActive.value = true
        scope.launch(Dispatchers.Default) {
            try {
                val tg = ToneGenerator(AudioManager.STREAM_ALARM, 80)
                toneGenerator = tg
                repeat(4) {
                    if (!_isAlarmActive.value) return@repeat
                    tg.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 450)
                    delay(650L)
                }
            } catch (_: Exception) {
            } finally {
                stopEmergencyTone()
            }
        }
    }

    fun stopEmergencyTone() {
        _isAlarmActive.value = false
        try {
            toneGenerator?.stopTone()
            toneGenerator?.release()
        } catch (_: Exception) {
        }
        toneGenerator = null
    }

    fun release() {
        stopRecordingVoiceNote()
        stopPlayback()
        stopPttMicMeter()
        stopEmergencyTone()
    }
}
