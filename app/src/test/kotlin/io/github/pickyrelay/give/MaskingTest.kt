package io.github.pickyrelay.give

import io.github.pickyrelay.give.Masking.Joined
import io.github.pickyrelay.give.Masking.Numbers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class MaskingTest {
    private fun numbers(seed: Long = 7) = Numbers(Random(seed))

    private fun words(raw: String, hints: List<String> = emptyList(), seed: Long = 7) = Masking.words(raw, numbers(seed), hints)

    /** The words as they are posted when the person changes nothing. */
    private fun posted(raw: String, hints: List<String> = emptyList(), seed: Long = 7): String =
        words(raw, hints, seed).let { w -> Masking.compose(w) { w[it].hidden } }

    /** [text] with every digit made a 9, so that two texts can be compared by their shape. */
    private fun shape(text: String): String = text.replace(Regex("[0-9]"), "9")

    // ── digits ──

    @Test
    fun everyDigitBecomesAnotherAndTheShapeStays() {
        val raw = "[Web발신] 농협 입금73,000원 352-****-1180-27 잔액1,204,500원"
        for (seed in 1L..200L) {
            val out = posted(raw, seed = seed)
            assertEquals(shape(raw), shape(out))
            assertTrue(out, out.startsWith("[Web발신] 농협 입금"))
            // No run of digits is what it was.
            val before = Regex("[0-9]+").findAll(raw).map { it.value }.toList()
            val after = Regex("[0-9]+").findAll(out).map { it.value }.toList()
            assertEquals(before.size, after.size)
            before.zip(after).forEach { (was, now) -> assertNotEquals("$out keeps $was", was, now) }
            assertTrue(out, "-****-" in out)
        }
    }

    @Test
    fun nothingOfANumberStaysButItsLength() {
        // Over many tries every digit turns up in every place but the first, which is never 0: a number keeps its length.
        val seen = Array(5) { HashSet<Char>() }
        for (seed in 1L..500L) numbers(seed).replace("73912").forEachIndexed { at, c -> seen[at] += c }
        assertEquals(('1'..'9').toSet(), seen[0])
        for (at in 1..4) assertEquals(('0'..'9').toSet(), seen[at])
    }

    @Test
    fun anAmountOfZeroDoesNotStayZero() {
        for (seed in 1L..200L) {
            val out = numbers(seed).replace("잔액0원")
            assertTrue(out, Regex("잔액[1-9]원").matches(out))
            // And no other single digit becomes 0, so a 0 in what is posted never tells of a 0.
            assertTrue(Regex("[1-9]건").matches(numbers(seed).replace("3건")))
        }
    }

    @Test
    fun aGroupOfThousandsIsAnyThreeDigits() {
        val seen = HashSet<String>()
        for (seed in 1L..300L) {
            val out = numbers(seed).replace("73,000원")
            assertTrue(out, Regex("[1-9][0-9],[0-9]{3}원").matches(out))
            seen += out.substring(3, 6)
        }
        assertTrue("the zeros of 73,000 must not stay zeros", seen.size > 100)
    }

    @Test
    fun aZeroANumberBeginsWithStays() {
        for (seed in 1L..100L) {
            assertTrue(Regex("0[0-9]{2}").matches(numbers(seed).replace("007")))
            assertTrue(Regex("No\\.0[0-9]{3}").matches(numbers(seed).replace("No.0042")))
        }
    }

    @Test
    fun aDateAndATimeStayOnes() {
        for (seed in 1L..300L) {
            val n = numbers(seed)
            val (month, day) = n.replace("03/17").split("/").map(String::toInt)
            assertTrue(month in 1..12 && day in 13..23)
            val (hour, minute) = n.replace("14:22").split(":").map(String::toInt)
            assertTrue(hour in 13..23 && minute in 13..23)
            val late = n.replace("23:59:07").split(":").map(String::toInt)
            assertTrue(late[0] in 13..23 && late[1] in 32..59 && late[2] in 1..12)
            // 29 to 31 never come out, so the day exists in every month.
            assertTrue(n.replace("12-31").split("-")[1].toInt() in 24..28)
            assertEquals("00", n.replace("09:00").split(":")[1])
            assertTrue(Regex("(0[1-9]|1[0-2])월").matches(n.replace("12월")))
            assertTrue(Regex("[1-9]일").matches(n.replace("3일")))
            assertTrue(Regex("(1[3-9]|2[0-3])~(1[3-9]|2[0-3])시에").matches(n.replace("17~19시에")))
        }
    }

    @Test
    fun aYearWrittenWithADateIsLeftAsItIs() {
        for (seed in 1L..50L) {
            val n = numbers(seed)
            assertTrue(n.replace("2026-12-03").startsWith("2026-"))
            assertTrue(n.replace("2026/12/03").startsWith("2026/"))
            assertTrue(n.replace("2026.12.03").startsWith("2026."))
            assertEquals("2026년", n.replace("2026년"))
            // An amount that happens to look like a year is not kept.
            assertNotEquals("2026원", n.replace("2026원"))
            assertNotEquals("2,026원", n.replace("2,026원"))
        }
    }

    @Test
    fun anAccountOrATrackingNumberIsNoDate() {
        // Their two-digit parts are any two digits, not "what a day could be".
        val ends = HashSet<String>()
        val parts = HashSet<String>()
        for (seed in 1L..400L) {
            ends += numbers(seed).replace("352-****-1180-27").takeLast(2)
            parts += numbers(seed).replace("5820-11-3096").substring(5, 7)
        }
        assertTrue(ends.size > 60)
        assertTrue(parts.size > 60)
    }

    @Test
    fun theSameNumberBecomesTheSameNumberWithinOneContribution() {
        val n = numbers()
        val first = n.replace("입금73,000원")
        assertEquals(first, n.replace("입금73,000원"))
        assertEquals(n.replace("1180"), n.replace("1180"))
        // Another contribution gets other numbers.
        assertNotEquals((1L..20L).map { numbers(it).replace("7391204") }.toSet().size, 1)
    }

    @Test
    fun digitsOfOtherScriptsAreReplacedToo() {
        val out = numbers().replace("１２３ ٣٤")
        assertEquals("１２３ ٣٤".length, out.length)
        assertTrue(out[0] in '０'..'９' && out[4] in '٠'..'٩')
        val seen = (1L..200L).map { numbers(it).replace("５") }.toSet()
        assertEquals(10, seen.size)
    }

    // ── words ──

    @Test
    fun wordsKeepTheirLinesAndBlanksBecomeOneSpace() {
        val w = words("입금\t알림\r\n  홍길동   고객님의  상품이\n\n오늘 도착")
        assertEquals(listOf("입금", "알림", "홍길동", "고객님의", "상품이", "오늘", "도착"), w.map { it.text })
        assertEquals(listOf(Joined.START, Joined.SPACE, Joined.LINE, Joined.SPACE, Joined.SPACE, Joined.LINE, Joined.SPACE), w.map { it.joined })
        assertEquals("입금 알림\n○○○ 고객님의 상품이\n오늘 도착", Masking.compose(w) { w[it].hidden })
        // The person shows the name again, and hides another word.
        assertEquals("입금 알림\n홍길동 고객님의 ○○○\n오늘 도착", Masking.compose(w) { it == 4 })
    }

    @Test
    fun whatCannotBePostedIsLeftOut() {
        val w = words("a\u0000b\u200Bc \uD83C\uDF81 x\uD83Cy \u0007 z\u2028w")
        assertEquals(listOf("abc", "\uD83C\uDF81", "xy", "z", "w"), w.map { it.text })
        assertEquals(Joined.LINE, w.last().joined)
        val text = Masking.compose(w) { false }
        assertTrue(Contributions.isText(text))
        assertEquals(emptyList<Masking.Word>(), words(" \n\t\u200B "))
    }

    @Test
    fun aNameBeforeAnHonorificIsHiddenToBeginWith() {
        assertEquals("○○○ 고객님의 상품이 도착했습니다", posted("홍길동 고객님의 상품이 도착했습니다"))
        assertEquals("○○○님 안녕하세요", posted("홍길동님 안녕하세요"))
        assertEquals("○○○님께서 보내셨습니다", posted("김철수님께서 보내셨습니다"))
        assertEquals("○○○씨 ○○○ 씨", posted("길동씨 홍길동 씨"))
        assertEquals("○○○님 ○○○ ○○○님", posted("홍*동님 김○○ 이**님"))
        // The honorific is a word of its own in the preview, joined to the name without a space.
        val w = words("홍길동님의 택배")
        assertEquals(listOf("홍길동", "님의", "택배"), w.map { it.text })
        assertEquals(listOf(Joined.START, Joined.GLUED, Joined.SPACE), w.map { it.joined })
        assertEquals(listOf(true, false, false), w.map { it.hidden })
        // The person can show it again.
        assertEquals("홍길동님의 택배", Masking.compose(w) { false })
    }

    @Test
    fun wordsThatOnlyLookLikeIt() {
        for (plain in listOf("고객님 안녕하세요", "회원님의 주문", "선생님께", "오늘 날씨", "아저씨", "담당자님 확인", "손님")) {
            assertEquals(plain, posted(plain))
        }
    }

    @Test
    fun namesAfterAnEnglishGreeting() {
        assertEquals("Dear ○○○ ○○○ your parcel", posted("Dear John Smith your parcel"))
        assertEquals("Hi ○○○ your code", posted("Hi Maria, your code"))
        assertEquals("Hello there", posted("Hello there"))
        assertEquals("Mr. ○○○ called", posted("Mr. Kim called"))
    }

    @Test
    fun phoneNumbersAreHiddenAndBusinessNumbersAreNot() {
        assertEquals("문의 ○○○ 또는 ○○○", posted("문의 010-1234-5678 또는 (02-123-4567)"))
        assertEquals("○○○ ○○○", posted("+821012345678 01012345678"))
        for (kept in listOf("1588-2100", "352-****-1180-27", "5820-1174-3096", "03/17", "0.5%", "00700")) {
            assertEquals(shape(kept), shape(posted(kept)))
        }
    }

    @Test
    fun aKoreanAddressIsHidden() {
        assertEquals("배송지 ○○○ ○○○ ○○○ ○○○ ○○○ 도착", posted("배송지 서울 강남구 테헤란로 123 4층 도착"))
        assertEquals("○○○ ○○○ ○○○ ○○○ 에 도착", posted("성남시 분당구 판교로 235, 에 도착"))
        assertEquals("○○○ ○○○ ○○○ 앞", posted("마포구 월드컵로 12-3 앞"))
        // Words that merely end like parts of an address are left alone.
        val plain = "입금시 수수료로 500원 출금"
        assertEquals(shape(plain), shape(posted(plain)))
        assertEquals("오늘도 친구 집으로", posted("오늘도 친구 집으로"))
    }

    @Test
    fun linksAndMailAddressesAreHiddenForGood() {
        val w = words("배송 조회 https://example.com/t/AbCd 또는 han.gl/Xy12 문의 help@example.com 끝")
        val locked = w.filter { it.locked }
        assertEquals(3, locked.size)
        assertTrue(locked.all { it.hidden })
        // Even when the person tries to show them, they are posted hidden: the relay would refuse them.
        val text = Masking.compose(w) { false }
        assertEquals("배송 조회 ○○○ 또는 ○○○ 문의 ○○○ 끝", text)
        assertFalse(Contributions.hasLink(text) || Contributions.hasMailAddress(text))
    }

    @Test
    fun whatARecipeReadAsANameIsHidden() {
        assertEquals("입금 ○○○ 잔액", shape(posted("입금 김영희 잔액", hints = listOf("김영희"))))
        assertEquals("○○○ ○○○ 입금", posted("주식회사 가나다 입금", hints = listOf("주식회사 가나다")))
        // A hint of one letter would hide half the text: it is not used.
        assertEquals("가 나 다", posted("가 나 다", hints = listOf("가")))
    }

    @Test
    fun aNameByItselfInATextAboutMoneyIsHidden() {
        val same = { raw: String -> posted(raw).replace(Regex("[0-9]"), "9") }
        assertEquals("[Web발신]\n농협 입금99,999원\n99/99 99:99\n999-****-9999-99 ○○○\n잔액999,999원", same("[Web발신]\n농협 입금73,000원\n12/18 09:12\n352-****-4054-93 홍길동\n잔액123,189원"))
        // Wherever it stands, and joined to what is no name.
        for ((raw, out) in listOf(
            "홍길동 입금 50,000원 잔액 70,000원" to "○○○ 입금 99,999원 잔액 99,999원",
            "홍길동입금 30,000원" to "○○○입금 99,999원",
            "타행이체홍길동 30,000원" to "타행이체○○○ 99,999원",
            "입금 30,000원 홍길동(월세)" to "입금 99,999원 ○○○(월세)",
            "[하나은행] 홍길동에게 30,000원을 보냈어요 송금 완료" to "[하나은행] ○○○에게 99,999원을 보냈어요 송금 완료",
            "예금주:홍길동 계좌 110-123" to "예금주:○○○ 계좌 999-999",
            // Two letters, two family names, a family name by itself, a name from abroad, a nickname.
            "김산 20,000원 입금" to "○○○ 99,999원 입금",
            "남궁민수 20,000원 입금" to "○○○ 99,999원 입금",
            "홍 길동 20,000원 입금" to "○○○ ○○○ 99,999원 입금",
            "홍 길 동 20,000원 입금" to "○○○ ○○○ ○○○ 99,999원 입금",
            "응우옌티흐엉 20,000원 입금" to "○○○ 99,999원 입금",
            "NGUYEN VAN A 20,000원 입금" to "○○○ ○○○ ○○○ 99,999원 입금",
            "입금 20,000원 철수엄마" to "입금 99,999원 ○○○",
            // Names that begin with a word such texts are made of.
            "입금 20,000원 이자영" to "입금 99,999원 ○○○",
            "입금 20,000원 하나은" to "입금 99,999원 ○○○",
            "입금 20,000원 정상은" to "입금 99,999원 ○○○",
        )) assertEquals(out, same(raw))
    }

    @Test
    fun whatTextsAboutMoneyAreMadeOfStays() {
        for (plain in listOf(
            "[Web발신] 국민 입금취소 50,000원 체크카드승인 잔액1,204,500원",
            "3월분 관리비 30,000원 자동이체 완료",
            "요금 73,000원이 정상적으로 출금되었습니다. 이용해 주셔서 감사합니다",
            "카드대금 73,000원이 01/15 출금 예정입니다. 잔액을 확인해 주세요",
            "고객님의 카드 결제가 취소되었습니다",
            "[부림저축은행] 급여 1,500,000원 입금 거래후잔액 2,000,000원",
            "KB국민카드 일시불 12,000원 승인 ATM 출금가능금액 10,000원",
            "Your payment of \$50 to your card is due. Reply STOP to end",
            "You've paid your balance",
        )) assertEquals(shape(plain), shape(posted(plain)))
    }

    @Test
    fun aNameInItsPlaceIsHiddenInAnyText() {
        assertEquals("받는분 ○○○ 상품이 오늘 도착합니다", posted("받는분 홍길동 상품이 오늘 도착합니다"))
        assertEquals("받는 분: ○○○\n보내는 분 ○○○", posted("받는 분: 홍길동\n보내는 분 김철수"))
        assertEquals("담당 기사 ○○○ ○○○ 배송 예정", posted("담당 기사 김철수 010-1234-5678 배송 예정"))
        assertEquals("○○○ 기사님이 오늘 배송합니다", posted("김철수 기사님이 오늘 배송합니다"))
        assertEquals("[예시택배] ○○○기사님 배송출발", posted("[예시택배] 김철수기사님 배송출발"))
        assertEquals("예약 안내 환자명: ○○○", posted("예약 안내 환자명: 홍길동"))
        for (plain in listOf("배송 기사님이 오늘 방문합니다", "택배기사님 배송출발", "담당 부서로 문의 바랍니다", "담당 직원이 연락 드립니다", "기사 배정 완료")) assertEquals(plain, posted(plain))
    }

    @Test
    fun namesAroundMoneyInEnglish() {
        assertEquals("You sent \$99.99 to ○○○ ○○○ Reply STOP to end", posted("You sent \$50.00 to John Smith. Reply STOP to end").replace(Regex("[0-9]"), "9"))
        assertEquals("○○○ ○○○ sent you \$99 with Zelle", posted("JOHN SMITH sent you \$50 with Zelle").replace(Regex("[0-9]"), "9"))
        assertEquals("You paid ○○○ ○○○ \$99", posted("You paid Maria Garcia \$20").replace(Regex("[0-9]"), "9"))
        assertEquals("Deposit of \$99 from ○○○ ○○○ ○○○ ○○○ posted", posted("Deposit of \$50 from MARIA DE LA CRUZ posted").replace(Regex("[0-9]"), "9"))
    }

    @Test
    fun theTitleSaysWhatKindOfTextItIs() {
        val body = "홍길동 → 내 통장"
        val w = Masking.words(body, numbers(), all = "입금 50,000원\n$body")
        assertEquals("○○○ → 내 통장", Masking.compose(w) { w[it].hidden })
        // The person can show every word again, and then it is the text as it was.
        assertEquals(body, Masking.compose(w) { false })
    }

    @Test
    fun noMoreWordsThanFitAreKept() {
        val long = (1..3000).joinToString(" ") { "낱말" }
        val w = Masking.words(long, numbers(), maxLength = Contributions.MAX_TEXT)
        // Counted as if every word were hidden (○○○ is longer than 낱말), so that hiding more never makes it too long.
        val allHidden = Masking.compose(w) { true }
        assertTrue(allHidden.length <= Contributions.MAX_TEXT)
        assertTrue(allHidden.length > Contributions.MAX_TEXT - 4)
        assertTrue(Masking.compose(w) { false }.length < allHidden.length)
        assertEquals(500, w.size)
        val short = Masking.words("a b c", numbers(), maxLength = 8)
        assertTrue(Masking.compose(short) { true }.length <= 8)
    }

    @Test
    fun theNameOfAnAppAsAContributionCarriesIt() {
        assertEquals("NH올원뱅크", Masking.label(" NH올원뱅크\n"))
        assertEquals("My 'App'", Masking.label("My `App`"))
        assertEquals("가".repeat(60), Masking.label("가".repeat(80)))
        assertNull(Masking.label(""))
        assertNull(Masking.label(null))
        assertNull(Masking.label("www.example.com"))
        assertEquals("Booking.com", Masking.label("Booking.com"))
        assertEquals("🎁".repeat(60), Masking.label("🎁".repeat(61)))
    }

    @Test
    fun whateverComesInWhatGoesOutIsAContributionTheRelayTakes() {
        val random = Random(42)
        val alphabet = "가나다님씨 a.b/c@d 0123456789,-:/*\n\t`<>\u0000\u200B\uD83C\uDF81\uD83C홍길동 고객님 서울 강남구 로 www. :// 원".toCharArray()
        repeat(500) {
            val raw = String(CharArray(1 + random.nextInt(120)) { alphabet[random.nextInt(alphabet.size)] })
            val w = Masking.words(raw, Numbers(random))
            if (w.isEmpty()) return@repeat
            for (hidden in listOf(true, false)) {
                val text = Masking.compose(w) { hidden || w[it].hidden }
                val c = Contribution("com.example.app", "Example", null, "KR", "ko", listOf(Contribution.Sample(null, text)), "0".repeat(64))
                assertNull("$raw → $text", Contributions.problem(c.toJson()))
            }
        }
    }
}
