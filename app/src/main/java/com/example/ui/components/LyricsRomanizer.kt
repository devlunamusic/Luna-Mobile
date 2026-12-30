package com.example.ui.components

/**
 * Lightweight, offline-safe Unicode romanizer for Japanese Kana (Hiragana/Katakana),
 * Korean Hangul syllable blocks, Chinese (Mandarin Pinyin for CJK characters),
 * Hindi (Devanagari), and Tamil. Returns null when a line has no matching enabled script.
 */
object LyricsRomanizer {

    fun romanizeIfEnabled(
        text: String,
        romanizeJapanese: Boolean,
        romanizeKorean: Boolean,
        romanizeChinese: Boolean = false,
        romanizeHindi: Boolean = false,
        romanizeTamil: Boolean = false,
    ): String? {
        if (text.isBlank()) return null

        val lineHasKana = text.any { isJapaneseKana(it) }
        val shouldJapanese = romanizeJapanese && lineHasKana
        val shouldKorean = romanizeKorean && text.any { isHangulSyllable(it) }
        val shouldChinese = romanizeChinese && text.any { isCjkIdeograph(it) } && !(shouldJapanese)
        val shouldHindi = romanizeHindi && text.any { isDevanagari(it) }
        val shouldTamil = romanizeTamil && text.any { isTamil(it) }

        if (!shouldJapanese && !shouldKorean && !shouldChinese && !shouldHindi && !shouldTamil) {
            return null
        }

        val result = buildString(text.length * 2) {
            var i = 0
            while (i < text.length) {
                val ch = text[i]

                if (shouldKorean && isHangulSyllable(ch)) {
                    append(romanizeHangulSyllable(ch))
                    i++
                    continue
                }

                if (shouldJapanese && isJapaneseKana(ch)) {
                    val norm = toHiragana(ch)
                    if (norm == 'っ') {
                        val next = text.getOrNull(i + 1)?.let { toHiragana(it) }
                        val nextRomaji = next?.let {
                            val pair = text.getOrNull(i + 2)?.let { n2 -> "$next${toHiragana(n2)}" }
                            pair?.let { HIRAGANA_DIGRAPHS[it] } ?: HIRAGANA_MAP[it]
                        }
                        if (!nextRomaji.isNullOrEmpty() && nextRomaji[0].isLetter() && nextRomaji[0] !in "aeiou") {
                            append(nextRomaji[0])
                        }
                        i++
                        continue
                    }
                    if (ch == 'ー') {
                        val lastVowel = lastOrNull { it in "aeiou" }
                        if (lastVowel != null) append(lastVowel)
                        i++
                        continue
                    }
                    val next = text.getOrNull(i + 1)?.let { toHiragana(it) }
                    if (next != null) {
                        val digraph = "$norm$next"
                        val mappedPair = HIRAGANA_DIGRAPHS[digraph]
                        if (mappedPair != null) {
                            append(mappedPair)
                            i += 2
                            continue
                        }
                    }
                    append(HIRAGANA_MAP[norm] ?: ch)
                    i++
                    continue
                }

                if (shouldChinese && isCjkIdeograph(ch)) {
                    val pinyin = CHINESE_PINYIN_MAP[ch]
                    if (pinyin != null) {
                        if (isNotEmpty() && last() !in " \t\n([{\"'/-") {
                            append(' ')
                        }
                        append(pinyin)
                        val nextChar = text.getOrNull(i + 1)
                        if (nextChar != null && !isCjkIdeograph(nextChar) && nextChar.isLetterOrDigit()) {
                            append(' ')
                        }
                    } else {
                        append(ch)
                    }
                    i++
                    continue
                }

                if (shouldHindi && isDevanagari(ch)) {
                    val wordEnd = findScriptRunEnd(text, i, ::isDevanagari)
                    append(romanizeHindiWord(text, i, wordEnd))
                    i = wordEnd
                    continue
                }

                if (shouldTamil && isTamil(ch)) {
                    val wordEnd = findScriptRunEnd(text, i, ::isTamil)
                    append(romanizeTamilWord(text, i, wordEnd))
                    i = wordEnd
                    continue
                }

                append(ch)
                i++
            }
        }.replace(Regex("\\s{2,}"), " ").trim()

        return result.takeIf { it.isNotEmpty() && !it.equals(text.trim(), ignoreCase = true) }
    }

    private inline fun findScriptRunEnd(text: String, start: Int, predicate: (Char) -> Boolean): Int {
        var idx = start
        while (idx < text.length && predicate(text[idx])) {
            idx++
        }
        return idx
    }

    private fun isJapaneseKana(c: Char): Boolean {
        val code = c.code
        return code in 0x3040..0x309F || code in 0x30A0..0x30FF || c == 'ー'
    }

    private fun isHangulSyllable(c: Char): Boolean = c.code in 0xAC00..0xD7A3

    private fun isCjkIdeograph(c: Char): Boolean {
        val code = c.code
        return code in 0x4E00..0x9FFF || code in 0x3400..0x4DBF
    }

    private fun isDevanagari(c: Char): Boolean = c.code in 0x0900..0x097F

    private fun isTamil(c: Char): Boolean = c.code in 0x0B80..0x0BFF

    private fun toHiragana(c: Char): Char {
        val code = c.code
        return if (code in 0x30A1..0x30F6) (code - 0x60).toChar() else c
    }

    private fun romanizeHangulSyllable(c: Char): String {
        val index = c.code - 0xAC00
        val initial = index / 588
        val medial = (index % 588) / 28
        val final = index % 28
        return HANGUL_INITIALS[initial] + HANGUL_MEDIALS[medial] + HANGUL_FINALS[final]
    }

    private fun romanizeHindiWord(text: String, start: Int, end: Int): String = buildString {
        var i = start
        while (i < end) {
            val c = text[i]
            val next = text.getOrNull(i + 1)

            // Nukta consonant pair (क़, ख़, ग़, ज़, ड़, ढ़, फ़)
            if (next == '\u093C') {
                val nuktaBase = DEVANAGARI_NUKTA_CONSONANTS[c]
                if (nuktaBase != null) {
                    append(nuktaBase)
                    val afterNukta = text.getOrNull(i + 2)
                    i = appendHindiFollowingVowelOrSchwa(this, afterNukta, i + 2, end)
                    continue
                }
            }

            val cons = DEVANAGARI_CONSONANTS[c]
            if (cons != null) {
                append(cons)
                i = appendHindiFollowingVowelOrSchwa(this, next, i + 1, end)
                continue
            }

            val indepVowel = DEVANAGARI_INDEPENDENT_VOWELS[c]
            if (indepVowel != null) {
                append(indepVowel)
                i++
                continue
            }

            when (c) {
                '\u0902', '\u0901' -> append("n") // Anusvara / Chandrabindu
                '\u0903' -> append("h") // Visarga
                '\u093C' -> Unit // stray nukta
                '\u094D' -> Unit // stray virama
                '\u0964' -> append(".")
                '\u0965' -> append("..")
                else -> DEVANAGARI_DIGITS[c]?.let(::append) ?: DEVANAGARI_MATRAS[c]?.let(::append) ?: append(c)
            }
            i++
        }
    }

    private fun appendHindiFollowingVowelOrSchwa(
        sb: StringBuilder,
        next: Char?,
        afterConsIndex: Int,
        wordEnd: Int,
    ): Int {
        if (afterConsIndex >= wordEnd || next == null) {
            // Word-final consonant typically drops schwa in Hindi unless preceded by a conjunct
            return afterConsIndex
        }
        if (next == '\u094D') {
            // Virama (halant): suppress inherent vowel
            return afterConsIndex + 1
        }
        val matra = DEVANAGARI_MATRAS[next]
        if (matra != null) {
            sb.append(matra)
            return afterConsIndex + 1
        }
        // Inherent 'a' schwa
        sb.append('a')
        return afterConsIndex
    }

    private fun romanizeTamilWord(text: String, start: Int, end: Int): String = buildString {
        var i = start
        while (i < end) {
            val c = text[i]
            val next = text.getOrNull(i + 1)

            val cons = TAMIL_CONSONANTS[c]
            if (cons != null) {
                append(cons)
                when {
                    next == '\u0BCD' -> { // Pulli (pure consonant)
                        i += 2
                        continue
                    }
                    next != null && TAMIL_VOWEL_SIGNS.containsKey(next) -> {
                        append(TAMIL_VOWEL_SIGNS[next])
                        i += 2
                        continue
                    }
                    else -> {
                        append('a')
                        i++
                        continue
                    }
                }
            }

            val vowel = TAMIL_VOWELS[c]
            if (vowel != null) {
                append(vowel)
                i++
                continue
            }

            when (c) {
                '\u0B83' -> append("ak") // Aytham
                '\u0B82' -> append("m") // Anusvara
                else -> TAMIL_DIGITS[c]?.let(::append) ?: TAMIL_VOWEL_SIGNS[c]?.let(::append) ?: append(c)
            }
            i++
        }
    }

    // Revised Romanization of Korean
    private val HANGUL_INITIALS = arrayOf(
        "g", "kk", "n", "d", "tt", "r", "m", "b", "pp",
        "s", "ss", "", "j", "jj", "ch", "k", "t", "p", "h",
    )
    private val HANGUL_MEDIALS = arrayOf(
        "a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa",
        "wae", "oe", "yo", "u", "wo", "we", "wi", "yu", "eu", "ui", "i",
    )
    private val HANGUL_FINALS = arrayOf(
        "", "k", "k", "k", "n", "n", "n", "t", "l", "l", "l", "l",
        "l", "l", "l", "l", "m", "p", "p", "t", "t", "ng", "t", "t",
        "k", "t", "p", "t",
    )

    private val HIRAGANA_DIGRAPHS = mapOf(
        "きゃ" to "kya", "きゅ" to "kyu", "きょ" to "kyo",
        "しゃ" to "sha", "しゅ" to "shu", "しょ" to "sho",
        "ちゃ" to "cha", "ちゅ" to "chu", "ちょ" to "cho",
        "にゃ" to "nya", "にゅ" to "nyu", "にょ" to "nyo",
        "ひゃ" to "hya", "ひゅ" to "hyu", "ひょ" to "hyo",
        "みゃ" to "mya", "みゅ" to "myu", "みょ" to "myo",
        "りゃ" to "rya", "りゅ" to "ryu", "りょ" to "ryo",
        "ぎゃ" to "gya", "ぎゅ" to "gyu", "ぎょ" to "gyo",
        "じゃ" to "ja", "じゅ" to "ju", "じょ" to "jo",
        "びゃ" to "bya", "びゅ" to "byu", "びょ" to "byo",
        "ぴゃ" to "pya", "ぴゅ" to "pyu", "ぴょ" to "pyo",
        "ふぁ" to "fa", "ふぃ" to "fi", "ふぇ" to "fe", "ふぉ" to "fo",
        "てぃ" to "ti", "でぃ" to "di", "ヴぁ" to "va", "ヴぃ" to "vi", "ヴぇ" to "ve", "ヴぉ" to "vo",
    )

    private val HIRAGANA_MAP = mapOf(
        'あ' to "a", 'い' to "i", 'う' to "u", 'え' to "e", 'お' to "o",
        'ぁ' to "a", 'ぃ' to "i", 'ぅ' to "u", 'ぇ' to "e", 'ぉ' to "o",
        'か' to "ka", 'き' to "ki", 'く' to "ku", 'け' to "ke", 'こ' to "ko",
        'さ' to "sa", 'し' to "shi", 'す' to "su", 'せ' to "se", 'そ' to "so",
        'た' to "ta", 'ち' to "chi", 'つ' to "tsu", 'て' to "te", 'と' to "to",
        'な' to "na", 'に' to "ni", 'ぬ' to "nu", 'ね' to "ne", 'の' to "no",
        'は' to "ha", 'ひ' to "hi", 'ふ' to "fu", 'へ' to "he", 'ほ' to "ho",
        'ま' to "ma", 'み' to "mi", 'む' to "mu", 'め' to "me", 'も' to "mo",
        'や' to "ya", 'ゆ' to "yu", 'よ' to "yo",
        'ゃ' to "ya", 'ゅ' to "yu", 'ょ' to "yo",
        'ら' to "ra", 'り' to "ri", 'る' to "ru", 'れ' to "re", 'ろ' to "ro",
        'わ' to "wa", 'ゐ' to "wi", 'ゑ' to "we", 'を' to "o", 'ん' to "n",
        'が' to "ga", 'ぎ' to "gi", 'ぐ' to "gu", 'げ' to "ge", 'ご' to "go",
        'ざ' to "za", 'じ' to "ji", 'ず' to "zu", 'ぜ' to "ze", 'ぞ' to "zo",
        'だ' to "da", 'ぢ' to "ji", 'づ' to "zu", 'で' to "de", 'ど' to "do",
        'ば' to "ba", 'び' to "bi", 'ぶ' to "bu", 'べ' to "be", 'ぼ' to "bo",
        'ぱ' to "pa", 'ぴ' to "pi", 'ぷ' to "pu", 'ぺ' to "pe", 'ぽ' to "po",
        '・' to " ", '。' to ".", '、' to ",",
    )

    private val DEVANAGARI_INDEPENDENT_VOWELS = mapOf(
        'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ee",
        'उ' to "u", 'ऊ' to "oo", 'ऋ' to "ri", 'ए' to "e",
        'ऐ' to "ai", 'ओ' to "o", 'औ' to "au", 'ऑ' to "o", 'ऍ' to "e",
    )

    private val DEVANAGARI_MATRAS = mapOf(
        'ा' to "aa", 'ि' to "i", 'ी' to "ee", 'ु' to "u", 'ू' to "oo",
        'ृ' to "ri", 'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au",
        'ॉ' to "o", 'ॅ' to "e",
    )

    private val DEVANAGARI_CONSONANTS = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
        'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v",
        'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h",
        'ळ' to "l", 'ड़' to "r", 'ढ़' to "rh",
        'क़' to "q", 'ख़' to "kh", 'ग़' to "gh", 'ज़' to "z", 'फ़' to "f",
    )

    private val DEVANAGARI_NUKTA_CONSONANTS = mapOf(
        'क' to "q", 'ख' to "kh", 'ग' to "gh", 'ज' to "z",
        'ड' to "r", 'ढ' to "rh", 'फ' to "f", 'य' to "y",
    )

    private val DEVANAGARI_DIGITS = mapOf(
        '०' to "0", '१' to "1", '२' to "2", '३' to "3", '४' to "4",
        '५' to "5", '६' to "6", '७' to "7", '८' to "8", '९' to "9",
    )

    private val TAMIL_VOWELS = mapOf(
        'அ' to "a", 'ஆ' to "aa", 'இ' to "i", 'ஈ' to "ee",
        'உ' to "u", 'ஊ' to "oo", 'எ' to "e", 'ஏ' to "ae",
        'ஐ' to "ai", 'ஒ' to "o", 'ஓ' to "oo", 'ஔ' to "au",
    )

    private val TAMIL_VOWEL_SIGNS = mapOf(
        'ா' to "aa", 'ி' to "i", 'ீ' to "ee", 'ு' to "u", 'ூ' to "oo",
        'ெ' to "e", 'ே' to "ae", 'ை' to "ai", 'ொ' to "o", 'ோ' to "oo", 'ௌ' to "au",
    )

    private val TAMIL_CONSONANTS = mapOf(
        'க' to "k", 'ங' to "ng", 'ச' to "ch", 'ஞ' to "nj",
        'ட' to "t", 'ண' to "n", 'த' to "th", 'ந' to "nh",
        'ப' to "p", 'ம' to "m", 'ய' to "y", 'ர' to "r",
        'ல' to "l", 'வ' to "v", 'ழ' to "zh", 'ள' to "l",
        'ற' to "r", 'ன' to "n",
        'ஜ' to "j", 'ஷ' to "sh", 'ஸ' to "s", 'ஹ' to "h",
    )

    private val TAMIL_DIGITS = mapOf(
        '௦' to "0", '௧' to "1", '௨' to "2", '௩' to "3", '௪' to "4",
        '௫' to "5", '௬' to "6", '௭' to "7", '௮' to "8", '௯' to "9",
    )

    // Common Mandarin Pinyin dictionary covering high-frequency CJK characters in lyrics
    private val CHINESE_PINYIN_MAP: Map<Char, String> = mapOf(
        // Pronouns, particles, conjunctions, numbers
        '我' to "wo", '你' to "ni", '妳' to "ni", '他' to "ta", '她' to "ta", '它' to "ta",
        '们' to "men", '們' to "men", '的' to "de", '了' to "le", '在' to "zai", '是' to "shi",
        '有' to "you", '没' to "mei", '沒' to "mei", '不' to "bu", '人' to "ren", '这' to "zhe",
        '這' to "zhe", '那' to "na", '哪' to "na", '谁' to "shei", '誰' to "shei", '什' to "shen",
        '么' to "me", '麼' to "me", '为' to "wei", '為' to "wei", '因' to "yin", '所' to "suo",
        '以' to "yi", '如' to "ru", '果' to "guo", '但' to "dan", '可' to "ke", '能' to "neng",
        '会' to "hui", '會' to "hui", '要' to "yao", '想' to "xiang", '爱' to "ai", '愛' to "ai",
        '恨' to "hen", '看' to "kan", '听' to "ting", '聽' to "ting", '说' to "shuo", '說' to "shuo",
        '话' to "hua", '話' to "hua", '走' to "zou", '跑' to "pao", '飞' to "fei", '飛' to "fei",
        '来' to "lai", '來' to "lai", '去' to "qu", '回' to "hui", '到' to "dao", '给' to "gei",
        '給' to "gei", '让' to "rang", '讓' to "rang", '把' to "ba", '被' to "bei", '对' to "dui",
        '對' to "dui", '错' to "cuo", '錯' to "cuo", '好' to "hao", '坏' to "huai", '壞' to "huai",
        '真' to "zhen", '假' to "jia", '和' to "he", '跟' to "gen", '与' to "yu", '與' to "yu",
        '也' to "ye", '都' to "dou", '还' to "hai", '還' to "hai", '就' to "jiu", '只' to "zhi",
        '才' to "cai", '再' to "zai", '又' to "you", '很' to "hen", '太' to "tai", '更' to "geng",
        '最' to "zui", '多' to "duo", '少' to "shao", '大' to "da", '小' to "xiao", '长' to "chang",
        '長' to "chang", '短' to "duan", '高' to "gao", '低' to "di", '远' to "yuan", '遠' to "yuan",
        '近' to "jin", '新' to "xin", '旧' to "jiu", '舊' to "jiu", '快' to "kuai", '慢' to "man",
        '一' to "yi", '二' to "er", '三' to "san", '四' to "si", '五' to "wu",
        '六' to "liu", '七' to "qi", '八' to "ba", '九' to "jiu", '十' to "shi",
        '百' to "bai", '千' to "qian", '万' to "wan", '萬' to "wan", '两' to "liang", '兩' to "liang",
        '零' to "ling", '半' to "ban", '第' to "di", '每' to "mei", '各' to "ge", '些' to "xie",
        '个' to "ge", '個' to "ge", '着' to "zhe", '著' to "zhe", '过' to "guo", '過' to "guo",
        '吧' to "ba", '呢' to "ne", '啊' to "a", '呀' to "ya", '哦' to "o", '吗' to "ma", '嗎' to "ma",
        '啦' to "la", '嘛' to "ma", '喔' to "o", '噢' to "o",
        // Time, nature, seasons, space
        '天' to "tian", '地' to "di", '空' to "kong", '风' to "feng", '風' to "feng",
        '花' to "hua", '雪' to "xue", '月' to "yue", '星' to "xing", '光' to "guang",
        '雨' to "yu", '云' to "yun", '雲' to "yun", '海' to "hai", '山' to "shan",
        '水' to "shui", '火' to "huo", '春' to "chun", '夏' to "xia", '秋' to "qiu", '冬' to "dong",
        '日' to "ri", '夜' to "ye", '晚' to "wan", '早' to "zao", '晨' to "chen", '阳' to "yang", '陽' to "yang",
        '年' to "nian", '岁' to "sui", '歲' to "sui", '时' to "shi", '時' to "shi", '间' to "jian", '間' to "jian",
        '分' to "fen", '秒' to "miao", '刻' to "ke", '今' to "jin", '明' to "ming", '昨' to "zuo",
        '前' to "qian", '后' to "hou", '後' to "hou", '上' to "shang", '下' to "xia", '左' to "zuo", '右' to "you",
        '中' to "zhong", '内' to "nei", '外' to "wai", '里' to "li", '裡' to "li", '边' to "bian", '邊' to "bian",
        '东' to "dong", '東' to "dong", '西' to "xi", '南' to "nan", '北' to "bei", '路' to "lu", '街' to "jie",
        '城' to "cheng", '市' to "shi", '家' to "jia", '世' to "shi", '界' to "jie", '国' to "guo", '國' to "guo",
        '江' to "jiang", '河' to "he", '湖' to "hu", '树' to "shu", '樹' to "shu", '草' to "cao", '叶' to "ye", '葉' to "ye",
        '林' to "lin", '森' to "sen", '沙' to "sha", '浪' to "lang", '潮' to "chao", '雾' to "wu", '霧' to "wu",
        '霜' to "shuang", '冰' to "bing", '蓝' to "lan", '藍' to "lan", '白' to "bai", '黑' to "hei",
        '红' to "hong", '紅' to "hong", '绿' to "lv", '綠' to "lv", '黄' to "huang", '黃' to "huang",
        '青' to "qing", '紫' to "zi", '金' to "jin", '银' to "yin", '銀' to "yin", '色' to "se",
        // Emotion, body, music, common lyric verbs & nouns
        '心' to "xin", '情' to "qing", '感' to "gan", '觉' to "jue", '覺' to "jue", '意' to "yi",
        '思' to "si", '念' to "nian", '忆' to "yi", '憶' to "yi", '梦' to "meng", '夢' to "meng",
        '想' to "xiang", '望' to "wang", '盼' to "pan", '等' to "deng", '待' to "dai",
        '笑' to "xiao", '哭' to "ku", '泪' to "lei", '淚' to "lei", '痛' to "tong", '伤' to "shang", '傷' to "shang",
        '悲' to "bei", '苦' to "ku", '甜' to "tian", '乐' to "le", '樂' to "le", '喜' to "xi", '欢' to "huan", '歡' to "huan",
        '幸' to "xing", '福' to "fu", '孤' to "gu", '单' to "dan", '單' to "dan", '独' to "du", '獨' to "du",
        '寂' to "ji", '寞' to "mo", '温' to "wen", '溫' to "wen", '柔' to "rou", '暖' to "nuan", '冷' to "leng", '寒' to "han",
        '怕' to "pa", '慌' to "huang", '乱' to "luan", '亂' to "luan", '醉' to "zui", '醒' to "xing",
        '睡' to "shui", '眠' to "mian", '忘' to "wang", '记' to "ji", '記' to "ji", '留' to "liu",
        '藏' to "cang", '躲' to "duo", '找' to "zhao", '寻' to "xun", '尋' to "xun", '追' to "zhui",
        '逐' to "zhu", '逃' to "tao", '离' to "li", '離' to "li", '别' to "bie", '別' to "bie",
        '散' to "san", '聚' to "ju", '遇' to "yu", '见' to "jian", '見' to "jian", '相' to "xiang",
        '拥' to "yong", '擁' to "yong", '抱' to "bao", '牵' to "qian", '牽' to "qian", '放' to "fang",
        '手' to "shou", '眼' to "yan", '睛' to "jing", '眸' to "mou", '脸' to "lian", '臉' to "lian",
        '眉' to "mei", '嘴' to "zui", '唇' to "chun", '发' to "fa", '髮' to "fa", '头' to "tou", '頭' to "tou",
        '肩' to "jian", '背' to "bei", '怀' to "huai", '懷' to "huai", '吻' to "wen", '泪' to "lei",
        '身' to "shen", '影' to "ying", '魂' to "hun", '灵' to "ling", '靈' to "ling",
        '声' to "sheng", '聲' to "sheng", '音' to "yin", '歌' to "ge", '曲' to "qu", '唱' to "chang",
        '响' to "xiang", '響' to "xiang", '词' to "ci", '詞' to "ci", '诗' to "shi", '詩' to "shi",
        '画' to "hua", '畫' to "hua", '写' to "xie", '寫' to "xie", '读' to "du", '讀' to "du",
        '字' to "zi", '名' to "ming", '生' to "sheng", '命' to "ming", '活' to "huo", '死' to "si",
        '老' to "lao", '少' to "shao", '青' to "qing", '春' to "chun", '童' to "tong", '话' to "hua",
        '永' to "yong", '远' to "yuan", '恒' to "heng", '恆' to "heng", '瞬' to "shun", '刹' to "cha", '那' to "na",
        '曾' to "ceng", '经' to "jing", '經' to "jing", '已' to "yi", '正' to "zheng", '将' to "jiang", '將' to "jiang",
        '总' to "zong", '總' to "zong", '常' to "chang", '从' to "cong", '從' to "cong", '往' to "wang",
        '向' to "xiang", '到' to "dao", '为' to "wei", '成' to "cheng", '变' to "bian", '變' to "bian",
        '化' to "hua", '作' to "zuo", '做' to "zuo", '当' to "dang", '當' to "dang", '得' to "de",
        '知' to "zhi", '道' to "dao", '懂' to "dong", '明' to "ming", '白' to "bai", '清' to "qing", '楚' to "chu",
        '迷' to "mi", '茫' to "mang", '失' to "shi", '落' to "luo", '掉' to "diao", '碎' to "sui",
        '破' to "po", '裂' to "lie", '伤' to "shang", '疼' to "teng", '燃' to "ran", '烧' to "shao", '燒' to "shao",
        '照' to "zhao", '亮' to "liang", '闪' to "shan", '閃' to "shan", '耀' to "yao", '暗' to "an", '灭' to "mie", '滅' to "mie",
        '流' to "liu", '淌' to "tang", '飘' to "piao", '飄' to "piao", '吹' to "chui", '刮' to "gua",
        '停' to "ting", '止' to "zhi", '住' to "zhu", '站' to "zhan", '坐' to "zuo", '躺' to "tang", '倒' to "dao",
        '起' to "qi", '开' to "kai", '開' to "kai", '关' to "guan", '關' to "guan", '闭' to "bi", '閉' to "bi",
        '进' to "jin", '進' to "jin", '出' to "chu", '入' to "ru", '送' to "song", '带' to "dai", '帶' to "dai",
        '拿' to "na", '抓' to "zhua", '握' to "wo", '接' to "jie", '收' to "shou", '买' to "mai", '賣' to "mai",
        '借' to "jie", '还' to "huan", '换' to "huan", '換' to "huan", '改' to "gai", '选' to "xuan", '選' to "xuan",
        '择' to "ze", '擇' to "ze", '决' to "jue", '決' to "jue", '定' to "ding", '信' to "xin", '相' to "xiang",
        '陪' to "pei", '伴' to "ban", '守' to "shou", '护' to "hu", '護' to "hu", '救' to "jiu", '帮' to "bang", '幫' to "bang",
        '问' to "wen", '問' to "wen", '答' to "da", '告' to "gao", '诉' to "su", '訴' to "su",
        '喊' to "han", '叫' to "jiao", '呼' to "hu", '吸' to "xi", '叹' to "tan", '嘆' to "tan", '息' to "xi",
        '美' to "mei", '丽' to "li", '麗' to "li", '漂' to "piao", '亮' to "liang", '可' to "ke", '爱' to "ai",
        '勇' to "yong", '敢' to "gan", '坚' to "jian", '堅' to "jian", '强' to "qiang", '強' to "qiang", '弱' to "ruo",
        '轻' to "qing", '輕' to "qing", '重' to "zhong", '深' to "shen", '浅' to "qian", '淺' to "qian",
        '满' to "man", '滿' to "man", '空' to "kong", '静' to "jing", '靜' to "jing", '吵' to "chao", '闹' to "nao", '鬧' to "nao",
        '热' to "re", '熱' to "re", '烈' to "lie", '狂' to "kuang", '野' to "ye", '疯' to "feng", '瘋' to "feng",
        '傻' to "sha", '笨' to "ben", '聪' to "cong", '聰' to "cong", '怪' to "guai", '奇' to "qi", '妙' to "miao",
        '简' to "jian", '簡' to "jian", '单' to "dan", '复' to "fu", '複' to "fu", '杂' to "za", '雜' to "za",
        '难' to "nan", '難' to "nan", '易' to "yi", '容' to "rong", '易' to "yi", '值' to "zhi", '得' to "de",
        '愿' to "yuan", '願' to "yuan", '望' to "wang", '希' to "xi", '绝' to "jue", '絕' to "jue",
        '缘' to "yuan", '緣' to "yuan", '分' to "fen", '幸' to "xing", '运' to "yun", '運' to "yun",
        '错' to "cuo", '误' to "wu", '誤' to "wu", '抱' to "bao", '歉' to "qian", '谢' to "xie", '謝' to "xie",
        '请' to "qing", '請' to "qing", '再' to "zai", '见' to "jian", '晚' to "wan", '安' to "an",
        '早' to "zao", '午' to "wu", '夜' to "ye", '梦' to "meng", '幻' to "huan", '想' to "xiang",
        '朋' to "peng", '友' to "you", '恋' to "lian", '戀' to "lian", '男' to "nan", '女' to "nv",
        '孩' to "hai", '子' to "zi", '哥' to "ge", '姐' to "jie", '弟' to "di", '妹' to "mei",
        '爸' to "ba", '妈' to "ma", '媽' to "ma", '神' to "shen", '仙' to "xian", '魔' to "mo", '鬼' to "gui",
        '天' to "tian", '使' to "shi", '王' to "wang", '公' to "gong", '主' to "zhu", '英' to "ying", '雄' to "xiong",
        '城' to "cheng", '堡' to "bao", '门' to "men", '門' to "men", '窗' to "chuang", '墙' to "qiang", '牆' to "qiang",
        '屋' to "wu", '房' to "fang", '床' to "chuang", '灯' to "deng", '燈' to "deng", '火' to "huo", '车' to "che", '車' to "che",
        '船' to "chuan", '机' to "ji", '機' to "ji", '桥' to "qiao", '橋' to "qiao", '站' to "zhan", '台' to "tai", '臺' to "tai",
        '杯' to "bei", '酒' to "jiu", '茶' to "cha", '咖' to "ka", '啡' to "fei", '糖' to "tang", '甜' to "tian",
        '纸' to "zhi", '紙' to "zhi", '笔' to "bi", '筆' to "bi", '书' to "shu", '書' to "shu",
        '信' to "xin", '件' to "jian", '照' to "zhao", '片' to "pian", '镜' to "jing", '鏡' to "jing",
        '铃' to "ling", '鈴' to "ling", '钟' to "zhong", '鐘' to "zhong", '表' to "biao", '錶' to "biao",
        '翼' to "yi", '翅' to "chi", '膀' to "bang", '羽' to "yu", '毛' to "mao", '尘' to "chen", '塵' to "chen",
        '埃' to "ai", '灰' to "hui", '泥' to "ni", '土' to "tu", '石' to "shi", '铁' to "tie", '鐵' to "tie",
        '钢' to "gang", '鋼' to "gang", '琴' to "qin", '吉' to "ji", '他' to "ta", '鼓' to "gu", '笛' to "di",
        '舞' to "wu", '跳' to "tiao", '跃' to "yue", '躍' to "yue", '步' to "bu", '停' to "ting", '转' to "zhuan", '轉' to "zhuan",
        '圈' to "quan", '圆' to "yuan", '圓' to "yuan", '方' to "fang", '直' to "zhi", '弯' to "wan", '彎' to "wan",
        '角' to "jiao", '度' to "du", '线' to "xian", '線' to "xian", '面' to "mian", '点' to "dian", '點' to "dian",
        '滴' to "di", '阵' to "zhen", '陣' to "zhen", '场' to "chang", '場' to "chang", '段' to "duan", '首' to "shou",
        '次' to "ci", '回' to "hui", '遍' to "bian", '种' to "zhong", '種' to "zhong", '样' to "yang", '樣' to "yang",
        '只' to "zhi", '条' to "tiao", '條' to "tiao", '朵' to "duo", '颗' to "ke", '顆' to "ke", '双' to "shuang", '雙' to "shuang",
        '对' to "dui", '群' to "qun", '片' to "pian", '张' to "zhang", '張' to "zhang", '封' to "feng",
        '本' to "ben", '该' to "gai", '該' to "gai", '应' to "ying", '應' to "ying", '须' to "xu", '須' to "xu",
        '必' to "bi", '需' to "xu", '求' to "qiu", '许' to "xu", '許' to "xu", '诺' to "nuo", '諾' to "nuo",
        '言' to "yan", '誓' to "shi", '约' to "yue", '約' to "yue", '骗' to "pian", '騙' to "pian",
        '欺' to "qi", '瞒' to "man", '瞞' to "man", '猜' to "cai", '疑' to "yi", '感' to "gan", '谢' to "xie",
        '原' to "yuan", '谅' to "liang", '諒' to "liang", '饶' to "rao", '饒' to "rao", '恨' to "hen",
        '妒' to "du", '嫉' to "ji", '羡' to "xian", '羨' to "xian", '慕' to "mu", '崇' to "chong", '拜' to "bai",
        '喜' to "xi", '欢' to "huan", '讨' to "tao", '討' to "tao", '厌' to "yan", '厭' to "yan",
        '烦' to "fan", '煩' to "fan", '闷' to "men", '悶' to "men", '愁' to "chou", '忧' to "you", '憂' to "you",
        '郁' to "yu", '鬱' to "yu", '哀' to "ai", '叹' to "tan", '怜' to "lian", '憐' to "lian",
        '惜' to "xi", '珍' to "zhen", '贵' to "gui", '貴' to "gui", '宝' to "bao", '寶' to "bao",
        '贝' to "bei", '貝' to "bei", '亲' to "qin", '親' to "qin", '近' to "jin", '疏' to "shu",
        '冷' to "leng", '漠' to "mo", '绝' to "jue", '决' to "jue", '狠' to "hen", '残' to "can", '殘' to "can",
        '忍' to "ren", '受' to "shou", '承' to "cheng", '担' to "dan", '擔' to "dan", '负' to "fu", '負' to "fu",
        '责' to "ze", '責' to "ze", '任' to "ren", '由' to "you", '自' to "zi", '己' to "ji",
        '独' to "du", '特' to "te", '别' to "bie", '唯' to "wei", '一' to "yi", '无' to "wu", '無' to "wu",
        '尽' to "jin", '盡' to "jin", '头' to "tou", '底' to "di", '终' to "zhong", '終' to "zhong", '于' to "yu", '於' to "yu",
        '始' to "shi", '初' to "chu", '末' to "mo", '尾' to "wei", '连' to "lian", '連' to "lian", '接' to "jie",
        '断' to "duan", '斷' to "duan", '续' to "xu", '續' to "xu", '停' to "ting", '留' to "liu", '滞' to "zhi",
        '游' to "you", '荡' to "dang", '蕩' to "dang", '晃' to "huang", '摇' to "yao", '搖' to "yao",
        '摆' to "bai", '擺' to "bai", '动' to "dong", '動' to "dong", '静' to "jing", '止' to "zhi",
        '沉' to "chen", '默' to "mo", '睡' to "shui", '浮' to "fu", '升' to "sheng", '降' to "jiang",
        '跌' to "die", '摔' to "shuai", '倒' to "dao", '爬' to "pa", '躺' to "tang", '靠' to "kao",
        '依' to "yi", '恋' to "lian", '贴' to "tie", '貼' to "tie", '紧' to "jin", '緊' to "jin",
        '松' to "song", '鬆' to "song", '软' to "ruan", '軟' to "ruan", '硬' to "ying", '强' to "qiang",
        '烈' to "lie", '淡' to "dan", '浓' to "nong", '濃' to "nong", '香' to "xiang", '臭' to "chou",
        '甜' to "tian", '酸' to "suan", '辣' to "la", '咸' to "xian", '鹹' to "xian", '味' to "wei",
        '尝' to "chang", '嚐' to "chang", '品' to "pin", '喝' to "he", '吃' to "chi", '咽' to "yan",
        '吐' to "tu", '吹' to "chui", '咬' to "yao", '抓' to "zhua", '摸' to "mo", '碰' to "peng",
        '撞' to "zhuang", '击' to "ji", '擊' to "ji", '打' to "da", '杀' to "sha", '殺' to "sha",
        '伤' to "shang", '痛' to "tong", '愈' to "yu", '癒' to "yu", '治' to "zhi", '病' to "bing",
        '累' to "lei", '疲' to "pi", '惫' to "bei", '憊' to "bei", '困' to "kun", '睏' to "kun",
        '睡' to "shui", '醒' to "xing", '醉' to "zui", '狂' to "kuang", '喜' to "xi", '乐' to "le",
        '平' to "ping", '静' to "jing", '稳' to "wen", '穩' to "wen", '乱' to "luan", '慌' to "huang",
        '急' to "ji", '忙' to "mang", '闲' to "xian", '閒' to "xian", '空' to "kong", '满' to "man",
        '够' to "gou", '夠' to "gou", '欠' to "qian", '缺' to "que", '余' to "yu", '餘' to "yu",
        '剩' to "sheng", '留' to "liu", '给' to "gei", '拿' to "na", '取' to "qu", '夺' to "duo", '奪' to "duo",
        '偷' to "tou", '抢' to "qiang", '搶' to "qiang", '藏' to "cang", '露' to "lu", '显' to "xian", '顯' to "xian",
        '示' to "shi", '看' to "kan", '望' to "wang", '瞧' to "qiao", '盯' to "ding", '瞄' to "miao",
        '听' to "ting", '闻' to "wen", '聞' to "wen", '嗅' to "xiu", '感' to "gan", '触' to "chu", '觸' to "chu",
        '想' to "xiang", '考' to "kao", '虑' to "lv", '慮' to "lv", '记' to "ji", '忆' to "yi",
        '忘' to "wang", '掉' to "diao", '丢' to "diu", '丟' to "diu", '失' to "shi", '找' to "zhao",
        '寻' to "xun", '觅' to "mi", '覓' to "mi", '逢' to "feng", '遇' to "yu", '碰' to "peng",
        '巧' to "qiao", '合' to "he", '缘' to "yuan", '份' to "fen", '命' to "ming", '运' to "yun",
        '注' to "zhu", '註' to "zhu", '定' to "ding", '宿' to "su", '轮' to "lun", '輪' to "lun",
        '回' to "hui", '世' to "shi", '界' to "jie", '宇' to "yu", '宙' to "zhou", '银' to "yin", '河' to "he",
        '太' to "tai", '阳' to "yang", '月' to "yue", '亮' to "liang", '星' to "xing", '辰' to "chen",
        '海' to "hai", '洋' to "yang", '岛' to "dao", '島' to "dao", '屿' to "yu", '嶼' to "yu",
        '岸' to "an", '港' to "gang", '湾' to "wan", '灣' to "wan", '船' to "chuan", '帆' to "fan",
        '桨' to "jiang", '槳' to "jiang", '波' to "bo", '涛' to "tao", '濤' to "tao", '浪' to "lang",
        '花' to "hua", '瓣' to "ban", '蕊' to "rui", '香' to "xiang", '味' to "wei", '蝶' to "die",
        '鸟' to "niao", '鳥' to "niao", '飞' to "fei", '燕' to "yan", '鹤' to "he", '鶴' to "he",
        '猫' to "mao", '貓' to "mao", '狗' to "gou", '鱼' to "yu", '魚' to "yu", '龙' to "long", '龍' to "long",
        '凤' to "feng", '鳳' to "feng", '鹿' to "lu", '马' to "ma", '馬' to "ma", '羊' to "yang",
        '岁' to "sui", '华' to "hua", '華' to "hua", '夏' to "xia", '华' to "hua", '秋' to "qiu", '冬' to "dong",
        '冷' to "leng", '暖' to "nuan", '暑' to "shu", '寒' to "han", '春' to "chun", '风' to "feng",
        '细' to "xi", '細' to "xi", '雨' to "yu", '雷' to "lei", '电' to "dian", '電' to "dian",
        '虹' to "hong", '彩' to "cai", '云' to "yun", '朵' to "duo", '蓝' to "lan", '天' to "tian",
        '白' to "bai", '昼' to "zhou", '晝' to "zhou", '黑' to "hei", '夜' to "ye", '黄' to "huang", '昏' to "hun",
        '黎' to "li", '明' to "ming", '清' to "qing", '晨' to "chen", '深' to "shen", '夜' to "ye",
        '午' to "wu", '后' to "hou", '傍' to "bang", '晚' to "wan", '昨' to "zuo", '今' to "jin",
        '明' to "ming", '来' to "lai", '日' to "ri", '昨' to "zuo", '天' to "tian", '今' to "jin", '夜' to "ye",
        '明' to "ming", '朝' to "zhao", '夕' to "xi", '阳' to "yang", '余' to "yu", '晖' to "hui", '暉' to "hui",
        '灯' to "deng", '火' to "huo", '阑' to "lan", '闌' to "lan", '珊' to "shan", '处' to "chu", '處' to "chu",
        '人' to "ren", '潮' to "chao", '拥' to "yong", '挤' to "ji", '擠' to "ji", '街' to "jie", '角' to "jiao",
        '巷' to "xiang", '口' to "kou", '十' to "shi", '字' to "zi", '路' to "lu", '口' to "kou",
        '站' to "zhan", '牌' to "pai", '月' to "yue", '台' to "tai", '列' to "lie", '车' to "che",
        '汽' to "qi", '笛' to "di", '窗' to "chuang", '外' to "wai", '风' to "feng", '景' to "jing",
        '曾' to "ceng", '经' to "jing", '沧' to "cang", '滄' to "cang", '桑' to "sang", '变' to "bian", '迁' to "qian", '遷' to "qian",
        '如' to "ru", '今' to "jin", '还' to "hai", '剩' to "sheng", '下' to "xia", '多' to "duo", '少' to "shao",
        '记' to "ji", '得' to "de", '吗' to "ma", '那' to "na", '年' to "nian", '夏' to "xia", '天' to "tian",
        '欢' to "huan", '笑' to "xiao", '着' to "zhe", '说' to "shuo", '永' to "yong", '远' to "yuan", '不' to "bu", '分' to "fen", '离' to "li",
    )
}
