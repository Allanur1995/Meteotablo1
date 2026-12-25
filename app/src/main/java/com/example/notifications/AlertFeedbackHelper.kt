package com.example.notifications

import android.media.AudioManager
import android.media.ToneGenerator

object AlertFeedbackHelper {
  fun playAlertChime() {
    runCatching {
      val generator = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70)
      try {
        generator.startTone(ToneGenerator.TONE_PROP_BEEP2, 180)
      } finally {
        runCatching { generator.release() }
      }
    }
  }
}
