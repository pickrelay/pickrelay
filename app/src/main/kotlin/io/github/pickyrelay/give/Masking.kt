package io.github.pickyrelay.give

import java.util.Random

/**
 * Masking the words of a text or a notification before they are contributed (docs/구상.md §4-9). It all happens on
 * the phone, before the person sees the preview: what the preview shows is what is posted.
 *
 * - Every digit becomes another digit. How many there are and how they are grouped stays (73,000 → 58,214), so the
 *   format can still be read from it.
 * - What looks like a name ([Names]), a phone number or an address is hidden to begin with; the person can show it again.
 * - Links and mail addresses are hidden and stay hidden: the relay refuses a contribution that holds one.
 * - The person hides any other word by pressing it.
 *
 * Contacts are never looked at (the app asks for no such permission).
 */
object Masking {
    /** What stands in place of a hidden word. The same in every language, as the screen's text (give_hidden). */
    const val HIDDEN = "○○○"

    /** How a word is joined to the one before it. */
    enum class Joined {
        /** The first word. */
        START,

        /** It was part of the same word (the "님" of "홍길동님"): nothing stands between them. */
        GLUED,
        SPACE,
        LINE,
    }

    /**
     * One word as the preview shows it.
     *
     * @param text the word with its digits already replaced
     * @param hidden it is hidden unless the person shows it again
     * @param locked it cannot be shown: a link or a mail address
     */
    data class Word(val text: String, val joined: Joined, val hidden: Boolean, val locked: Boolean)

    /**
     * The words of [raw], masked.
     *
     * @param numbers replaces the digits; one for a whole contribution, so the same number becomes the same number
     * @param hints values a recipe read from these very words as a name, a phone number or an address
     * @param maxLength how long the words put together again may be, in characters; what does not fit is left out
     * @param all everything that is contributed: its title says what kind of text it is, too
     */
    fun words(
        raw: String,
        numbers: Numbers,
        hints: Collection<String> = emptyList(),
        maxLength: Int = Contributions.MAX_TEXT,
        all: String = raw,
    ): List<Word> {
        val money = Names.isMoney(all)
        val korean = Names.isKorean(all)
        val lines = lines(raw)
        val hintWords = hints.flatMap { hint -> clean(hint).flatMap { it } }.filter { it.codePointCount(0, it.length) >= 2 }.toSet()
        val out = ArrayList<Word>()
        var length = 0
        for (line in lines) {
            val hide = BooleanArray(line.size)
            names(line, hide)
            addresses(line, hide)
            line.forEachIndexed { index, word ->
                if (isPhoneNumber(word) || isMaskedName(word) || hintWords.any { it in word }) hide[index] = true
            }
            val named = Names.find(line, money, korean)
            line.forEachIndexed { index, word ->
                val joined = when {
                    out.isEmpty() -> Joined.START
                    index == 0 -> Joined.LINE
                    else -> Joined.SPACE
                }
                val locked = Contributions.hasLink(word) || Contributions.hasMailAddress(word)
                val parts = when {
                    locked -> null
                    else -> honorific(word)?.let { (name, rest) -> listOf(Names.Part(name, hidden = true), Names.Part(rest, hidden = false)) }
                        ?: named[index].takeUnless { hide[index] }
                }
                val made = parts?.mapIndexed { at, part ->
                    Word(numbers.replace(part.text), if (at == 0) joined else Joined.GLUED, hidden = part.hidden, locked = false)
                } ?: listOf(Word(numbers.replace(word), joined, hidden = locked || hide[index], locked = locked))
                // Counted as if nothing were hidden: showing a word again must never make the text too long.
                val more = made.sumOf { it.text.codePointCount(0, it.text.length).coerceAtLeast(HIDDEN.length) } + if (joined == Joined.START) 0 else 1
                if (length + more > maxLength) return out
                length += more
                out += made
            }
        }
        return out
    }

    /** The words put together again as they are posted. [hidden] says for each word whether it is hidden now. */
    fun compose(words: List<Word>, hidden: (Int) -> Boolean): String {
        val out = StringBuilder()
        words.forEachIndexed { index, word ->
            when (word.joined) {
                Joined.START, Joined.GLUED -> Unit
                Joined.SPACE -> out.append(' ')
                Joined.LINE -> out.append('\n')
            }
            out.append(if (word.locked || hidden(index)) HIDDEN else word.text)
        }
        return out.toString()
    }

    /**
     * The name of an app as a contribution may carry it: one line without a backtick, no longer than a label may be;
     * null when nothing usable is left, or it looks like a link or a mail address (then the package name is used).
     */
    fun label(name: String?): String? {
        val words = clean(name.orEmpty()).flatMap { it }
        val line = words.joinToString(" ").replace('`', '\'')
        val cut = if (line.codePointCount(0, line.length) > Contributions.MAX_LABEL) {
            line.substring(0, line.offsetByCodePoints(0, Contributions.MAX_LABEL)).trimEnd(' ')
        } else {
            line
        }
        if (cut.isEmpty() || Contributions.hasLink(cut) || Contributions.hasMailAddress(cut)) return null
        return cut
    }

    // ── taking the words apart ──

    private fun lines(raw: String): List<List<String>> = clean(raw)

    /**
     * [raw] as lines of words. Blank characters part words, line breaks of every kind part lines, and what cannot be
     * posted is left out: zero-width characters, other control characters, and a half of a UTF-16 pair without its
     * other half. Lines without a word are dropped.
     */
    private fun clean(raw: String): List<List<String>> {
        val lines = ArrayList<List<String>>()
        var line = ArrayList<String>()
        val word = StringBuilder()
        fun endWord() {
            if (word.isNotEmpty()) line.add(word.toString())
            word.setLength(0)
        }
        fun endLine() {
            endWord()
            if (line.isNotEmpty()) lines.add(line)
            line = ArrayList()
        }
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            when {
                c == '\n' || c == '\r' || c == '\u000B' || c == '\u000C' || c == '\u0085' || c == '\u2028' || c == '\u2029' -> endLine()
                isBlank(c) -> endWord()
                c == '\u200B' || c == '\u200C' || c == '\u200D' || c == '\uFEFF' -> Unit
                c.code < 0x20 || c.code == 0x7f -> Unit
                c.isHighSurrogate() && i + 1 < raw.length && raw[i + 1].isLowSurrogate() -> {
                    word.append(c).append(raw[i + 1])
                    i++
                }
                c.isSurrogate() -> Unit
                else -> word.append(c)
            }
            i++
        }
        endLine()
        return lines
    }

    /** The blank characters of contracts/recipe/reading.md §2 that are no line break. */
    private fun isBlank(c: Char): Boolean =
        c == '\u0009' || c in '\u001C'..'\u0020' || c == '\u00A0' || c == '\u1680' || c in '\u2000'..'\u200A' ||
            c == '\u202F' || c == '\u205F' || c == '\u3000'

    // ── what looks like a name ──

    private val HONORIFICS = listOf("고객님", "회원님", "님", "씨", "귀하")

    /** Words before 님 or 씨 that are no names. Hiding one too many costs little: the person can show it again. */
    private val NOT_NAMES = setOf(
        "고객", "회원", "선생", "기사", "사장", "대표", "손님", "담당자", "관리자", "판매자", "구매자", "상담원", "매니저", "사용자", "이용자",
        "가입자", "여러분", "아저", "아가", "주문자", "수령인", "예금주", "입금자", "보호자", "학부모", "부모", "어머", "아버", "하느", "하나",
        "주인", "원장", "팀장", "과장", "부장", "차장", "실장", "교수", "작가", "기자", "의사", "약사", "변호사", "간호사", "점주", "점장",
    )
    private val SALUTATIONS = setOf("dear", "hi", "hello", "mr", "mr.", "mrs", "mrs.", "ms", "ms.", "dr", "dr.")

    private fun isHangul(c: Char): Boolean = c in '\uAC00'..'\uD7A3'

    private fun isMaskChar(c: Char): Boolean = c == '*' || c == '○' || c == '＊'

    /** Two to four Korean syllables, some of them perhaps masked already (홍*동): what a Korean name looks like. */
    private fun isNameLike(word: String): Boolean =
        word.length in 2..4 && word.all { isHangul(it) || isMaskChar(it) } && word.any(::isHangul) && word !in NOT_NAMES

    /** A name some of whose letters the sender masked (홍*동, 김○○). */
    private fun isMaskedName(word: String): Boolean {
        val bare = word.trimEnd(',', '.', ':', ';', ')', ']')
        return bare.length in 2..4 && bare.all { isHangul(it) || isMaskChar(it) } && bare.any(::isHangul) && bare.any(::isMaskChar)
    }

    /** "홍길동님" as "홍길동" and "님": a name-like word right before 님 or 씨 (and what follows it), else null. */
    private fun honorific(word: String): Pair<String, String>? {
        for (cut in 2..4) {
            if (cut >= word.length) break
            val rest = word.substring(cut)
            if (HONORIFICS.none { rest.startsWith(it) }) continue
            val stem = word.substring(0, cut)
            if (isNameLike(stem) && !Names.isMadeOfKnown(stem)) return stem to rest
        }
        return null
    }

    /** Marks the word before a word that begins with 님, 씨 or 고객님, and the words after "Dear" and the like. */
    private fun names(line: List<String>, hide: BooleanArray) {
        for (i in line.indices) {
            val word = line[i]
            if (i > 0 && HONORIFICS.any { word.startsWith(it) } && isNameLike(line[i - 1])) hide[i - 1] = true
            if (word.lowercase() in SALUTATIONS) {
                // Up to two words that begin with a capital letter: a first name and a family name.
                var j = i + 1
                while (j < line.size && j <= i + 2 && line[j].first().isUpperCase()) {
                    hide[j] = true
                    j++
                }
            }
        }
    }

    // ── phone numbers and addresses ──

    /**
     * Digits written as a phone number of a person or a shop: it begins with + or 0 and has 9 to 15 digits, with
     * nothing between them but hyphens and dots. A number of a business (1588-2100) and an account number do not
     * begin that way.
     */
    private fun isPhoneNumber(word: String): Boolean {
        val bare = word.trim('(', ')', '[', ']', ',', '.', ':', ';', '<', '>')
        if (bare.isEmpty() || (bare[0] != '+' && bare[0] != '0')) return false
        val rest = if (bare[0] == '+') bare.substring(1) else bare
        if (rest.isEmpty() || !rest.first().isAsciiDigit() || !rest.last().isAsciiDigit()) return false
        if (rest.any { !it.isAsciiDigit() && it != '-' && it != '.' }) return false
        return rest.count { it.isAsciiDigit() } in 9..15
    }

    private fun Char.isAsciiDigit(): Boolean = this in '0'..'9'

    private val REGIONS = setOf(
        "서울", "부산", "대구", "인천", "광주", "대전", "울산", "세종", "경기", "강원", "충북", "충남", "전북", "전남", "경북", "경남", "제주",
        "서울시", "서울특별시", "부산시", "부산광역시", "대구시", "대구광역시", "인천시", "인천광역시", "광주시", "광주광역시", "대전시", "대전광역시",
        "울산시", "울산광역시", "세종시", "세종특별자치시", "경기도", "강원도", "강원특별자치도", "충청북도", "충청남도", "전라북도", "전북특별자치도",
        "전라남도", "경상북도", "경상남도", "제주도", "제주특별자치도",
    )

    private fun endsWithAny(word: String, endings: String): Boolean = word.length >= 2 && word.last() in endings && isHangul(word[word.length - 2])

    /** A part of a Korean address after its beginning: a district, a street, a building number, a floor. */
    private fun isAddressPart(word: String): Boolean {
        val bare = word.trimEnd(',', '.', ')')
        if (bare.isEmpty()) return false
        return endsWithAny(bare, "시군구읍면동리로길가") || isAddressNumber(bare)
    }

    /** The number of a building, a floor or a flat: 123, 123-4, 12번지, 4층, 101동, 1203호. */
    private fun isAddressNumber(word: String): Boolean {
        val bare = word.trimEnd(',', '.', ')')
        return bare.isNotEmpty() && bare.first().isAsciiDigit() && bare.all { it.isAsciiDigit() || it == '-' || it in "번지호층동길" }
    }

    /**
     * Marks a Korean address, and goes on while the words look like parts of one. It begins with
     * a province or a big city followed by a city or district (서울 강남구), with a city followed by a district and a
     * street (성남시 분당구 판교로), or with a district followed by a street and a number (강남구 테헤란로 123).
     * Words that merely end like a part of an address (입금시 수수료로) do not begin one.
     */
    private fun addresses(line: List<String>, hide: BooleanArray) {
        fun word(at: Int): String = line.getOrNull(at)?.trimStart('(', '[')?.trimEnd(',', '.', ')').orEmpty()
        var i = 0
        while (i < line.size - 1) {
            val first = word(i)
            val second = word(i + 1)
            val third = word(i + 2)
            val begins = (first in REGIONS && endsWithAny(second, "시군구")) ||
                (first.length >= 3 && endsWithAny(first, "시") && second.length >= 3 && endsWithAny(second, "구군") &&
                    third.length >= 3 && endsWithAny(third, "로길동읍면")) ||
                (first.length >= 3 && endsWithAny(first, "구군") && second.length >= 3 && endsWithAny(second, "로길동읍면") &&
                    isAddressNumber(third))
            if (!begins) {
                i++
                continue
            }
            var j = i
            hide[j++] = true
            while (j < line.size && isAddressPart(line[j])) hide[j++] = true
            i = j
        }
    }

    // ── digits ──

    /**
     * Replaces digits by other digits. A number keeps its length and its grouping (73,000 → 58,214).
     *
     * A date or a time stays one: two digits of it stay what they could have been (a month stays a month, minutes
     * stay minutes), and a year written with a date (2026-12-03, 2026년) is left as it is. Everywhere else nothing of
     * a number is kept but its length and whether it begins with a zero: an amount of 0 does not stay 0.
     *
     * The same number becomes the same number every time it is asked for, so that lines which belong together still
     * do. The digits that come out depend on [random] and the kind of the number, never on what the digits were.
     */
    class Numbers(private val random: Random) {
        private val made = HashMap<String, String>()

        fun replace(word: String): String {
            if (word.none(Character::isDigit)) return word
            val calendar = BooleanArray(word.length)
            for (shape in CALENDAR) for (match in shape.findAll(word)) for (at in match.range) calendar[at] = true
            val out = StringBuilder(word.length)
            var i = 0
            while (i < word.length) {
                val c = word[i]
                if (c in '0'..'9') {
                    var end = i
                    while (end < word.length && word[end] in '0'..'9') end++
                    val run = word.substring(i, end)
                    val inCalendar = (i until end).all { calendar[it] }
                    val year = run.length == 4 && (run.startsWith("19") || run.startsWith("20")) &&
                        (inCalendar || (end < word.length && word[end] == '년'))
                    // A group of a number written with separators: the 000 of 73,000 or of 1.234.000.
                    val group = run.length == 3 && i >= 2 && (word[i - 1] == ',' || word[i - 1] == '.') && word[i - 2] in '0'..'9'
                    out.append(
                        when {
                            year -> run
                            inCalendar && run.length <= 2 -> made.getOrPut("c$run") { other(run) { calendar(run) } }
                            group -> made.getOrPut("g$run") { other(run) { String(CharArray(3) { digit(0, 9) }) } }
                            else -> made.getOrPut("p$run") { other(run) { plain(run) } }
                        },
                    )
                    i = end
                } else if (Character.isDigit(c)) {
                    // A digit of another script: another digit of that script.
                    out.append((c.code - Character.digit(c, 10) + random.nextInt(10)).toChar())
                    i++
                } else {
                    out.append(c)
                    i++
                }
            }
            return out.toString()
        }

        /** Another number than [run]; the same one only when its kind has no other. */
        private fun other(run: String, draw: () -> String): String {
            repeat(TRIES) {
                val made = draw()
                if (made != run) return made
            }
            return draw()
        }

        /** One or two digits of a date or a time. */
        private fun calendar(run: String): String {
            val value = run.toInt()
            if (run.length == 1) return if (value == 0) "0" else digit(1, 9).toString()
            val range = when {
                value == 0 -> 0..0
                value <= 12 -> 1..12
                value <= 23 -> 13..23
                // Never 29 to 31, so that a day stays a day in every month.
                value <= 31 -> 24..28
                value <= 59 -> 32..59
                else -> 60..99
            }
            return "%02d".format(range.first + random.nextInt(range.last - range.first + 1))
        }

        /** Any other number: only its length stays, and a zero it begins with. A single digit never stays or becomes 0. */
        private fun plain(run: String): String {
            if (run.length == 1) return digit(1, 9).toString()
            return String(CharArray(run.length) { at -> if (at > 0) digit(0, 9) else if (run[0] == '0') '0' else digit(1, 9) })
        }

        private fun digit(from: Int, to: Int): Char = '0' + (from + random.nextInt(to - from + 1))

        private companion object {
            const val TRIES = 8

            /** What a date or a time looks like inside one word. An account or a tracking number (1180-27) is none. */
            val CALENDAR = listOf(
                // 14:22, 9:05:30
                Regex("(?<![0-9:])[0-9]{1,2}:[0-9]{2}(?::[0-9]{2})?(?![0-9:])"),
                // 12/03, 12-03, 2026-12-03, 2026/12/03
                Regex("(?<![0-9*/.-])(?:(?:19|20)[0-9]{2}[-/.])?[0-9]{1,2}[-/][0-9]{1,2}(?![-/.]?[0-9])"),
                // 2026.12.03
                Regex("(?<![0-9*/.-])(?:19|20)[0-9]{2}\\.[0-9]{1,2}\\.[0-9]{1,2}(?![-/.]?[0-9])"),
                // 12월, 3일, 14시, 22분, and the first number of 17~19시
                Regex("(?<![0-9,.])[0-9]{1,2}(?=[월일시분초])"),
                Regex("(?<![0-9,.])[0-9]{1,2}(?=~[0-9]{1,2}[월일시분초])"),
            )
        }
    }
}
