package com.example.windows

import com.example.domain.LocalizationManager
import com.example.model.AppLanguage
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import javax.swing.SwingUtilities

/**
 * Windows OS SAPI5 microphone dictation helper using PowerShell + System.Speech.Recognition.
 * Runs non-blocking on a background thread and returns transcripts to the Swing EDT.
 */
class WindowsVoiceSearchHelper {

  @Volatile
  private var activeProcess: Process? = null

  @Volatile
  var isListening: Boolean = false
    private set

  fun cancel() {
    isListening = false
    runCatching { activeProcess?.destroyForcibly() }
    activeProcess = null
  }

  fun startOnce(
    language: AppLanguage,
    onTranscript: (String) -> Unit,
    onError: (String) -> Unit,
  ) {
    cancel()
    val osName = System.getProperty("os.name").orEmpty()
    if (!osName.contains("win", ignoreCase = true)) {
      SwingUtilities.invokeLater {
        onError(
          LocalizationManager.pick(
            language,
            "Микрофон System.Speech доступен только на Windows — введите фразу или ICAO (напр. «Uniform Tango Alpha Mike»).",
            "Windows System.Speech mic is available on Windows OS — type ICAO or command phrase above.",
            "System.Speech mikrofony diňe Windows-da elýeterli — ýokarda ICAO ýa-da sözlem ýazyň.",
          ),
        )
      }
      return
    }

    isListening = true
    val psScript = """
      [Console]::OutputEncoding = [System.Text.Encoding]::UTF8
      Add-Type -AssemblyName System.Speech
      ${'$'}engine = New-Object System.Speech.Recognition.SpeechRecognitionEngine
      ${'$'}engine.LoadGrammar((New-Object System.Speech.Recognition.DictationGrammar))
      ${'$'}engine.SetInputToDefaultAudioDevice()
      ${'$'}result = ${'$'}engine.Recognize([TimeSpan]::FromSeconds(5))
      if (${'$'}result -ne ${'$'}null) { Write-Output ${'$'}result.Text }
      ${'$'}engine.Dispose()
    """.trimIndent()

    Thread({
      try {
        val pb = ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-Command", psScript)
        pb.redirectErrorStream(true)
        val proc = pb.start()
        activeProcess = proc
        val output = BufferedReader(InputStreamReader(proc.inputStream, StandardCharsets.UTF_8))
          .readLines()
          .map { it.trim() }
          .filter { it.isNotBlank() }
        val finished = proc.waitFor(8, TimeUnit.SECONDS)
        if (!finished) {
          proc.destroyForcibly()
        }
        val wasCancelled = !isListening
        isListening = false
        activeProcess = null
        if (wasCancelled) return@Thread

        val transcript = output.lastOrNull().orEmpty()
        SwingUtilities.invokeLater {
          if (transcript.isNotBlank() && proc.exitValue() == 0) {
            onTranscript(transcript)
          } else {
            onError(
              LocalizationManager.pick(
                language,
                "Речь не распознана — проверьте микрофон или введите фразу вручную.",
                "No speech recognized — check microphone or type phrase manually.",
                "Ses tanalmady — mikrofony barlaň ýa-da el bilen giriziň.",
              ),
            )
          }
        }
      } catch (e: Exception) {
        isListening = false
        activeProcess = null
        SwingUtilities.invokeLater {
          onError(
            LocalizationManager.pick(
              language,
              "Микрофон недоступен: ${e.message ?: "SAPI"}",
              "Microphone unavailable: ${e.message ?: "SAPI"}",
              "Mikrofon elýeterli däl: ${e.message ?: "SAPI"}",
            ),
          )
        }
      }
    }, "MeteotabloVoiceThread").apply { isDaemon = true }.start()
  }
}
