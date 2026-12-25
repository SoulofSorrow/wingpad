package app.wingpad

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import app.wingpad.core.Alert
import app.wingpad.core.AlertSound

/** Plays alert sounds at media volume, on top of whatever else is playing. */
class AlertPlayer {
    private val tracks = mutableMapOf<Alert, AudioTrack>()

    /** A device that cannot play the sound must not take the instruments down with it. */
    @Synchronized
    fun play(alert: Alert) {
        try {
            val track = tracks.getOrPut(alert) { load(AlertSound.samples(alert)) }
            track.stop()
            track.reloadStaticData()
            track.play()
        } catch (error: IllegalStateException) {
            Log.w(TAG, "cannot play the $alert sound", error)
            tracks.remove(alert)?.release()
        } catch (error: UnsupportedOperationException) {
            Log.w(TAG, "no audio output for the $alert sound", error)
        }
    }

    @Synchronized
    fun release() {
        tracks.values.forEach(AudioTrack::release)
        tracks.clear()
    }

    private fun load(samples: ShortArray): AudioTrack {
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
            )
            .setAudioFormat(
                AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(AlertSound.SAMPLE_RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build(),
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(samples.size * Short.SIZE_BYTES)
            .build()
        val written = track.write(samples, 0, samples.size)
        if (written != samples.size) {
            track.release()
            throw IllegalStateException("audio buffer took $written of ${samples.size} samples")
        }
        return track
    }

    private companion object {
        const val TAG = "AlertPlayer"
    }
}
