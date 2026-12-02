package app.fluffy.ui.util

import androidx.compose.ui.graphics.ColorMatrix

object PdfColorMatrix {
    fun forMode(mode: PdfColorMode): ColorMatrix? = when (mode) {
        PdfColorMode.LIGHT -> null
        PdfColorMode.SEPIA -> PdfDarkMode.colorMatrix
        PdfColorMode.COLOR_PRESERVING -> PdfDarkMode.colorPreservingMatrix
    }
}
