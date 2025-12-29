package com.example.facedetectionml

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceContour

class FaceOverlayView(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {

    private val dotPaint = Paint().apply {
        color = Color.CYAN
        style = Paint.Style.FILL
        isAntiAlias = true
    }
    private var faces: List<Face> = emptyList()
    private var imageWidth = 0
    private var imageHeight = 0
    private var rotation = 0
    private var isFrontCamera = true

    fun setResults(
        faces: List<Face>,
        imageWidth: Int,
        imageHeight: Int,
        rotation: Int,
        isFrontCamera: Boolean
    ) {
        this.faces = faces
        this.imageWidth = imageWidth
        this.imageHeight = imageHeight
        this.rotation = rotation
        this.isFrontCamera = isFrontCamera
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (faces.isEmpty()) return

        val viewW = width.toFloat()
        val viewH = height.toFloat()

        val imgW: Float
        val imgH: Float
        if (rotation == 90 || rotation == 270) {
            imgW = imageHeight.toFloat()
            imgH = imageWidth.toFloat()
        } else {
            imgW = imageWidth.toFloat()
            imgH = imageHeight.toFloat()
        }

        val scale = minOf(viewW / imgW, viewH / imgH)
        val dx = (viewW - imgW * scale) / 2f
        val dy = (viewH - imgH * scale) / 2f

        faces.forEach { face ->
            drawMesh(face, canvas, scale, dx, dy)
        }
    }

    private fun drawMesh(face: Face, canvas: Canvas, scale: Float, dx: Float, dy: Float) {
        val contourTypes = listOf(
            FaceContour.FACE,
            FaceContour.LEFT_EYE,
            FaceContour.RIGHT_EYE,
            FaceContour.NOSE_BRIDGE,
            FaceContour.NOSE_BOTTOM,
            FaceContour.UPPER_LIP_TOP,
            FaceContour.UPPER_LIP_BOTTOM,
            FaceContour.LOWER_LIP_TOP,
            FaceContour.LOWER_LIP_BOTTOM
        )

        contourTypes.forEach { type ->
            val contour = face.getContour(type) ?: return@forEach
            contour.points.forEach { point ->
                var x = point.x * scale + dx
                val y = point.y * scale + dy

                // Mirror for front camera
                if (isFrontCamera) x = width - x

                canvas.drawCircle(x, y, 4f, dotPaint)
            }
        }
    }
}
