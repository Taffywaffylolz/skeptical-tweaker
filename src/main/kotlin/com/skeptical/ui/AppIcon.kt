package com.skeptical.ui

import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import java.awt.Color
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.geom.RoundRectangle2D
import java.awt.image.BufferedImage
import javax.imageio.ImageIO

/**
 * App logo loaded from bundled resources (the user's "SKEPTICAL CHEATS" mark):
 *  - [painter]: square app icon used for the window/taskbar icon and small brand spots.
 *  - [logo]: wide wordmark used on the sign-in panel and boot splash.
 */
object AppIcon {
    private fun load(path: String): ImageBitmap? = try {
        AppIcon::class.java.getResourceAsStream(path)?.use { ImageIO.read(it) }?.toComposeImageBitmap()
    } catch (_: Throwable) {
        null
    }

    private val iconBitmap: ImageBitmap? by lazy { load("/com/skeptical/icon.png") }
    private val logoBitmap: ImageBitmap? by lazy { load("/com/skeptical/logo.png") }

    val painter: Painter by lazy {
        iconBitmap?.let { BitmapPainter(it, filterQuality = FilterQuality.High) } ?: fallbackPainter()
    }

    /** Wide "SKEPTICAL CHEATS" wordmark. */
    val logo: Painter by lazy {
        logoBitmap?.let { BitmapPainter(it, filterQuality = FilterQuality.High) } ?: painter
    }

    /** Drawn tile used only if the bundled PNG resources are missing. */
    private fun fallbackPainter(): Painter {
        val size = 128
        val img = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.clip = RoundRectangle2D.Float(4f, 4f, size - 8f, size - 8f, 30f, 30f)
        g.paint = GradientPaint(0f, 0f, Color(0x7C, 0x3A, 0xED), size.toFloat(), size.toFloat(), Color(0xC0, 0x84, 0xFC))
        g.fillRect(0, 0, size, size)
        g.color = Color(255, 255, 255, 235)
        g.font = java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.BOLD, 78)
        g.drawString("S", 42, 92)
        g.dispose()
        return BitmapPainter(img.toComposeImageBitmap())
    }
}
