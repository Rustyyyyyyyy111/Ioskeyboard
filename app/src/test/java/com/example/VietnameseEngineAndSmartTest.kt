package com.example

import com.example.data.prefs.VietnameseMethod
import com.example.engine.api.CompositionConfig
import com.example.engine.api.KeyCoordinate
import com.example.engine.api.SwipePoint
import com.example.engine.api.TextTokenizer
import com.example.engine.impl.GeometricSwipeDecoder
import com.example.engine.impl.LocalSuggestionEngine
import com.example.engine.impl.StatefulVietnameseEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.Normalizer

class VietnameseEngineAndSmartTest {

    private val engine = StatefulVietnameseEngine()
    private val suggestions = LocalSuggestionEngine()
    private val swipeDecoder = GeometricSwipeDecoder()

    private fun typeTelex(keys: String, modernTone: Boolean = true): String {
        val config = CompositionConfig(VietnameseMethod.TELEX, modernTone)
        var word = ""
        var raw = ""
        for (c in keys) {
            val res = engine.processChar(word, raw, c, config)
            word = res.composedText
            raw = res.rawKeystrokes
        }
        return word
    }

    private fun typeVni(keys: String, modernTone: Boolean = true): String {
        val config = CompositionConfig(VietnameseMethod.VNI, modernTone)
        var word = ""
        var raw = ""
        for (c in keys) {
            val res = engine.processChar(word, raw, c, config)
            word = res.composedText
            raw = res.rawKeystrokes
        }
        return word
    }

    private fun typeSentenceTelex(sentenceKeys: String, modernTone: Boolean = true): String {
        val out = StringBuilder()
        val config = CompositionConfig(VietnameseMethod.TELEX, modernTone)
        var word = ""
        var raw = ""
        for (c in sentenceKeys) {
            if (c.isWhitespace() || c in listOf(',', '.', '!', '?')) {
                if (word.isNotEmpty()) {
                    out.append(word)
                    word = ""
                    raw = ""
                }
                out.append(c)
            } else {
                val res = engine.processChar(word, raw, c, config)
                word = res.composedText
                raw = res.rawKeystrokes
            }
        }
        if (word.isNotEmpty()) out.append(word)
        return out.toString()
    }

    @Test
    fun `telex basic vowel shapes and đ`() {
        assertEquals("â", typeTelex("aa"))
        assertEquals("ă", typeTelex("aw"))
        assertEquals("ê", typeTelex("ee"))
        assertEquals("ô", typeTelex("oo"))
        assertEquals("ơ", typeTelex("ow"))
        assertEquals("ư", typeTelex("uw"))
        assertEquals("đ", typeTelex("dd"))
        assertEquals("đi", typeTelex("did"))
    }

    @Test
    fun `telex tones s f r x j and z removal`() {
        assertEquals("á", typeTelex("as"))
        assertEquals("à", typeTelex("af"))
        assertEquals("ả", typeTelex("ar"))
        assertEquals("ã", typeTelex("ax"))
        assertEquals("ạ", typeTelex("aj"))
        assertEquals("a", typeTelex("asz"))
    }

    @Test
    fun `vni conversions 1 to 9 and 0 removal`() {
        assertEquals("á", typeVni("a1"))
        assertEquals("à", typeVni("a2"))
        assertEquals("ả", typeVni("a3"))
        assertEquals("ã", typeVni("a4"))
        assertEquals("ạ", typeVni("a5"))
        assertEquals("a", typeVni("a10"))
        assertEquals("â", typeVni("a6"))
        assertEquals("ê", typeVni("e6"))
        assertEquals("ô", typeVni("o6"))
        assertEquals("ơ", typeVni("o7"))
        assertEquals("ư", typeVni("u7"))
        assertEquals("ă", typeVni("a8"))
        assertEquals("đ", typeVni("d9"))
    }

    @Test
    fun `vietnamese 30 plus expected output regression corpus`() {
        val telexCorpusModern = listOf(
            "hoaf" to "hoà",
            "thuyr" to "thuỷ",
            "khoer" to "khoẻ",
            "giuongwf" to "giường",
            "nguoiwf" to "người",
            "quyeenr" to "quyển",
            "chuyeenj" to "chuyện",
            "tieengs" to "tiếng",
            "truongwf" to "trường",
            "Nguyeenx" to "Nguyễn",
            "khuya" to "khuya",
            "khuyar" to "khuỷa",
            "quyeenf" to "quyền",
            "tuongwr" to "tưởng",
            "thuongw" to "thương",
            "nuocws" to "nước",
            "cuoocj" to "cuộc",
            "soongs" to "sống",
            "ddieenj" to "điện",
            "thoaij" to "thoại",
            "uwngs" to "ứng",
            "dungj" to "dụng",
            "baor" to "bảo",
            "maatj" to "mật",
            "hoanf" to "hoàn",
            "nghieeng" to "nghiêng",
            "tuyeetj" to "tuyệt",
            "vowis" to "với",
            "giowf" to "giờ",
            "gioiwf" to "giời",
            "chao" to "chao",
            "chaof" to "chào"
        )
        for ((input, expected) in telexCorpusModern) {
            val actual = typeTelex(input, modernTone = true)
            assertEquals("Failed Telex modern for '$input'", expected, actual)
            assertTrue("Expected NFC for '$actual'", Normalizer.isNormalized(actual, Normalizer.Form.NFC))
        }

        // Traditional tone placement checks
        assertEquals("hòa", typeTelex("hoaf", modernTone = false))
        assertEquals("thủy", typeTelex("thuyr", modernTone = false))
        assertEquals("khỏe", typeTelex("khoer", modernTone = false))

        // VNI equivalents
        assertEquals("giường", typeVni("giuong72"))
        assertEquals("người", typeVni("nguoi72"))
        assertEquals("tiếng", typeVni("tieng61"))
        assertEquals("Nguyễn", typeVni("Nguyen64"))
        assertEquals("trường", typeVni("truong72"))
        assertEquals("hoà", typeVni("hoa2", modernTone = true))
        assertEquals("hòa", typeVni("hoa2", modernTone = false))
    }

    @Test
    fun `uppercase preservation and nfc normalization`() {
        val nguyen = typeTelex("NGUYEENX")
        assertEquals("NGUYỄN", nguyen)
        assertTrue(Normalizer.isNormalized(nguyen, Normalizer.Form.NFC))
        assertEquals("Đ", typeTelex("Dd"))
        assertEquals("Â", typeTelex("Aa"))
    }

    @Test
    fun `escape repeated modifiers and mixed english vietnamese sentences`() {
        assertEquals("aa", typeTelex("aaa"))
        assertEquals("dd", typeTelex("ddd"))
        assertEquals("as", typeTelex("ass"))
        assertEquals("ow", typeTelex("oww"))
        assertEquals("uw", typeTelex("uww"))
        assertEquals("a6", typeVni("a66"))
        assertEquals("d9", typeVni("d99"))
        assertEquals("o7", typeVni("o77"))
        assertEquals("for", typeTelex("for"))
        assertEquals("work", typeTelex("work"))
        assertEquals("dark", typeTelex("dark"))
        assertEquals("add", typeTelex("add"))

        val mixed = typeSentenceTelex("Tooi ddang dungf keyboard Android, work raast toots!")
        assertEquals("Tôi đang dùng keyboard Android, work rất tốt!", mixed)
    }

    @Test
    fun `deferred telex modifiers after codas and english collision guard`() {
        // Delayed circumflex/horn/tone after valid Vietnamese codas
        assertEquals("toán", typeTelex("toans"))
        assertEquals("toán", typeTelex("toasn"))
        assertEquals("tiêng", typeTelex("tienge"))
        assertEquals("tiếng", typeTelex("tienges"))
        assertEquals("tiếng", typeTelex("tiesnge"))
        assertEquals("nghiêng", typeTelex("nghienge"))
        assertEquals("nghiềng", typeTelex("nghiengfe"))
        assertEquals("nghièng", typeTelex("nghiengf"))
        assertEquals("trường", typeTelex("truowfng"))
        assertEquals("trường", typeTelex("truongwf"))
        assertEquals("rượu", typeTelex("ruouwj"))
        assertEquals("khuỷu", typeTelex("khuyur"))
        assertEquals("quốc", typeTelex("quoocs"))
        assertEquals("hào", typeTelex("haof"))

        // Repeated escape after delayed/tone transform
        assertEquals("tienge", typeTelex("tiengee"))
        assertEquals("toas", typeTelex("toass"))
        assertEquals("chaof", typeTelex("chaoff"))

        // English words containing ee/oo/w/tone letters must remain untouched
        val englishSafe = listOf("data", "photo", "book", "good", "feel", "week", "meme", "gene", "cool")
        for (word in englishSafe) {
            assertEquals("English word '$word' must not transform", word, typeTelex(word))
        }
    }

    @Test
    fun `openkey modeled compound uo distinction and mixed english phonotactics`() {
        // Without coda or trailing i/u -> 'uơ' (plain u + horn o)
        assertEquals("huơ", typeTelex("huow"))
        assertEquals("thuở", typeTelex("thuowr"))
        assertEquals("quơ", typeTelex("quow"))
        assertEquals("quở", typeTelex("quowr"))

        // With coda or trailing i/u -> upgrades to 'ươ'
        assertEquals("nước", typeTelex("nuowcs"))
        assertEquals("được", typeTelex("dduowcj"))
        assertEquals("trường", typeTelex("truowfng"))
        assertEquals("thương", typeTelex("thuowng"))
        assertEquals("mười", typeTelex("muowif"))
        assertEquals("người", typeTelex("nguowif"))
        assertEquals("rượu", typeTelex("ruowuj"))
        assertEquals("hươu", typeTelex("huowu"))
        assertEquals("NGƯỜI", typeTelex("NGUOWIF"))
        assertEquals("ĐIỆN", typeTelex("DDIEENJ"))
        assertEquals("Trường", typeTelex("Truowfng"))

        // VNI uơ / ươ equivalents
        assertEquals("huơ", typeVni("huo7"))
        assertEquals("thuở", typeVni("thuo73"))
        assertEquals("nước", typeVni("nuo7c1"))

        // Repeated-w escape on uơ
        assertEquals("huow", typeTelex("huoww"))

        // English words with non-Vietnamese vowel clusters ('ea') must remain intact
        val extraEnglishSafe = listOf("dead", "read", "reads", "head", "please", "feature", "keyboard", "out", "our")
        for (word in extraEnglishSafe) {
            assertEquals("English word '$word' must stay untransformed", word, typeTelex(word))
        }
    }

    @Test
    fun `math evaluator evaluates trailing arithmetic expressions accurately`() {
        val m1 = com.example.engine.impl.MathEvaluator.evaluateTrailing("25*4")
        assertEquals("= 100", m1?.chipLabel)
        assertEquals(" = 100", m1?.insertText)

        val m2 = com.example.engine.impl.MathEvaluator.evaluateTrailing("Tong 25 + 15 =")
        assertEquals("40", m2?.chipLabel)
        assertEquals(" 40", m2?.insertText)

        val m3 = com.example.engine.impl.MathEvaluator.evaluateTrailing("(10+2)/3")
        assertEquals("4", m3?.formattedValue)

        val m4 = com.example.engine.impl.MathEvaluator.evaluateTrailing("100/8")
        assertEquals("12.5", m4?.formattedValue)

        assertNull(com.example.engine.impl.MathEvaluator.evaluateTrailing("2026"))
        assertNull(com.example.engine.impl.MathEvaluator.evaluateTrailing("10/0"))
    }

    @Test
    fun `backspace behavior inside composed word`() {
        val config = CompositionConfig(VietnameseMethod.TELEX, true)
        val word = typeTelex("tieengs")
        assertEquals("tiếng", word)
        val afterFirst = engine.processBackspace(word, "tieengs", config)
        assertEquals("tiến", afterFirst.composedText)
        val afterSecond = engine.processBackspace(afterFirst.composedText, afterFirst.rawKeystrokes, config)
        assertEquals("tiế", afterSecond.composedText)
    }

    @Test
    fun `emoji grapheme cluster deletion`() {
        val family = "hi 👨‍👩‍👧‍👦"
        assertEquals("hi ", TextTokenizer.dropLastGrapheme(family))
        val flag = "vn 🇻🇳"
        assertEquals("vn ", TextTokenizer.dropLastGrapheme(flag))
        val twoFlags = "🇺🇸🇻🇳"
        assertEquals("🇺🇸", TextTokenizer.dropLastGrapheme(twoFlags))
        val skinTone = "ok 👍🏽"
        assertEquals("ok ", TextTokenizer.dropLastGrapheme(skinTone))
        val heartVs = "love ❤️"
        assertEquals("love ", TextTokenizer.dropLastGrapheme(heartVs))
        val keycap = "num 1️⃣"
        assertEquals("num ", TextTokenizer.dropLastGrapheme(keycap))
    }

    @Test
    fun `prediction autocorrection and spell check suggestion`() {
        val viHits = suggestions.suggest("tieng", null, emptyMap(), 3)
        assertTrue(viHits.any { it.text == "tiếng" })

        val nextHits = suggestions.suggest("", "chào", emptyMap(), 3)
        assertTrue(nextHits.any { it.text == "bạn" })

        val learnedHits = suggestions.suggest("ku", null, mapOf("kubernetes" to 12), 3)
        assertEquals("kubernetes", learnedHits.first().text)

        val typo = suggestions.checkAutocorrect("teh", emptySet())
        assertEquals("the", typo.replacement)

        assertEquals("the", suggestions.spellCheckSuggestion("teh", emptySet()))
        assertEquals("tiếng", suggestions.spellCheckSuggestion("tieng", emptySet()))
        assertNull(suggestions.spellCheckSuggestion("keyboard", emptySet()))

        assertNull(suggestions.checkAutocorrect("Apple", emptySet()).replacement)
        assertNull(suggestions.checkAutocorrect("example.com", emptySet()).replacement)
        assertFalse(suggestions.checkAutocorrect("Apple", emptySet()).replacement != null)
    }

    @Test
    fun `geometric swipe decoder scores high confidence for clean path and low confidence for noisy path`() {
        val row1 = "qwertyuiop".mapIndexed { i, c -> KeyCoordinate(c, 50f + i * 100f, 50f) }
        val row2 = "asdfghjkl".mapIndexed { i, c -> KeyCoordinate(c, 95f + i * 100f, 150f) }
        val row3 = "zxcvbnm".mapIndexed { i, c -> KeyCoordinate(c, 195f + i * 100f, 250f) }
        val layout = row1 + row2 + row3
        val byChar = layout.associateBy { it.code }

        // Clean path for "hello"
        val cleanPath = mutableListOf<SwipePoint>()
        "hello".forEachIndexed { idx, ch ->
            val coord = byChar.getValue(ch)
            cleanPath.add(SwipePoint(coord.centerX, coord.centerY, idx * 40L))
            if (idx < "hello".lastIndex) {
                val next = byChar.getValue("hello"[idx + 1])
                cleanPath.add(SwipePoint((coord.centerX + next.centerX) / 2f, (coord.centerY + next.centerY) / 2f, idx * 40L + 20L))
            }
        }
        val cleanDecoded = swipeDecoder.decode(cleanPath, layout, 3)
        assertTrue(cleanDecoded.any { it.text == "hello" })
        assertTrue(
            "Clean swipe path should exceed auto-commit threshold",
            cleanDecoded.first().confidence >= GeometricSwipeDecoder.AUTO_COMMIT_CONFIDENCE_THRESHOLD
        )

        // Noisy / heavily skewed path starting near 'h' and ending near 'o' with large detour
        val hCoord = byChar.getValue('h')
        val oCoord = byChar.getValue('o')
        val noisyPath = listOf(
            SwipePoint(hCoord.centerX, hCoord.centerY, 0L),
            SwipePoint(50f, 450f, 30L),
            SwipePoint(900f, 480f, 60L),
            SwipePoint(120f, 420f, 90L),
            SwipePoint(oCoord.centerX, oCoord.centerY, 120L)
        )
        val noisyDecoded = swipeDecoder.decode(noisyPath, layout, 3)
        if (noisyDecoded.isNotEmpty()) {
            assertTrue(
                "Noisy path confidence (${noisyDecoded.first().confidence}) should stay below auto-commit threshold",
                noisyDecoded.first().confidence < GeometricSwipeDecoder.AUTO_COMMIT_CONFIDENCE_THRESHOLD
            )
        }
    }

    @Test
    fun `jvm benchmark rapid typing and continuous backspace throughput`() {
        val config = CompositionConfig(VietnameseMethod.TELEX, true)
        val sampleWord = "nguoiiwf"
        val iterations = 2000

        // Warmup JIT
        repeat(200) {
            var w = ""
            var r = ""
            for (c in sampleWord) {
                val res = engine.processChar(w, r, c, config)
                w = res.composedText
                r = res.rawKeystrokes
            }
        }

        val rt = Runtime.getRuntime()
        System.gc()
        val memBefore = rt.totalMemory() - rt.freeMemory()
        val t0 = System.nanoTime()

        repeat(iterations) {
            var w = ""
            var r = ""
            for (c in sampleWord) {
                val res = engine.processChar(w, r, c, config)
                w = res.composedText
                r = res.rawKeystrokes
            }
            while (w.isNotEmpty()) {
                val bs = engine.processBackspace(w, r, config)
                w = bs.composedText
                r = bs.rawKeystrokes
            }
        }

        val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
        val memAfter = rt.totalMemory() - rt.freeMemory()
        val deltaKb = ((memAfter - memBefore).coerceAtLeast(0L)) / 1024L

        println("JVM_BENCHMARK: $iterations cycles (char+backspace) elapsed=${"%.2f".format(elapsedMs)}ms, heapDelta=${deltaKb}KB")
        assertTrue("2000 full compose+backspace cycles should complete in under 2000ms on JVM", elapsedMs < 2000.0)
    }
}
