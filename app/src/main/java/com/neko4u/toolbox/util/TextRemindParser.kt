package com.neko4u.toolbox.util

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

/** 「快速识别」解析结果：只作为编辑页的预填候选，不直接落库。 */
data class ParsedRemind(
    val title: String,
    val content: String,
    /** 识别到的提醒时间（epoch 毫秒）；null 表示没识别出时间。 */
    val remindAt: Long?,
    val allDay: Boolean,
    val tags: List<String> = emptyList(),
    /** 猜出来的分类名（工作/生活/学习…），调用方按名字匹配现有分类。 */
    val categoryName: String? = null,
    val rawText: String = "",
)

/**
 * 纯 Kotlin 的中文提醒/保质期解析器（不依赖 Android，可单元测试）。
 *
 * 覆盖的常见表达：
 *  - 相对：1小时后 / 30分钟后 / 3天后 / 三天后
 *  - 日期：今天/明天/后天/大后天、今晚/明晚/今早/明早、下周X / 周X / 星期X、下个月N号、
 *          12月25日、2026年1月5日、2026-01-05
 *  - 时间：中午12:00 / 上午9点 / 下午3点半 / 晚上8点15分 / 12点、20:30；不写时间 → 全天
 *  - 保质期（拍商品）：生产日期 + 保质期 N 个月/年/天 → 到期日；有效期至/保质期至 + 日期 → 直接取
 *
 * 识别不到时间时 remindAt = null，调用方保留用户手填。
 */
object TextRemindParser {

    private const val EXPIRY_FALLBACK_TITLE = "保质期提醒"

    private val CN_DIGIT = mapOf(
        '零' to 0, '一' to 1, '二' to 2, '两' to 2, '三' to 3, '四' to 4,
        '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9,
    )

    private val REMIND_PREFIX = Regex(
        "^(请你|请|帮我|麻烦你|麻烦|记得|别忘了|别忘记|不要忘记|提醒我|提醒一下|提醒|记一下|记下|记着|设置|添加|安排)[，,。\\s]*"
    )
    private val PUNCT = "[，,。.;；:：\\-、\\s]"
    private val CATEGORY_KEYWORDS = listOf(
        "工作" to listOf(
            "会议", "开会", "周会", "汇报", "项目", "报告", "加班", "客户", "面试",
            "老板", "同事", "出差", "方案", "评审", "例会",
        ),
        "生活" to listOf(
            "买", "超市", "缴", "房租", "水电", "快递", "物业", "还款", "体检", "医院",
            "看医生", "吃药", "药", "理发", "取件", "生日", "聚餐", "做饭", "洗",
        ),
        "学习" to listOf("学习", "作业", "考试", "复习", "看书", "课程", "单词", "背", "练习", "上课"),
    )
    private val PRODUCT_SKIP_WORDS = listOf(
        "生产", "保质期", "有效期", "到期", "净含量", "配料", "贮存", "储存", "保存", "食用",
        "规格", "执行标准", "生产许可", "许可证", "地址", "电话", "产地", "厂家", "日期",
        "保质", "营养", "成分", "开封", "请置于", "请在", "kg", "ml", "mL", "克", "毫升", "GB", "SC",
    )

    fun parse(text: String, now: LocalDateTime = LocalDateTime.now()): ParsedRemind {
        val norm = normalize(text).trim()
        if (norm.isEmpty()) {
            return ParsedRemind(title = "", content = "", remindAt = null, allDay = false, rawText = "")
        }
        return if (isExpiryText(norm)) parseExpiry(norm, now) else parseReminder(norm, now)
    }

    // ------------------------------------------------------------------ 文本提醒

    private fun parseReminder(text: String, now: LocalDateTime): ParsedRemind {
        var work = text
        var date: LocalDate? = null
        var time: LocalTime? = null
        var dayShift = 0
        var forcedAllDay = false
        var impliedPeriod: String? = null

        if (work.contains("全天")) {
            forcedAllDay = true
            work = work.replace("全天", " ")
        }

        // N 分钟/小时后
        Regex("(\\d{1,4}|[零一二两三四五六七八九十]{1,3})\\s*(分钟|分|个?小时)\\s*(?:之?后|以后)").find(work)?.let { m ->
            val n = cnToInt(m.groupValues[1])
            if (n != null) {
                val minutes = if (m.groupValues[2].contains("时")) n * 60L else n.toLong()
                val base = now.plusMinutes(minutes)
                if (date == null) date = base.toLocalDate()
                if (time == null) time = base.toLocalTime().withSecond(0).withNano(0)
                work = work.replaceRange(m.range, " ")
            }
        }

        // 今晚/明晚/今早/明早…
        Regex("(今晚|明晚|今早|明早|今晨|明晨)").find(work)?.let { m ->
            val w = m.groupValues[1]
            if (date == null) date = now.toLocalDate().plusDays(if (w.startsWith("今")) 0L else 1L)
            impliedPeriod = if (w.endsWith("晚")) "晚上" else "早上"
            work = work.replaceRange(m.range, " ")
        }

        // 大后天/后天/明天/今天/今日
        if (date == null) {
            for ((word, off) in listOf("大后天" to 3L, "后天" to 2L, "明天" to 1L, "今天" to 0L, "今日" to 0L)) {
                val idx = work.indexOf(word)
                if (idx >= 0) {
                    date = now.toLocalDate().plusDays(off)
                    work = work.replaceRange(idx, idx + word.length, " ")
                    break
                }
            }
        }

        // N 天后 / N 天之后
        if (date == null) {
            Regex("(\\d{1,3}|[零一二两三四五六七八九十]{1,3})\\s*天\\s*(?:之?后|以后)").find(work)?.let { m ->
                val n = cnToInt(m.groupValues[1])
                if (n != null) {
                    date = now.toLocalDate().plusDays(n.toLong())
                    work = work.replaceRange(m.range, " ")
                }
            }
        }

        // 下周X / 下下周X / 本周X / 周X / 星期X（前缀必须紧贴「周/星期/礼拜」，避免把「记一下 周五」的下吃掉）
        if (date == null) {
            Regex("((?:下下|下|本|这)?(?:周|星期|礼拜))\\s*([一二三四五六日天1-7])").find(work)?.let { m ->
                val dow = parseWeekday(m.groupValues[2])
                if (dow != null) {
                    val today = now.toLocalDate()
                    val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
                    val prefix = m.groupValues[1]
                    date = when {
                        prefix.startsWith("下下") -> monday.plusWeeks(2).plusDays((dow.value - 1).toLong())
                        prefix.startsWith("下") -> monday.plusWeeks(1).plusDays((dow.value - 1).toLong())
                        else -> {
                            var d = today
                            while (d.dayOfWeek != dow) d = d.plusDays(1)
                            d
                        }
                    }
                    work = work.replaceRange(m.range, " ")
                }
            }
        }

        // 下个月 N 号 / 这个月 N 号
        if (date == null) {
            Regex("(下个?月|本月|这个?月)\\s*(\\d{1,2}|[一二三四五六七八九十]{1,3})\\s*[号日]").find(work)?.let { m ->
                val day = cnToInt(m.groupValues[2])
                if (day != null && day in 1..31) {
                    val ym = if (m.groupValues[1].startsWith("下")) YearMonth.from(now).plusMonths(1) else YearMonth.from(now)
                    date = ym.atDay(minOf(day, ym.lengthOfMonth()))
                    work = work.replaceRange(m.range, " ")
                }
            }
        }

        // 2026年1月5日 / 2026-01-05 / 2026/1/5
        if (date == null) {
            Regex("(20\\d{2})\\s*[年\\-/.]\\s*(\\d{1,2})\\s*[月\\-/.]\\s*(\\d{1,2})\\s*日?").find(work)?.let { m ->
                val d = runCatching { LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) }.getOrNull()
                if (d != null) {
                    date = d
                    work = work.replaceRange(m.range, " ")
                }
            }
        }

        // 12月25日 / 12月25号（没写年份：已过则算明年）
        if (date == null) {
            Regex("(\\d{1,2})\\s*月\\s*(\\d{1,2})\\s*[日号]").find(work)?.let { m ->
                val mo = m.groupValues[1].toInt()
                val dd = m.groupValues[2].toInt()
                val d = runCatching { LocalDate.of(now.year, mo, dd) }.getOrNull()
                if (d != null) {
                    date = if (d.isBefore(now.toLocalDate())) d.plusYears(1) else d
                    work = work.replaceRange(m.range, " ")
                }
            }
        }

        // 时间：中午12:00 / 上午9点 / 下午3点半 / 晚上8点15分 / 12点 / 20:30
        Regex("(凌晨|早上|早晨|上午|中午|下午|傍晚|晚上|夜里|晚间|晚)?\\s*(\\d{1,2}|[零一二两三四五六七八九十]{1,3})\\s*(?:[:：](\\d{2})|点\\s*(?:(半)|(\\d{1,2})\\s*分?)?)").find(work)?.let { m ->
            val period = m.groupValues[1].ifBlank { impliedPeriod ?: "" }
            val rawHour = cnToInt(m.groupValues[2])
            val minute = when {
                m.groupValues[3].isNotBlank() -> m.groupValues[3].toInt()
                m.groupValues[4].isNotBlank() -> 30
                m.groupValues[5].isNotBlank() -> m.groupValues[5].toInt()
                else -> 0
            }
            if (rawHour != null && rawHour in 0..24 && minute in 0..59) {
                var hour = rawHour
                when (period) {
                    "凌晨" -> if (hour == 12) hour = 0
                    "中午" -> if (hour in 1..10) hour += 12
                    "下午", "傍晚", "晚上", "夜里", "晚间", "晚" -> when {
                        hour == 12 -> { hour = 0; dayShift += 1 }
                        hour in 1..11 -> hour += 12
                    }
                }
                if (hour == 24) { hour = 0; dayShift += 1 }
                time = LocalTime.of(hour, minute)
                work = work.replaceRange(m.range, " ")
            }
        }

        val allDay = forcedAllDay || (date != null && time == null)
        val remindAt: Long? = when {
            date != null && time != null ->
                LocalDateTime.of(date.plusDays(dayShift.toLong()), time)
                    .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

            date != null ->
                date.plusDays(dayShift.toLong()).atStartOfDay()
                    .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

            time != null -> {
                var ldt = LocalDateTime.of(now.toLocalDate(), time)
                if (!ldt.isAfter(now)) ldt = ldt.plusDays(1)
                ldt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }

            else -> null
        }

        val leftover = cleanTitle(work)
        val whole = cleanTitle(text)
        val title = leftover.ifBlank { whole.take(20) }.ifBlank { "新备忘" }
        val content = if (leftover.isNotBlank() && leftover != whole) text else ""
        return ParsedRemind(
            title = title,
            content = content,
            remindAt = remindAt,
            allDay = allDay,
            tags = emptyList(),
            categoryName = guessCategory(text),
            rawText = text,
        )
    }

    // ------------------------------------------------------------------ 保质期（OCR 文本）

    private fun isExpiryText(text: String): Boolean =
        text.contains("保质期") || text.contains("有效期") || text.contains("生产日期") ||
            text.contains("到期日") || text.contains("到期时间") || text.contains("best before", ignoreCase = true)

    private data class DateHit(val date: LocalDate, val start: Int, val end: Int)

    private fun findDates(text: String): List<DateHit> {
        val out = mutableListOf<DateHit>()
        val re = Regex("(20\\d{2})\\s*[年\\-/.]\\s*(\\d{1,2})\\s*(?:[月\\-/.]\\s*(\\d{1,2})\\s*日?)?")
        for (m in re.findAll(text)) {
            val y = m.groupValues[1].toInt()
            val mo = m.groupValues[2].toInt()
            val dd = m.groupValues[3].toIntOrNull() ?: 1
            val d = runCatching { LocalDate.of(y, mo, dd) }.getOrNull() ?: continue
            out.add(DateHit(d, m.range.first, m.range.last + 1))
        }
        return out
    }

    private fun parseExpiry(text: String, now: LocalDateTime): ParsedRemind {
        val dates = findDates(text)

        fun dateAfterMarker(markerRegex: Regex): LocalDate? {
            val marker = markerRegex.find(text) ?: return null
            val markerEnd = marker.range.last + 1
            val hit = dates.filter { it.start >= markerEnd && it.start - markerEnd <= 8 }.minByOrNull { it.start }
            return hit?.date
        }

        // 1) 明确到期日：有效期至 / 保质期至 / 到期日 / 失效日期 / 保质期2026年5月
        val explicit = dateAfterMarker(Regex("(有效期至|有效期到|保质期至|保质期到|到期日|到期时间|失效日期|最佳食用日期|有效期|保质期)\\s*(?:为|是|至|到|[:：])?\\s*"))
        // 2) 生产日期
        val produced = dateAfterMarker(Regex("(生产日期|生产时间|灌装日期|灌装|制造日期|制造|生产)\\s*(?:为|是|[:：])?\\s*"))
        // 3) 保质期时长
        val durMatch = Regex("保质期\\s*(?:为|是|[:：])?\\s*(\\d{1,3}|[零一二两三四五六七八九十]{1,3})\\s*(个月|月|年|天|日)").find(text)
        val durCount = durMatch?.let { cnToInt(it.groupValues[1]) }
        val durUnit = durMatch?.groupValues?.get(2)

        val expiry: LocalDate? = when {
            explicit != null -> explicit
            produced != null && durCount != null && durUnit != null -> when (durUnit) {
                "个月", "月" -> produced.plusMonths(durCount.toLong())
                "年" -> produced.plusYears(durCount.toLong())
                else -> produced.plusDays(durCount.toLong())
            }
            else -> null
        }

        val product = pickProductName(text) ?: EXPIRY_FALLBACK_TITLE
        val remindAt = expiry?.atStartOfDay()?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
        return ParsedRemind(
            title = product,
            content = text.take(500),
            remindAt = remindAt,
            allDay = expiry != null,
            tags = emptyList(),
            categoryName = null,
            rawText = text,
        )
    }

    private fun pickProductName(text: String): String? {
        for (raw in text.split('\n', ' ', '\t', '　')) {
            val line = raw.trim().trim('：', ':', '，', ',', '。', '.', '；', ';')
            if (line.length < 2 || line.length > 20) continue
            if (line.all { it.isDigit() || it in "-/.年月日: " }) continue
            // 纯数量/单位行（如「12个月」「50克」「个月」）不是商品名
            if (line.contains("个月") || line in setOf("月", "年", "天", "日", "克", "毫升", "kg", "g", "ml", "mL", "升")) continue
            if (PRODUCT_SKIP_WORDS.any { line.contains(it, ignoreCase = true) }) continue
            return line
        }
        return null
    }

    // ------------------------------------------------------------------ 公共小工具

    private fun normalize(text: String): String {
        val sb = StringBuilder(text.length)
        for (ch in text) {
            sb.append(
                when (ch) {
                    in '０'..'９' -> '0' + (ch - '０')
                    '：' -> ':'
                    '　' -> ' '
                    else -> ch
                }
            )
        }
        return sb.toString()
    }

    private fun cnToInt(raw: String): Int? {
        val s = raw.trim()
        if (s.isEmpty()) return null
        if (s.all { it.isDigit() }) return s.toIntOrNull()
        if (s.length == 1) return if (s[0] == '十') 10 else CN_DIGIT[s[0]]
        val tenIdx = s.indexOf('十')
        if (tenIdx >= 0) {
            val tens = if (tenIdx == 0) 1 else (CN_DIGIT[s[0]] ?: return null)
            val ones = if (tenIdx == s.length - 1) 0 else (CN_DIGIT[s[tenIdx + 1]] ?: return null)
            return tens * 10 + ones
        }
        return null
    }

    private fun parseWeekday(ch: String): DayOfWeek? = when (ch) {
        "一", "1" -> DayOfWeek.MONDAY
        "二", "2" -> DayOfWeek.TUESDAY
        "三", "3" -> DayOfWeek.WEDNESDAY
        "四", "4" -> DayOfWeek.THURSDAY
        "五", "5" -> DayOfWeek.FRIDAY
        "六", "6" -> DayOfWeek.SATURDAY
        "日", "天", "7" -> DayOfWeek.SUNDAY
        else -> null
    }

    private fun cleanTitle(raw: String): String {
        var s = raw.replace(Regex("\\s+"), " ").trim()
        // 「帮我记一下」「请记得」这类前缀可能叠两层，循环剥掉
        while (true) {
            val next = s.replace(REMIND_PREFIX, "").trim()
            if (next == s) break
            s = next
        }
        s = s.trimStart('的').trim()
        s = s.replace(Regex("^$PUNCT+"), "").replace(Regex("$PUNCT+$"), "").trim()
        s = s.replace(Regex("\\s{2,}"), " ")
        return s.take(40)
    }

    private fun guessCategory(text: String): String? {
        for ((name, words) in CATEGORY_KEYWORDS) {
            if (words.any { text.contains(it) }) return name
        }
        return null
    }
}
