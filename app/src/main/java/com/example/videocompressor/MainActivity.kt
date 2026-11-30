
package com.example.videocompressor

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

class MainActivity : AppCompatActivity() {

    private var selectedVideo: Uri? = null
    private lateinit var status: TextView
    private lateinit var progress: ProgressBar
    private lateinit var compress360: Button
    private lateinit var compress480: Button

    private val videoPicker =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                selectedVideo = uri
                status.text = "Video seçildi. Sıxılma keyfiyyətini seç."
                compress360.isEnabled = true
                compress480.isEnabled = true
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 40, 32, 40)
        }

        val title = TextView(this).apply {
            text = "VIDEO COMPRESSOR"
            textSize = 25f
            gravity = Gravity.CENTER
        }

        val description = TextView(this).apply {
            text = "Videonu seç və istədiyin ölçüdə sıx."
            textSize = 16f
            gravity = Gravity.CENTER
        }

        val selectButton = Button(this).apply {
            text = "VIDEO SEÇ"
            setOnClickListener {
                videoPicker.launch(arrayOf("video/*"))
            }
        }

        compress360 = Button(this).apply {
            text = "360p - Sıx"
            isEnabled = false
            setOnClickListener { compressVideo(360) }
        }

        compress480 = Button(this).apply {
            text = "480p - Sıx"
            isEnabled = false
            setOnClickListener { compressVideo(480) }
        }

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
        }

        status = TextView(this).apply {
            text = "Başlamaq üçün video seç."
            textSize = 16f
            gravity = Gravity.CENTER
        }

        layout.addView(title)
        layout.addView(description)
        layout.addView(selectButton)
        layout.addView(compress360)
        layout.addView(compress480)
        layout.addView(progress)
        layout.addView(status)

        setContentView(layout)
    }

    private fun compressVideo(height: Int) {
        val uri = selectedVideo ?: return

        compress360.isEnabled = false
        compress480.isEnabled = false
        progress.progress = 0
        status.text = "Video hazırlanır..."

        Thread {
            try {
                val input = File(cacheDir, "input_video.mp4")
                val output = File(cacheDir, "compressed_video.mp4")

                contentResolver.openInputStream(uri).use { stream ->
                    if (stream == null) throw Exception("Video oxunmadı.")
                    FileOutputStream(input).use { out ->
                        stream.copyTo(out)
                    }
                }

                if (output.exists()) output.delete()

                val command =
                    "-y -i \"${input.absolutePath}\" " +
                    "-vf \"scale=-2:$height:flags=fast_bilinear\" " +
                    "-c:v mpeg4 -q:v 5 " +
                    "-c:a aac -b:a 96k " +
                    "-movflags +faststart " +
                    "\"${output.absolutePath}\""

                runOnUiThread {
                    status.text = "Video sıxılır..."
                }

                val session = FFmpegKit.execute(command)

                if (ReturnCode.isSuccess(session.returnCode)) {
                    saveVideo(output, height)
                    runOnUiThread {
                        progress.progress = 100
                        status.text = "Hazırdır! Video saxlanıldı."
                        Toast.makeText(
                            this,
                            "Video uğurla sıxıldı!",
                            Toast.LENGTH_LONG
                        ).show()
                        compress360.isEnabled = true
                        compress480.isEnabled = true
                    }
                } else {
                    throw Exception("Video sıxılmadı. FFmpeg xətası.")
                }

                input.delete()
                output.delete()

            } catch (e: Exception) {
                runOnUiThread {
                    status.text = "Xəta: ${e.message}"
                    compress360.isEnabled = true
                    compress480.isEnabled = true
                }
            }
        }.start()
    }

    private fun saveVideo(file: File, height: Int) {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "Video_${height}p_${System.currentTimeMillis()}.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(
                MediaStore.Video.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_MOVIES}/VideoCompressor"
            )
        }

        val uri = contentResolver.insert(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            values
        ) ?: throw Exception("Video saxlamaq mümkün olmadı.")

        try {
            contentResolver.openOutputStream(uri).use { stream ->
                if (stream == null) throw Exception("Yaddaşa yazmaq mümkün olmadı.")
                FileInputStream(file).use { input ->
                    input.copyTo(stream)
                }
            }
        } catch (e: Exception) {
            contentResolver.delete(uri, null, null)
            throw e
        }
    }
}
