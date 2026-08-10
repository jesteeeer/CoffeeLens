package com.example.coffeelens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

class MainActivity : AppCompatActivity() {

    private lateinit var interpreter: Interpreter

    private lateinit var coffeeImage: ImageView
    private lateinit var cameraButton: Button
    private lateinit var galleryButton: Button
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
        registerForActivityResult(
            ActivityResultContracts.GetContent()
        ) { uri: Uri? ->

            uri?.let {
                loadGalleryImage(it)
            }
        }

    private val cameraLauncher =
        registerForActivityResult(
            ActivityResultContracts.TakePicturePreview()
        ) { bitmap ->

            if (bitmap != null) {

                selectedBitmap = bitmap

                coffeeImage.setImageBitmap(bitmap)

                placeholderText.visibility = View.GONE

                resultText.text =
                    "Image captured successfully."

            } else {

                resultText.text =
                    "Camera cancelled."
            }
        }

    private val permissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->

            if (granted) {

                cameraLauncher.launch(null)

            } else {

                Toast.makeText(
                    this,
                    "Camera permission denied.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_main)

        coffeeImage = findViewById(R.id.coffeeImage)
        placeholderText = findViewById(R.id.placeholderText)
        cameraButton = findViewById(R.id.cameraButton)
        galleryButton = findViewById(R.id.galleryButton)
        detectButton = findViewById(R.id.detectButton)
        resultText = findViewById(R.id.resultText)

        try {

            interpreter =
                Interpreter(loadModel())

            resultText.text =
                "Results will appear here."

        } catch (e: Exception) {

            resultText.text =
                "Model Error:\n${e.message}"
        }

        galleryButton.setOnClickListener {

            galleryLauncher.launch("image/*")
        }

        cameraButton.setOnClickListener {

            openCamera()
        }

        detectButton.setOnClickListener {

            val bitmap = selectedBitmap

            if (bitmap == null) {

                resultText.text =
                    "Please choose or capture an image."

            } else {

                classify(bitmap)
            }
        }
    }


    private fun openCamera() {

        if (

            ContextCompat.checkSelfPermission(

                this,

                Manifest.permission.CAMERA

            )

            == PackageManager.PERMISSION_GRANTED

        ) {

            cameraLauncher.launch(null)

        } else {

            permissionLauncher.launch(

                Manifest.permission.CAMERA

            )
        }
    }

    private fun loadGalleryImage(uri: Uri) {

        try {

            contentResolver.openInputStream(uri).use {

                val bitmap =
                    BitmapFactory.decodeStream(it)

                selectedBitmap = bitmap

                coffeeImage.setImageBitmap(bitmap)

                placeholderText.visibility = View.GONE

                resultText.text =
                    "Image selected successfully."
            }

        } catch (e: Exception) {

            resultText.text =
                e.message
        }
    }


    private fun classify(bitmap: Bitmap) {

        val resized = Bitmap.createScaledBitmap(

            bitmap,

            imageSize,

            imageSize,

            true

        )

        val input = convertBitmap(resized)

        val output = Array(1) {

            FloatArray(labels.size)

        }

        interpreter.run(input, output)

        val probabilities = output[0]

        var maxIndex = 0

        for (i in probabilities.indices) {

            if (

                probabilities[i]

                >

                probabilities[maxIndex]

            ) {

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

        val buffer = ByteBuffer.allocateDirect(

            4 * imageSize * imageSize * 3

        )

        buffer.order(

            ByteOrder.nativeOrder()

        )

        val pixels =

            IntArray(imageSize * imageSize)

        bitmap.getPixels(

            pixels,

            0,

            imageSize,

            0,

            0,

            imageSize,

            imageSize

        )

        for (pixel in pixels) {

            buffer.putFloat(

                ((pixel shr 16) and 0xFF) / 255f
            )

            buffer.putFloat(

                ((pixel shr 8) and 0xFF) / 255f
            )

            buffer.putFloat(

                (pixel and 0xFF) / 255f
            )
        }

        buffer.rewind()

        return buffer
    }

    private fun loadModel(): ByteBuffer {

        val fileDescriptor =

            assets.openFd("coffee_model.tflite")

        val inputStream =

            FileInputStream(

                fileDescriptor.fileDescriptor

            )

        val channel =

            inputStream.channel

        return channel.map(

            FileChannel.MapMode.READ_ONLY,

            fileDescriptor.startOffset,

            fileDescriptor.declaredLength

        )
    }

    override fun onDestroy() {

        if (::interpreter.isInitialized) {

            interpreter.close()
        }

        super.onDestroy()
    }

}