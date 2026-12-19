package com.bestphoto.cleaner.data

import android.content.Context
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * 아기·가족 성장 프로필 (선택 입력).
 * 기본 애칭은 일반 문구이며, 생일은 사용자가 앱 설정 시트에서 직접 입력한 값만 로컬에 저장한다.
 * 코드에 특정 유저의 실제 개인정보나 생일이 하드코딩되지 않는다.
 */
data class GrowthProfile(
    val nickname: String = DEFAULT_NICKNAME,
    /** 생일 ISO 문자열(YYYY-MM-DD). null이면 미설정 */
    val birthday: String? = null
) {
    val birthdayDate: LocalDate? get() = Growth.parseDate(birthday)
    val hasBirthday: Boolean get() = birthdayDate != null
    val displayName: String get() = nickname.trim().ifEmpty { DEFAULT_NICKNAME }

    companion object {
        const val DEFAULT_NICKNAME = "우리 아이"
    }
}

/** 성장 월령 계산 (순수 Kotlin · 자가 점검 가능) */
object Growth {

    fun parseDate(text: String?): LocalDate? {
        val t = text?.trim().orEmpty()
        if (t.isEmpty()) return null
        return runCatching { LocalDate.parse(t) }.getOrNull()
            ?.takeIf { it.year in 1900..2100 }
    }

    fun normalize(year: Int, month: Int, day: Int): LocalDate? =
        runCatching { LocalDate.of(year, month, day) }.getOrNull()?.takeIf { it.year in 1900..2100 }

    /** 생일 ~ 기준일 개월 수 (생일 전이면 null) */
    fun ageMonths(birthday: LocalDate, on: LocalDate): Int? {
        if (on.isBefore(birthday)) return null
        return ChronoUnit.MONTHS.between(birthday, on).toInt()
    }

    fun ageDays(birthday: LocalDate, on: LocalDate): Int? =
        if (on.isBefore(birthday)) null else ChronoUnit.DAYS.between(birthday, on).toInt()

    /**
     * 월령 배지 문구.
     * - 1개월 미만: "생후 N일"
     * - 12개월 미만: "생후 N개월"
     * - 12개월 이상: "N살" 또는 "N살 M개월"
     * 생일이 없거나 기준일이 생일 전이면 null.
     */
    fun ageLabel(birthday: LocalDate?, on: LocalDate): String? {
        if (birthday == null) return null
        val days = ageDays(birthday, on) ?: return null
        val months = ageMonths(birthday, on) ?: return null
        return when {
            months < 1 -> "생후 ${days}일"
            months < 12 -> "생후 ${months}개월"
            else -> {
                val years = months / 12
                val rest = months % 12
                if (rest == 0) "${years}살" else "${years}살 ${rest}개월"
            }
        }
    }

    fun ageLabel(birthday: String?, on: LocalDate): String? = ageLabel(parseDate(birthday), on)

    /** 사진 촬영 시각(ms) 기준 월령 배지. 날짜 정보가 없으면 null */
    fun ageLabelAt(birthday: String?, ms: Long, zone: ZoneId = ZoneId.systemDefault()): String? {
        val b = parseDate(birthday) ?: return null
        if (ms <= 0L) return null
        val on = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
        return ageLabel(b, on)
    }

    /** 사용자가 숫자만 입력하면 "YYYY-MM-DD"로 자동 정리 (최대 8자리) */
    fun formatBirthdayDigits(input: String): String {
        val digits = input.filter { it.isDigit() }.take(8)
        return when {
            digits.length <= 4 -> digits
            digits.length <= 6 -> digits.substring(0, 4) + "-" + digits.substring(4)
            else -> digits.substring(0, 4) + "-" + digits.substring(4, 6) + "-" + digits.substring(6)
        }
    }
}

/** 성장 프로필 로컬 저장(SharedPreferences). 기기 밖으로 나가지 않는다. */
class GrowthProfileStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): GrowthProfile {
        val nickname = prefs.getString(KEY_NICKNAME, null)?.trim().orEmpty()
            .ifEmpty { GrowthProfile.DEFAULT_NICKNAME }
        val birthday = Growth.parseDate(prefs.getString(KEY_BIRTHDAY, null))?.toString()
        return GrowthProfile(nickname = nickname, birthday = birthday)
    }

    fun save(profile: GrowthProfile) {
        val cleanNick = profile.nickname.trim().take(24).ifEmpty { GrowthProfile.DEFAULT_NICKNAME }
        val cleanBirthday = Growth.parseDate(profile.birthday)?.toString()
        val editor = prefs.edit().putString(KEY_NICKNAME, cleanNick)
        if (cleanBirthday == null) editor.remove(KEY_BIRTHDAY) else editor.putString(KEY_BIRTHDAY, cleanBirthday)
        editor.apply()
    }

    companion object {
        const val PREFS = "growth_profile"
        private const val KEY_NICKNAME = "nickname"
        private const val KEY_BIRTHDAY = "birthday"

        /** 자가 점검용 순수 직렬화 왕복 */
        fun encode(profile: GrowthProfile): String = JSONObject().apply {
            put("nickname", profile.nickname)
            put("birthday", profile.birthday ?: JSONObject.NULL)
        }.toString()

        fun decode(text: String?): GrowthProfile? = runCatching {
            if (text.isNullOrBlank()) null else {
                val o = JSONObject(text)
                GrowthProfile(
                    nickname = o.optString("nickname", GrowthProfile.DEFAULT_NICKNAME)
                        .trim().take(24).ifEmpty { GrowthProfile.DEFAULT_NICKNAME },
                    birthday = Growth.parseDate(
                        if (!o.has("birthday") || o.isNull("birthday")) null else o.optString("birthday", "")
                    )?.toString()
                )
            }
        }.getOrNull()
    }
}

/** 🕰️ 그해 오늘 — N년 전 같은 날(±windowDays)에 찍은 사진 묶음 */
data class OnThisDayMoment(
    val yearsAgo: Int,
    val label: String,
    val dateLabel: String,
    val photos: List<GalleryPhoto>
)

object OnThisDay {

    /**
     * 오늘(today) 기준 과거 연도의 같은 달·일(또는 ±windowDays)에 찍힌 사진을 모아
     * 최근 연도부터 돌려준다. 올해 사진은 제외한다.
     */
    fun collect(
        photos: List<GalleryPhoto>,
        today: LocalDate = LocalDate.now(),
        windowDays: Int = 1,
        zone: ZoneId = ZoneId.systemDefault()
    ): List<OnThisDayMoment> {
        if (photos.isEmpty()) return emptyList()
        val targets = (-windowDays..windowDays).map { today.plusDays(it.toLong()) }
        val targetMonthDays = targets.map { it.monthValue to it.dayOfMonth }.toHashSet()
        val byYear = HashMap<Int, MutableList<GalleryPhoto>>()
        for (p in photos) {
            if (p.dateTakenMs <= 0L) continue
            val date = Instant.ofEpochMilli(p.dateTakenMs).atZone(zone).toLocalDate()
            if (date.year >= today.year) continue
            if ((date.monthValue to date.dayOfMonth) !in targetMonthDays) continue
            byYear.getOrPut(date.year) { ArrayList() }.add(p)
        }
        return byYear.entries
            .sortedByDescending { it.key }
            .map { (year, list) ->
                val yearsAgo = today.year - year
                val latestDate = list.maxByOrNull { it.dateTakenMs }?.let {
                    Instant.ofEpochMilli(it.dateTakenMs).atZone(zone).toLocalDate()
                }
                OnThisDayMoment(
                    yearsAgo = yearsAgo,
                    label = "${yearsAgo}년 전 오늘",
                    dateLabel = latestDate?.let {
                        String.format(Locale.US, "%d.%02d.%02d", it.year, it.monthValue, it.dayOfMonth)
                    } ?: "$year",
                    photos = list.sortedWith(
                        compareByDescending<GalleryPhoto> { it.dateTakenMs }.thenByDescending { it.id }
                    )
                )
            }
    }
}
