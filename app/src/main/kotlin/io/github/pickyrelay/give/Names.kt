package io.github.pickyrelay.give

/**
 * Finding names that no honorific gives away ([Masking] hides what is found before the person sees the preview).
 *
 * A text about money carries the name of whoever paid all by itself: "352-****-4054-93 홍길동". Nothing tells such a
 * name from any other word, so there it is the other way round: every short word such texts are not known to be made
 * of is hidden. In any other text only the places where a name belongs are: after "받는분", before "기사님".
 *
 * Hiding one word too many costs little, the person shows it again by pressing it. A name that stays is public.
 */
internal object Names {
    /** A piece of a word: the name in it, or what stands before or after the name. */
    data class Part(val text: String, val hidden: Boolean)

    private val MONEY = listOf(
        "입금", "출금", "이체", "송금", "잔액", "승인", "결제", "예금", "인출", "계좌", "납부", "환불", "충전",
        "deposit", "withdraw", "payment", "paid", "transfer", "balance", "debit", "credit", "purchase", "zelle", " sent ", "transaction",
        "$", "£", "€", "₹",
    )

    /** Whether [text] is about money. A notification is asked about as a whole: its title may say so for its text. */
    fun isMoney(text: String): Boolean = text.lowercase().let { all -> MONEY.any { it in all } }

    fun isKorean(text: String): Boolean = text.any(::isHangul)

    /**
     * For each word of [line] its pieces when a name was found in it, else null.
     *
     * @param money the whole text is about money ([isMoney])
     * @param korean the whole text has Korean words ([isKorean])
     */
    fun find(line: List<String>, money: Boolean, korean: Boolean): List<List<Part>?> {
        val latin = latin(line, money, korean)
        val found = line.indices.map { i ->
            if (latin[i]) listOf(Part(line[i], hidden = true)) else korean(line, i, money)
        }.toMutableList()
        if (money) {
            for (i in 0 until line.size - 1) {
                // 홍 길동 and 홍 길 동: the family name stands by itself.
                if (line[i].length != 1 || line[i][0] !in SURNAMES) continue
                val given = found[i + 1]?.first()
                val spaced = i + 2 < line.size && (1..2).all { line[i + it].length == 1 && isHangul(line[i + it][0]) }
                val parts = if (spaced) i..i + 2 else if (given != null && given.hidden && given.text.length == 2) i..i else continue
                for (at in parts) found[at] = listOf(Part(line[at], hidden = true))
            }
        }
        return found
    }

    // ── Korean ──

    private fun isHangul(c: Char): Boolean = c in '\uAC00'..'\uD7A3'

    private fun isMask(c: Char): Boolean = c == '*' || c == '○' || c == '＊'

    private fun set(words: String): Set<String> = words.split(' ', '\n').filter { it.isNotEmpty() }.toSet()

    /** Words right after which a name is written. */
    private val LABELS = set(
        """
        받는분 받는이 받는사람 받으시는분 받으실분 받으신분 보낸분 보낸이 보낸사람 보내는분 보내는이 보내는사람 보내신분 수령인 수취인 수신인 발신인 발송인
        예금주 예금주명 입금자 입금자명 입금인 송금인 의뢰인 주문자 주문자명 주문인 구매자 구매자명 예약자 예약자명 신청인 신청자 환자 환자명 보호자 성명 이름 성함
        고객명 회원명 가입자 계약자 피보험자 명의 명의자 담당자 담당 담당기사 배송기사 택배기사 배달기사 집배원 대표자 학생 학생명 원생 자녀 방문자 참석자 수험생 기사
        """.trimIndent(),
    )
    private val LABEL_BEGINNINGS = set("받는 받으실 받으신 받으시는 보낸 보내는 보내신")

    /** Words right before which a name is written. 님 and 씨 are [Masking]'s own. */
    private val TITLES = set(
        """
        기사 선생 대리 과장 차장 부장 팀장 실장 원장 점장 소장 이사 대표 교수 강사 상담원 상담사 매니저 설계사 집배원 배송원 배달원 택배원 간호사 의사 약사 변호사 세무사
        고객 회원 학생 환자 원생 어린이 보호자 학부모 외
        """.trimIndent(),
    )

    private val SURNAMES =
        "김이박최정강조윤장임한오서신권황안송류유전홍고문손양배백허남심노하곽성차주우구민진나지엄원채천방공현함변염여추도소석선설마길연위표명기반왕금옥육인맹제모탁국어은편용예경봉사부가복태목형피두감음빈동온호범좌팽승간상시갈단견당".toSet()

    /** Banks and cards, as texts write them. */
    private val BANKS = set(
        """
        농협 농협은행 엔에이치 축협 수협 신협 국민 신한 우리 하나 기업 산업 외환 제일 한국 씨티 시티 대구 부산 경남 광주 전북 제주 카카오 케이 토스 우체국 새마을 새마을금고 금고 산림
        산림조합 조합 저축 저축은행 상호저축 은행 증권 투자 투자증권 미래에셋 삼성 현대 롯데 비씨 키움 유안타 메리츠 교보 대신 한화 한투 신영 유진 이베스트 네이버 페이코 쿠팡 배민 당근
        체크 신용 카드 카드사 뱅크 페이 머니 포인트 캐피탈 보험 생명 화재 금융 은행권 아이엠 에스씨 케이비 엘지 비자 마스터
        """.trimIndent(),
    )

    /** What moves money, as the first part of a word: 입금액, 출금일시, 이체수수료. */
    private val MOVES = set("입금 출금 입출금 이체 송금 결제 승인 거래 취소 사용 이용 납부 환불 충전 인출 지급 수납 적립 매입 청구 입금취소 출금취소 승인취소")
    private val MOVE_ENDINGS = set("액 일 시 분 후 전 건 자 중 용 명 금 처 내역 일시 시각 시간 금액 번호 계좌 은행")

    /** Other words texts about money are made of. */
    private val PLAIN = set(
        """
        잔액 잔고 금액 합계 총액 누계 누적 누적액 누적금액 한도 잔여 잔여한도 한도액 가능 가능액 가능금액 출금가능 수수료 이자 원금 원리금 세금 세후 세전 부가세 공과금 관리비 전기 가스 수도 통신비 통신 요금
        급여 상여 상여금 월급 연금 수당 보너스 배당 배당금 장학금 지원금 보조금 환급 환급금 정산 정산금 대금 물품 물품대금 회비 월세 전세 보증금 임대료 용돈 보험료 등록금 수강료
        계좌 계좌번호 통장 모임 모임통장 생활비 예금 적금 대출 대출금 금리 상환 만기 만기일 해지 개설 가입 신규 연장 자동 자동이체 자동납부 정기 예약 예약이체 즉시 실시간 지연 대량 일괄
        타행 당행 타행환 타행이체 전자금융 전자 금융 인터넷 인터넷뱅킹 모바일 모바일뱅킹 스마트 스마트폰 스마트뱅킹 폰뱅킹 텔레뱅킹 펌뱅킹 오픈 오픈뱅킹 뱅킹 창구 현금 현금지급기 수표 대체 공동망 간편 간편송금
        정상 정상적 정정 정상입금 정정입금 거절 실패 성공 완료 처리 진행 예정 미납 연체 부족 잔액부족 한도초과 초과 차감 공제 보류 오류 불가 제한 정지 해제 변경 등록 확인 조회 신청 접수 발급 재발급
        일시불 할부 개월 무이자 해외 국내 국외 국제 승인번호 전표 매출 매입 가맹점 가맹점명 본점 지점 영업점 적요 메모 내용 내역 구분 종류 상태 결과
        부서 직원 센터 지정 배정 연락 연락처 병원 학교 학원 매장 교사 확정 방문예정 배송예정 도착예정
        본인 고객 회원 고객님 회원님 손님 고객센터 콜센터 상담 상담원 문의 전화 전화번호 번호 대표번호 은행명 카드번호 비밀번호 보안 인증
        발신 수신 국외발신 국제발신 해외발신 국내발신 광고 무료 거부 수신거부 무료거부 무료수신거부 알림 안내 공지 통지 알림톡 문자 서비스 메시지 앱 어플 바로가기 홈페이지 설정
        오늘 내일 어제 금일 명일 익일 당일 전일 전월 당월 금월 익월 이번 이번달 지난 지난달 다음 다음달 매월 매일 매주 오전 오후 월요일 화요일 수요일 목요일 금요일 토요일 일요일 영업일 공휴일 기한 기간 날짜 일자 일시 시간 시각 이후 이전 이내
        상품 상품명 주문 주문번호 배송 배송지 배송비 도착 출고 발송 택배 운송장 수령 선물 쿠폰 할인 혜택 적립금 마일리지 이벤트 구매 구매확정 판매 판매자 구매자 주차 주유 교통 후불교통 대중교통 버스 지하철 택시 편의점 식당
        감사 부탁 바랍 바람 안녕 관련 관련된 해당 기타 총 전체 일부 최근 현재 최종 기준 포함 제외 별도 추가 자세한 모든 각종 또는 그리고 및 단 까지 부터 에서 으로 방문 이용 이용해 사용 필요 가능한 없음 있음 미사용 내주신 보내주신
        """.trimIndent(),
    ) + LABELS + TITLES

    private val KNOWN: Set<String> = PLAIN + BANKS + MOVES + MOVES.flatMap { move -> MOVE_ENDINGS.map { move + it } }
    private val LONGEST = KNOWN.maxOf { it.length }

    /** What ends a firm that handles money, whatever stands before it. */
    private val FIRMS = listOf("은행", "금고", "증권", "카드", "뱅크", "페이", "캐피탈", "보험", "생명", "화재", "조합", "농협", "수협", "신협", "축협")

    /** What a verb ends with and a name does not. */
    private val VERBS = listOf(
        "니다", "세요", "어요", "아요", "해요", "돼요", "에요", "예요", "네요", "까요", "려요", "시오", "하고", "하는", "하신", "하실", "하여", "해서", "하면",
        "셔서", "주신", "하기", "하지", "시기", "되어", "되는", "되면", "되지", "된", "않은", "않는", "있는", "없는", "있어", "없어", "으며", "했다", "됐다", "한다", "된다",
    )

    /** What makes a verb of a known word: 확인해, 입금된, 취소됨. */
    private val DOING = "해한할함하됨된될되돼했됐"

    /** What follows a word without a space. One that needs a consonant before it, or none, is taken only after that. */
    private val PARTICLES = listOf("에서", "에게", "께서", "부터", "까지", "으로", "이나", "이며", "만", "에", "의", "도", "시", "은", "이", "을", "과", "는", "가", "를", "와", "로")
    private const val AFTER_CONSONANT = "은이을과"
    private const val AFTER_VOWEL = "는가를와"

    /** Known words that are the beginning of a name, too: 정상은 and 신용이 are people more often than not. */
    private val LIKE_A_NAME = set("정상 신용 전기 성공 이자 이용 한도 하나 우리 신한 기업")

    /** What is counted: it follows a number without a space. */
    private val UNITS = listOf("개월", "만원", "천원", "억원", "달러", "원", "월", "일", "시", "분", "초", "회", "건", "개", "년", "차", "번", "명", "점", "만", "억", "주", "층", "호", "동")

    /** [run] is made of nothing but words texts about money are made of (타행입금취소). */
    fun isMadeOfKnown(run: String): Boolean {
        val reached = BooleanArray(run.length + 1)
        reached[0] = true
        for (from in run.indices) {
            if (!reached[from]) continue
            for (to in from + 1..minOf(run.length, from + LONGEST)) if (run.substring(from, to) in KNOWN) reached[to] = true
        }
        return reached[run.length]
    }

    private fun endsInConsonant(c: Char): Boolean = isHangul(c) && (c - '\uAC00') % 28 != 0

    /** [run] is no name: a known word, with what may follow it, a verb, or a bank. */
    private fun isPlain(run: String): Boolean {
        val bare = run.trim(::isMask)
        if (bare.isEmpty()) return true
        if (bare.length < 2) return run.length < 2
        if (isMadeOfKnown(bare)) return true
        if (bare.any(::isMask)) return false
        if (VERBS.any { bare.length > it.length && bare.endsWith(it) }) return true
        if (bare.last() in DOING && bare.dropLast(1).let { it !in LIKE_A_NAME && isMadeOfKnown(it) }) return true
        for (particle in PARTICLES) {
            if (bare.length < particle.length + 2 || !bare.endsWith(particle)) continue
            val stem = bare.dropLast(particle.length)
            val last = particle.last()
            if (particle.length == 1 && last in AFTER_CONSONANT && (!endsInConsonant(stem.last()) || stem in LIKE_A_NAME)) continue
            if (particle.length == 1 && last in AFTER_VOWEL && endsInConsonant(stem.last())) continue
            if (isMadeOfKnown(stem)) return true
        }
        val firm = FIRMS.firstOrNull { bare.length > it.length && bare.endsWith(it) } ?: return false
        val stem = bare.dropLast(firm.length)
        return !(stem.length == 3 && stem[0] in SURNAMES)
    }

    /**
     * Where the name is in [run], a run of Korean letters: all of it, or what is left when known words before and
     * after it are taken away (홍길동입금, 타행이체홍길동). Null when there is none.
     */
    private fun nameIn(run: String): IntRange? {
        if (run.length < 2 || run.none(::isHangul) || isPlain(run)) return null
        val whole = run.indices
        // A name before a particle: 홍길동에게.
        for (particle in PARTICLES) if (particle.length == 2 && run.length in 4..6 && run.endsWith(particle)) return 0 until run.length - 2
        var best: IntRange? = null
        for (from in 0..run.length - 2) {
            if (from > 0 && !isMadeOfKnown(run.substring(0, from))) continue
            for (to in from + 2..run.length) {
                if (from == 0 && to == run.length) continue
                if (to < run.length && !isMadeOfKnown(run.substring(to))) continue
                val left = run.substring(from, to)
                if (left.length > 4 || left.none(::isHangul)) continue
                // A short word is taken apart only when what is left begins as a name does: 이자영희 is not 이자 and 영희.
                if (run.length <= 4 && left.first() !in SURNAMES && !isMask(left.first())) continue
                if (best == null || left.length > best.last - best.first + 1) best = from until to
            }
        }
        return best ?: whole
    }

    /** Two to four letters that begin as a name does and are no known word. */
    private fun isLikeAName(run: String): Boolean = run.length in 2..4 && run.first() in SURNAMES && !isPlain(run)

    private fun isLabel(word: String): Boolean {
        val bare = word.trim { !isHangul(it) }
        return bare in LABELS || (bare.length > 3 && bare.last() in "은는이가" && bare.dropLast(1) in LABELS)
    }

    private fun isTitle(word: String): Boolean = TITLES.any { title ->
        word.startsWith(title) && (word.length == title.length || !isHangul(word[title.length]) || word.startsWith("님", title.length))
    }

    /** The pieces of word [at] of [line], or null when it holds no name. */
    private fun korean(line: List<String>, at: Int, money: Boolean): List<Part>? {
        val word = line[at]
        if (word.none(::isHangul)) return null
        val before = line.getOrNull(at - 1).orEmpty()
        val split = before.trim { !isHangul(it) } == "분" && line.getOrNull(at - 2).orEmpty().trim { !isHangul(it) } in LABEL_BEGINNINGS
        // What stands right before the next run says that a name comes: a label, in this word or before it.
        var expected = split || (at > 0 && isLabel(before))
        val titled = at + 1 < line.size && isTitle(line[at + 1])
        val found = ArrayList<IntRange>()
        var i = 0
        while (i < word.length) {
            if (!isHangul(word[i]) && !isMask(word[i])) {
                i++
                continue
            }
            val start = i
            while (i < word.length && (isHangul(word[i]) || isMask(word[i]))) i++
            var from = start
            if (start > 0 && word[start - 1].isDigit()) {
                val rest = word.substring(start, i)
                from += UNITS.firstOrNull { rest.startsWith(it) }?.length ?: 0
            }
            val run = word.substring(from, i)
            val label = LABELS.filter { run.startsWith(it) }.maxByOrNull { it.length }
            val title = (2..4).firstOrNull { it < run.length && isLikeAName(run.substring(0, it)) && isTitle(run.substring(it)) }
            val name = when {
                label == run -> null
                label != null && label.length >= 3 && isLikeAName(run.substring(label.length)) -> label.length until run.length
                title != null -> 0 until title
                money || (expected && run.length in 2..4) -> nameIn(run)
                titled && isLikeAName(run) -> run.indices
                else -> null
            }
            expected = label == run
            if (name != null) found += from + name.first..from + name.last
        }
        if (found.isEmpty()) return null
        val out = ArrayList<Part>()
        var done = 0
        for (range in found) {
            if (range.first > done) out += Part(word.substring(done, range.first), hidden = false)
            out += Part(word.substring(range.first, range.last + 1), hidden = true)
            done = range.last + 1
        }
        if (done < word.length) out += Part(word.substring(done), hidden = false)
        return out
    }

    // ── Latin letters ──

    /** Words in Latin letters that texts about money are made of. */
    private val LATIN_KNOWN = set(
        """
        you your we us our the a an it this that i me my account acct a/c checking savings bank card cards debit credit zelle venmo paypal cash app apple google pay stop help text txt reply msg
        alert alerts visa mastercard amex discover chase wells fargo citi citibank capital one u.s. usaa pnc td truist ally schwab fidelity barclays hsbc lloyds natwest santander monzo starling revolut halifax nationwide
        atm cd pos sms mms web usd krw eur gbp jpy cny ach nfc qr ars pin otp id no ref memo am pm et pt ct utc kst mon tue wed thu fri sat sun jan feb mar apr may jun jul aug sep oct nov dec
        kb nh ibk kdb sc keb dgb bnk jb mg sbi ok bc lg sk kt gs cu k im nhbank kbank kakao kakaobank kakaopay toss naver npay payco samsung samsungpay lpay ssgpay hana woori shinhan
        available balance deposit withdrawal payment transfer transaction amount date time total fee from to by on at in for of and or is was has been with
        """.trimIndent(),
    )
    private val LATIN_BEFORE = setOf("from", "to", "sent", "paid")
    private val LATIN_AFTER = setOf("sent", "paid", "requested")
    private const val LATIN_MOST = 5

    private fun latinBare(word: String): String = word.trim('(', ')', '[', ']', '<', '>', '"', '\'', ',', '.', ':', ';', '!', '-', '/', '*')

    private fun isLatin(c: Char): Boolean = c in 'a'..'z' || c in 'A'..'Z' || c in '\u00C0'..'\u024F'

    private fun isLatinWord(word: String): Boolean =
        latinBare(word).let { bare -> bare.isNotEmpty() && isLatin(bare.first()) && bare.all { isLatin(it) || it in ".-'’*" } }

    private fun isLatinKnown(word: String): Boolean {
        // You've and You’re are you.
        val bare = latinBare(word).lowercase().replace('’', '\'')
        return bare in LATIN_KNOWN || bare.substringBefore('\'') in LATIN_KNOWN || word.lowercase().trimEnd(',', ':') in LATIN_KNOWN
    }

    private fun isLatinName(word: String): Boolean = isLatinWord(word) && latinBare(word).first().isUpperCase() && !isLatinKnown(word)

    /**
     * Names in Latin letters in a text about money: after "from" and "to", and around "sent" and "paid". Between
     * Korean words every such word may be one (NGUYEN VAN A), so there all that are not known are.
     */
    private fun latin(line: List<String>, money: Boolean, korean: Boolean): BooleanArray {
        val hide = BooleanArray(line.size)
        if (!money) return hide
        for (i in line.indices) {
            val word = latinBare(line[i]).lowercase()
            if (word in LATIN_BEFORE) {
                var j = i + 1
                while (j < line.size && j <= i + LATIN_MOST && isLatinName(line[j])) {
                    hide[j] = true
                    if (line[j].last() in ",;:!)") break
                    j++
                }
            }
            if (word in LATIN_AFTER) {
                var j = i - 1
                while (j >= 0 && j >= i - LATIN_MOST && isLatinName(line[j]) && line[j].last() !in ",;:!)") hide[j--] = true
            }
        }
        if (!korean) return hide
        for (i in line.indices) {
            if (isLatinName(line[i]) && latinBare(line[i]).length >= 2) hide[i] = true
            // The A of NGUYEN VAN A.
            if (i > 0 && hide[i - 1] && isLatinWord(line[i]) && latinBare(line[i]).length == 1) hide[i] = true
        }
        return hide
    }
}
