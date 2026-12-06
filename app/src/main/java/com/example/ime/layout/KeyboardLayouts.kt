package com.example.ime.layout

enum class KeyboardLayoutMode {
    QWERTY,
    NUMBERS,
    SYMBOLS,
    NUMERIC_PHONE,
    EMOJI
}

enum class FieldLayoutHint {
    STANDARD,
    EMAIL,
    URL,
    NUMBER,
    PHONE,
    SEARCH,
    PASSWORD
}

enum class ShiftState {
    OFF,
    SHIFTED,
    CAPS_LOCK
}

enum class KeyType {
    CHARACTER,
    SHIFT,
    BACKSPACE,
    MODE_NUMBERS,
    MODE_ALPHA,
    MODE_SYMBOLS,
    EMOJI,
    GLOBE,
    SPACE,
    ACTION
}

data class KeySpec(
    val label: String,
    val code: Char? = null,
    val outputText: String? = null,
    val type: KeyType = KeyType.CHARACTER,
    val weight: Float = 1.0f,
    val alternatives: List<String> = emptyList(),
    val isSpecialStyle: Boolean = type != KeyType.CHARACTER,
    val secondaryHint: String? = null
)

object KeyboardLayouts {

    private val SECONDARY_HINT_MAP: Map<Char, String> = mapOf(
        'q' to "1", 'w' to "2", 'e' to "3", 'r' to "4", 't' to "5",
        'y' to "6", 'u' to "7", 'i' to "8", 'o' to "9", 'p' to "0",
        'a' to "@", 's' to "#", 'd' to "$", 'f' to "_", 'g' to "&",
        'h' to "-", 'j' to "+", 'k' to "(", 'l' to ")",
        'z' to "*", 'x' to "\"", 'c' to "'", 'v' to ":", 'b' to ";",
        'n' to "!", 'm' to "?"
    )

    private val ALT_MAP: Map<Char, List<String>> = mapOf(
        'q' to listOf("1"),
        'w' to listOf("2"),
        'e' to listOf("3", "è", "é", "ẻ", "ẽ", "ẹ", "ê"),
        'r' to listOf("4"),
        't' to listOf("5"),
        'y' to listOf("6", "ỳ", "ý", "ỷ", "ỹ", "ỵ"),
        'u' to listOf("7", "ù", "ú", "ủ", "ũ", "ụ", "ư"),
        'i' to listOf("8", "ì", "í", "ỉ", "ĩ", "ị"),
        'o' to listOf("9", "ò", "ó", "ỏ", "õ", "ọ", "ô", "ơ"),
        'p' to listOf("0"),
        'a' to listOf("à", "á", "ả", "ã", "ạ", "ă", "â"),
        'd' to listOf("đ"),
        'c' to listOf("ç"),
        'n' to listOf("ñ"),
        's' to listOf("ß", "$"),
        '0' to listOf("°", "⁰"),
        '-' to listOf("–", "—", "•"),
        '/' to listOf("\\"),
        '$' to listOf("₫", "€", "£", "¥", "¢"),
        '&' to listOf("§"),
        '"' to listOf("“", "”", "«", "»"),
        ',' to listOf(";", ":", "\"", "'", "-", "!"),
        '.' to listOf("?", "!", ",", "'", "-", ":", "…"),
        '?' to listOf("¿"),
        '!' to listOf("¡"),
        '\'' to listOf("‘", "’", "`")
    )

    private fun charKey(
        c: Char,
        weight: Float = 1.0f,
        alternatives: List<String> = ALT_MAP[c.lowercaseChar()].orEmpty(),
        secondaryHint: String? = SECONDARY_HINT_MAP[c.lowercaseChar()]
    ): KeySpec =
        KeySpec(
            label = c.toString(),
            code = c,
            outputText = c.toString(),
            type = KeyType.CHARACTER,
            weight = weight,
            alternatives = alternatives,
            isSpecialStyle = false,
            secondaryHint = secondaryHint
        )

    private val numberRow: List<KeySpec> = ('1'..'9').map { charKey(it) } + charKey('0')

    fun buildRows(
        mode: KeyboardLayoutMode,
        fieldHint: FieldLayoutHint,
        showNumberRow: Boolean,
        actionLabel: String,
        spaceLabel: String,
        showGlobeKey: Boolean = true
    ): List<List<KeySpec>> {
        return when (mode) {
            KeyboardLayoutMode.QWERTY -> buildQwertyRows(
                fieldHint = fieldHint,
                showNumberRow = showNumberRow,
                actionLabel = actionLabel,
                spaceLabel = spaceLabel,
                showGlobeKey = showGlobeKey
            )
            KeyboardLayoutMode.NUMBERS -> buildNumbersRows(actionLabel, spaceLabel)
            KeyboardLayoutMode.SYMBOLS -> buildSymbolsRows(actionLabel, spaceLabel)
            KeyboardLayoutMode.NUMERIC_PHONE -> buildNumericPhoneRows(fieldHint == FieldLayoutHint.PHONE, actionLabel)
            KeyboardLayoutMode.EMOJI -> emptyList()
        }
    }

    private fun buildQwertyRows(
        fieldHint: FieldLayoutHint,
        showNumberRow: Boolean,
        actionLabel: String,
        spaceLabel: String,
        showGlobeKey: Boolean
    ): List<List<KeySpec>> {
        val rows = mutableListOf<List<KeySpec>>()
        if (showNumberRow) {
            rows.add(numberRow)
        }
        rows.add("qwertyuiop".map { charKey(it) })
        rows.add("asdfghjkl".map { charKey(it) })
        rows.add(
            buildList {
                add(KeySpec("shift", type = KeyType.SHIFT, weight = 1.45f))
                "zxcvbnm".forEach { add(charKey(it)) }
                add(KeySpec("backspace", type = KeyType.BACKSPACE, weight = 1.45f))
            }
        )

        val bottomRow = mutableListOf<KeySpec>()
        bottomRow.add(KeySpec("?123", type = KeyType.MODE_NUMBERS, weight = 1.3f))
        bottomRow.add(charKey(',', weight = 0.85f))
        bottomRow.add(KeySpec("emoji", type = KeyType.EMOJI, weight = 0.9f))
        if (showGlobeKey) {
            bottomRow.add(KeySpec("globe", type = KeyType.GLOBE, weight = 0.9f))
        }

        when (fieldHint) {
            FieldLayoutHint.EMAIL -> {
                bottomRow.add(KeySpec(spaceLabel, type = KeyType.SPACE, weight = 2.45f, isSpecialStyle = false))
                bottomRow.add(charKey('@', weight = 0.85f))
                bottomRow.add(charKey('.', weight = 0.85f))
            }
            FieldLayoutHint.URL -> {
                bottomRow.add(KeySpec(spaceLabel, type = KeyType.SPACE, weight = 2.45f, isSpecialStyle = false))
                bottomRow.add(charKey('/', weight = 0.85f))
                bottomRow.add(charKey('.', weight = 0.85f))
            }
            else -> {
                bottomRow.add(KeySpec(spaceLabel, type = KeyType.SPACE, weight = 3.5f, isSpecialStyle = false))
                bottomRow.add(charKey('.', weight = 0.85f))
            }
        }
        bottomRow.add(KeySpec(actionLabel, type = KeyType.ACTION, weight = 1.4f))
        rows.add(bottomRow)
        return rows
    }

    private fun buildNumbersRows(actionLabel: String, spaceLabel: String): List<List<KeySpec>> {
        val r1 = "1234567890".map { charKey(it) }
        val r2 = listOf('-', '/', ':', ';', '(', ')', '$', '&', '@', '"').map { charKey(it) }
        val r3 = buildList {
            add(KeySpec("#+=", type = KeyType.MODE_SYMBOLS, weight = 1.45f))
            listOf('.', ',', '?', '!', '\'').forEach { add(charKey(it, weight = 1.25f)) }
            add(KeySpec("backspace", type = KeyType.BACKSPACE, weight = 1.45f))
        }
        val r4 = listOf(
            KeySpec("ABC", type = KeyType.MODE_ALPHA, weight = 1.5f),
            KeySpec("emoji", type = KeyType.EMOJI, weight = 1.15f),
            KeySpec(spaceLabel, type = KeyType.SPACE, weight = 4.6f, isSpecialStyle = false),
            KeySpec(actionLabel, type = KeyType.ACTION, weight = 1.85f)
        )
        return listOf(r1, r2, r3, r4)
    }

    private fun buildSymbolsRows(actionLabel: String, spaceLabel: String): List<List<KeySpec>> {
        val r1 = listOf('[', ']', '{', '}', '#', '%', '^', '*', '+', '=').map { charKey(it) }
        val r2 = listOf('_', '\\', '|', '~', '<', '>', '€', '£', '¥', '•').map { charKey(it) }
        val r3 = buildList {
            add(KeySpec("123", type = KeyType.MODE_NUMBERS, weight = 1.45f))
            listOf('.', ',', '?', '!', '\'').forEach { add(charKey(it, weight = 1.25f)) }
            add(KeySpec("backspace", type = KeyType.BACKSPACE, weight = 1.45f))
        }
        val r4 = listOf(
            KeySpec("ABC", type = KeyType.MODE_ALPHA, weight = 1.5f),
            KeySpec("emoji", type = KeyType.EMOJI, weight = 1.15f),
            KeySpec(spaceLabel, type = KeyType.SPACE, weight = 4.6f, isSpecialStyle = false),
            KeySpec(actionLabel, type = KeyType.ACTION, weight = 1.85f)
        )
        return listOf(r1, r2, r3, r4)
    }

    private fun buildNumericPhoneRows(isPhone: Boolean, actionLabel: String): List<List<KeySpec>> {
        val r1 = listOf('1', '2', '3').map { charKey(it) } + KeySpec("-", outputText = "-", code = '-', weight = 0.8f, isSpecialStyle = true)
        val r2 = listOf('4', '5', '6').map { charKey(it) } + KeySpec(" ", outputText = " ", code = ' ', weight = 0.8f, isSpecialStyle = true)
        val r3 = listOf('7', '8', '9').map { charKey(it) } + KeySpec("backspace", type = KeyType.BACKSPACE, weight = 0.8f)
        val bottomLeft = if (isPhone) charKey('*') else charKey('.')
        val bottomRight = if (isPhone) charKey('#') else charKey(',')
        val r4 = listOf(
            bottomLeft,
            charKey('0', alternatives = listOf("+")),
            bottomRight,
            KeySpec(actionLabel, type = KeyType.ACTION, weight = 0.8f)
        )
        return listOf(r1, r2, r3, r4)
    }
}
