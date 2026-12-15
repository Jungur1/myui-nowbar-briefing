package com.jungur1.todobriefing.domain

/**
 * 한국어 줄바꿈 보정.
 *
 * Android 기본 줄바꿈은 한글 음절 사이 어디서나 줄을 나눌 수 있어서
 * "챙기세요"가 "챙기세" / "요"처럼 단어 중간에서 끊긴다.
 * 같은 어절(띄어쓰기로 나뉜 덩어리) 안의 한글 사이에 WORD JOINER(U+2060)를 넣어
 * 줄바꿈이 띄어쓰기 위치에서만 일어나게 한다. 화면에는 보이지 않는 문자다.
 * 한 어절이 한 줄보다 길면 시스템이 알아서 강제로 나눈다.
 */
object KoreanLineBreak {

    const val WORD_JOINER = '\u2060'

    fun keepWords(text: String): String {
        if (text.length < 2) return text
        val sb = StringBuilder(text.length + text.length / 2)
        for (i in text.indices) {
            val c = text[i]
            if (i > 0 && isHangul(text[i - 1]) && isHangul(c)) {
                sb.append(WORD_JOINER)
            }
            sb.append(c)
        }
        return sb.toString()
    }

    /** 표시용 문자열에서 보정 문자를 걷어 낸다(복사·비교용). */
    fun strip(text: String): String = text.replace(WORD_JOINER.toString(), "")

    private fun isHangul(c: Char): Boolean =
        c in '\uAC00'..'\uD7A3' || c in '\u1100'..'\u11FF' || c in '\u3130'..'\u318F'
}
