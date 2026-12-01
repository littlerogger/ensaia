package app.stemlab

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import java.awt.Window

/** Paints the native Windows title bar in the app colours (Windows 11), keeping snap and resize. */
object DarkTitleBar {
    private interface Dwm : StdCallLibrary {
        fun DwmSetWindowAttribute(hwnd: WinDef.HWND, attr: Int, value: IntByReference, size: Int): Int
    }

    private val dwm: Dwm? by lazy { runCatching { Native.load("dwmapi", Dwm::class.java) }.getOrNull() }

    private const val USE_IMMERSIVE_DARK_MODE = 20
    private const val BORDER_COLOR = 34
    private const val CAPTION_COLOR = 35
    private const val TEXT_COLOR = 36

    /** COLORREF is 0x00BBGGRR. */
    private fun colorRef(rgb: Int) = ((rgb and 0xFF) shl 16) or (rgb and 0xFF00) or ((rgb shr 16) and 0xFF)

    fun apply(window: Window, caption: Int = 0x0E1013, text: Int = 0xFFFFFF) {
        val d = dwm ?: return
        val hwnd = WinDef.HWND(Pointer(Native.getWindowID(window)))
        fun set(attr: Int, v: Int) = runCatching { d.DwmSetWindowAttribute(hwnd, attr, IntByReference(v), 4) }
        set(USE_IMMERSIVE_DARK_MODE, 1) // Windows 10: at least a dark bar
        set(CAPTION_COLOR, colorRef(caption))
        set(BORDER_COLOR, colorRef(caption))
        set(TEXT_COLOR, colorRef(text))
    }
}
