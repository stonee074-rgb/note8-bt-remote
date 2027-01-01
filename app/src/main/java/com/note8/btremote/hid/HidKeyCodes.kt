package com.note8.btremote.hid

object HidKeyCodes {
    const val MOD_NONE: Byte = 0x00
    const val MOD_LCTRL: Byte = 0x01
    const val MOD_LSHIFT: Byte = 0x02
    const val MOD_LALT: Byte = 0x04
    const val MOD_LGUI: Byte = 0x08

    const val KEY_ENTER: Byte = 0x28
    const val KEY_ESC: Byte = 0x29
    const val KEY_BACKSPACE: Byte = 0x2A
    const val KEY_TAB: Byte = 0x2B
    const val KEY_SPACE: Byte = 0x2C

    // Consumer Control Usage IDs (16-bit little-endian)
    const val MEDIA_NEXT: Int = 0x00B5
    const val MEDIA_PREV: Int = 0x00B6
    const val MEDIA_STOP: Int = 0x00B7
    const val MEDIA_PLAY_PAUSE: Int = 0x00CD
    const val MEDIA_MUTE: Int = 0x00E2
    const val MEDIA_VOL_UP: Int = 0x00E9
    const val MEDIA_VOL_DOWN: Int = 0x00EA

    data class KeyStroke(val modifier: Byte, val keyCode: Byte)

    fun fromChar(c: Char): KeyStroke? = when (c) {
        in 'a'..'z' -> KeyStroke(MOD_NONE, (0x04 + (c - 'a')).toByte())
        in 'A'..'Z' -> KeyStroke(MOD_LSHIFT, (0x04 + (c - 'A')).toByte())
        in '1'..'9' -> KeyStroke(MOD_NONE, (0x1E + (c - '1')).toByte())
        '0' -> KeyStroke(MOD_NONE, 0x27)
        '\n' -> KeyStroke(MOD_NONE, KEY_ENTER)
        '\t' -> KeyStroke(MOD_NONE, KEY_TAB)
        ' ' -> KeyStroke(MOD_NONE, KEY_SPACE)
        '-' -> KeyStroke(MOD_NONE, 0x2D)
        '_' -> KeyStroke(MOD_LSHIFT, 0x2D)
        '=' -> KeyStroke(MOD_NONE, 0x2E)
        '+' -> KeyStroke(MOD_LSHIFT, 0x2E)
        '[' -> KeyStroke(MOD_NONE, 0x2F)
        '{' -> KeyStroke(MOD_LSHIFT, 0x2F)
        ']' -> KeyStroke(MOD_NONE, 0x30)
        '}' -> KeyStroke(MOD_LSHIFT, 0x30)
        '\\' -> KeyStroke(MOD_NONE, 0x31)
        '|' -> KeyStroke(MOD_LSHIFT, 0x31)
        ';' -> KeyStroke(MOD_NONE, 0x33)
        ':' -> KeyStroke(MOD_LSHIFT, 0x33)
        '\'' -> KeyStroke(MOD_NONE, 0x34)
        '"' -> KeyStroke(MOD_LSHIFT, 0x34)
        '`' -> KeyStroke(MOD_NONE, 0x35)
        '~' -> KeyStroke(MOD_LSHIFT, 0x35)
        ',' -> KeyStroke(MOD_NONE, 0x36)
        '<' -> KeyStroke(MOD_LSHIFT, 0x36)
        '.' -> KeyStroke(MOD_NONE, 0x37)
        '>' -> KeyStroke(MOD_LSHIFT, 0x37)
        '/' -> KeyStroke(MOD_NONE, 0x38)
        '?' -> KeyStroke(MOD_LSHIFT, 0x38)
        '!' -> KeyStroke(MOD_LSHIFT, 0x1E)
        '@' -> KeyStroke(MOD_LSHIFT, 0x1F)
        '#' -> KeyStroke(MOD_LSHIFT, 0x20)
        '$' -> KeyStroke(MOD_LSHIFT, 0x21)
        '%' -> KeyStroke(MOD_LSHIFT, 0x22)
        '^' -> KeyStroke(MOD_LSHIFT, 0x23)
        '&' -> KeyStroke(MOD_LSHIFT, 0x24)
        '*' -> KeyStroke(MOD_LSHIFT, 0x25)
        '(' -> KeyStroke(MOD_LSHIFT, 0x26)
        ')' -> KeyStroke(MOD_LSHIFT, 0x27)
        else -> null
    }
}
