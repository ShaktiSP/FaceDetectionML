package com.example.facedetectionml

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.*
import android.os.Bundle
import android.view.Surface
import android.widget.Button
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.io.File
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var previewView: PreviewView
    private lateinit var faceOverlayView: FaceOverlayView
    private lateinit var capturedImageView: ImageView
    private lateinit var captureButton: Button

    private lateinit var imageCapture: ImageCapture
    private var lastFaces: List<com.google.mlkit.vision.face.Face> = emptyList()
    private var lastImageWidth = 0
    private var lastImageHeight = 0
    private var lastRotation = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        previewView = findViewById(R.id.previewView)
        faceOverlayView = findViewById(R.id.faceOverlayView)
        capturedImageView = findViewById(R.id.capturedImageView)
        captureButton = findViewById(R.id.btnCapture)

        captureButton.setOnClickListener { captureImage() }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED
        ) startCamera()
        else ActivityCompat.requestPermissions(
            this,
            arrayOf(Manifest.permission.CAMERA),
            101
        )
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }

            imageCapture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .setTargetRotation(Surface.ROTATION_0)
                .build()

            val imageAnalysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()

            imageAnalysis.setAnalyzer(
                Executors.newSingleThreadExecutor(),
                FaceAnalyzer { faces, imageProxy ->
                    runOnUiThread {
                        lastFaces = faces
                        lastImageWidth = imageProxy.width
                        lastImageHeight = imageProxy.height
                        lastRotation = imageProxy.imageInfo.rotationDegrees

                        faceOverlayView.setResults(
                            faces,
                            imageProxy.width,
                            imageProxy.height,
                            imageProxy.imageInfo.rotationDegrees,
                            isFrontCamera = true
                        )
                    }
                    imageProxy.close()
                }
            )

            cameraProvider.unbindAll()
            cameraProvider.bindToLifecycle(
                this,
                CameraSelector.DEFAULT_FRONT_CAMERA,
                preview,
                imageAnalysis,
                imageCapture
            )
        }, ContextCompat.getMainExecutor(this))
    }

    private fun captureImage() {
        val file = File(cacheDir, "captured.jpg")
        val outputOptions = ImageCapture.OutputFileOptions.Builder(file).build()

        imageCapture.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    var bitmap = BitmapFactory.decodeFile(file.absolutePath)

                    // Rotate to portrait
                    bitmap = rotateBitmap(bitmap, lastRotation)

                    // Mirror for front camera
                    bitmap = mirrorBitmapForFrontCamera(bitmap)

                    // Draw face overlay with same coordinate logic as preview
                    bitmap = drawFaceOverlayOnBitmap(bitmap, lastFaces, lastImageWidth, lastImageHeight, lastRotation)

                    capturedImageView.setImageBitmap(bitmap)
                    capturedImageView.visibility = ImageView.VISIBLE
                    previewView.visibility = PreviewView.GONE
                    faceOverlayView.visibility = ImageView.GONE
                    captureButton.visibility = Button.GONE
                }

                override fun onError(exception: ImageCaptureException) {
                    exception.printStackTrace()
                }
            }
        )
    }

    private fun rotateBitmap(bitmap: Bitmap, rotation: Int): Bitmap {
        if (rotation == 0) return bitmap
        val matrix = Matrix()
        matrix.postRotate(rotation.toFloat())
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun mirrorBitmapForFrontCamera(bitmap: Bitmap): Bitmap {
        val matrix = Matrix()
        matrix.postScale(-1f, 1f, bitmap.width / 2f, bitmap.height / 2f)
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun drawFaceOverlayOnBitmap(
        bitmap: Bitmap,
        faces: List<com.google.mlkit.vision.face.Face>,
        imageWidth: Int,
        imageHeight: Int,
        rotation: Int
    ): Bitmap {
        val mutableBitmap = bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(mutableBitmap)
        val paint = Paint().apply {
            color = Color.CYAN
            style = Paint.Style.FILL
            isAntiAlias = true
        }

        val imgW: Float
        val imgH: Float
        if (rotation == 90 || rotation == 270) {
            imgW = imageHeight.toFloat()
            imgH = imageWidth.toFloat()
        } else {
            imgW = imageWidth.toFloat()
            imgH = imageHeight.toFloat()
        }

        val scale = minOf(bitmap.width / imgW, bitmap.height / imgH)
        val dx = (bitmap.width - imgW * scale) / 2f
        val dy = (bitmap.height - imgH * scale) / 2f

        faces.forEach { face ->
            val contourTypes = listOf(
                com.google.mlkit.vision.face.FaceContour.FACE,
                com.google.mlkit.vision.face.FaceContour.LEFT_EYE,
                com.google.mlkit.vision.face.FaceContour.RIGHT_EYE,
                com.google.mlkit.vision.face.FaceContour.NOSE_BRIDGE,
                com.google.mlkit.vision.face.FaceContour.NOSE_BOTTOM,
                com.google.mlkit.vision.face.FaceContour.UPPER_LIP_TOP,
                com.google.mlkit.vision.face.FaceContour.UPPER_LIP_BOTTOM,
                com.google.mlkit.vision.face.FaceContour.LOWER_LIP_TOP,
                com.google.mlkit.vision.face.FaceContour.LOWER_LIP_BOTTOM
            )

            contourTypes.forEach { type ->
                val contour = face.getContour(type) ?: return@forEach
                contour.points.forEach { point ->
                    var x = point.x * scale + dx
                    val y = point.y * scale + dy
                    x = bitmap.width - x // Mirror front camera
                    canvas.drawCircle(x, y, 4f, paint)
                }
            }
        }

        return mutableBitmap
    }
}
