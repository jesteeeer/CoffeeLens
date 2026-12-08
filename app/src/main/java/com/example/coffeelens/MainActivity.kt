package com.example.coffeelens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

class MainActivity : AppCompatActivity() {

    private lateinit var interpreter: Interpreter

    private lateinit var coffeeImage: ImageView
    private lateinit var cameraButton: View
    private lateinit var galleryButton: View
    private lateinit var detectButton: Button
    private lateinit var resultText: TextView
    private lateinit var placeholderText: TextView

    private var selectedBitmap: Bitmap? = null

    private val imageSize = 224

    private val labels = arrayOf(
        "Dark Roast",
        "Green Bean",
        "Light Roast",
        "Medium Roast"
    )

    private val galleryLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            uri?.let { loadGalleryImage(it) }
        }

    private val cameraLauncher =
        registerForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
            if (bitmap != null) {
                selectedBitmap = bitmap
                coffeeImage.setImageBitmap(bitmap)
                placeholderText.visibility = View.GONE
                resultText.text = "Image captured successfully."
            } else {
                resultText.text = "Camera cancelled."
            }
        }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                cameraLauncher.launch(null)
            } else {
                Toast.makeText(this, "Camera permission denied.", Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Top bar styling
        supportActionBar?.hide()
        window.statusBarColor = Color.parseColor("#EFE0D1")
        WindowCompat.getInsetsController(window, window.decorView)
            .isAppearanceLightStatusBars = true

        // Connect views
        coffeeImage = findViewById(R.id.coffeeImage)
        placeholderText = findViewById(R.id.placeholderText)
        cameraButton = findViewById(R.id.cameraButton)
        galleryButton = findViewById(R.id.galleryButton)
        detectButton = findViewById(R.id.detectButton)
        resultText = findViewById(R.id.resultText)

        // Make the photo circular
        findViewById<View>(R.id.imageFrame).clipToOutline = true

        // Load the model
        try {
            interpreter = Interpreter(loadModel())
            resultText.text = "Results will appear here."
        } catch (e: Exception) {
            resultText.text = "Model Error:\n${e.message}"
        }

        // Navbar
        galleryButton.setOnClickListener {
            galleryLauncher.launch("image/*")
        }

        cameraButton.setOnClickListener {
            openCamera()
        }

        findViewById<View>(R.id.guideButton)?.setOnClickListener {
            startActivity(Intent(this, GuideActivity::class.java))
        }

        // Identify button
        detectButton.setOnClickListener {
            val bitmap = selectedBitmap
            if (bitmap == null) {
                resultText.text = "Please choose or capture an image."
            } else {
                classify(bitmap)
            }
        }
    }

    private fun openCamera() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED
        ) {
            cameraLauncher.launch(null)
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun loadGalleryImage(uri: Uri) {
        try {
            // Read the image size first
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }

            // Scale down large photos
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1024) {
                sample *= 2
            }

            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, options)
            }

            if (bitmap == null) {
                resultText.text = "Could not open that image."
                return
            }

            selectedBitmap = bitmap
            coffeeImage.setImageBitmap(bitmap)
            placeholderText.visibility = View.GONE
            resultText.text = "Image selected successfully."

        } catch (e: Exception) {
            resultText.text = "Image Error: ${e.message}"
        }
    }

    private fun classify(bitmap: Bitmap) {
        if (!::interpreter.isInitialized) {
            resultText.text = "Model not loaded. Check coffee_model.tflite."
            return
        }

        val resized = Bitmap.createScaledBitmap(bitmap, imageSize, imageSize, true)
        val input = convertBitmap(resized)
        val output = Array(1) { FloatArray(labels.size) }

        interpreter.run(input, output)

        val probabilities = output[0]
        var maxIndex = 0

        for (i in probabilities.indices) {
            if (probabilities[i] > probabilities[maxIndex]) {
                maxIndex = i
            }
        }

        val confidence = probabilities[maxIndex] * 100

        if (confidence < 80f) {
            resultText.text =
                "Unknown coffee bean.\nPlease capture a clearer coffee bean image."
            return
        }

        resultText.text =
            "Prediction: ${labels[maxIndex]}\n" +
                    "Confidence: ${String.format("%.2f", confidence)}%"
    }

    private fun convertBitmap(bitmap: Bitmap): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(4 * imageSize * imageSize * 3)
        buffer.order(ByteOrder.nativeOrder())

        val pixels = IntArray(imageSize * imageSize)
        bitmap.getPixels(pixels, 0, imageSize, 0, 0, imageSize, imageSize)

        for (pixel in pixels) {
            buffer.putFloat(((pixel shr 16) and 0xFF) / 255f)
            buffer.putFloat(((pixel shr 8) and 0xFF) / 255f)
            buffer.putFloat((pixel and 0xFF) / 255f)
        }

        buffer.rewind()
        return buffer
    }

    private fun loadModel(): ByteBuffer {
        assets.openFd("coffee_model.tflite").use { fileDescriptor ->
            FileInputStream(fileDescriptor.fileDescriptor).use { inputStream ->
                return inputStream.channel.map(
                    FileChannel.MapMode.READ_ONLY,
                    fileDescriptor.startOffset,
                    fileDescriptor.declaredLength
                )
            }
        }
    }

    override fun onDestroy() {
        if (::interpreter.isInitialized) {
            interpreter.close()
        }
        super.onDestroy()
    }
}