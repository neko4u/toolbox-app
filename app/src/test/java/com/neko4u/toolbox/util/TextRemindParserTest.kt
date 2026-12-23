package com.neko4u.toolbox.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class TextRemindParserTest {

    // 固定"现在"：2026-12-23（周三）18:00
    private val now: LocalDateTime = LocalDateTime.of(2026, 12, 23, 18, 0)

    private fun ms(y: Int, mo: Int, d: Int, h: Int = 0, mi: Int = 0): Long =
        LocalDateTime.of(y, mo, d, h, mi).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test
    fun relativeDaysWithNoon() {
        val r = TextRemindParser.parse("提醒我3天后的中午12:00参加会议", now)
        assertEquals("参加会议", r.title)
        assertEquals(ms(2026, 12, 26, 12, 0), r.remindAt)
        assertFalse(r.allDay)
        assertEquals("工作", r.categoryName)
        assertEquals("提醒我3天后的中午12:00参加会议", r.content)
    }

    @Test
    fun tomorrowMorning() {
        val r = TextRemindParser.parse("明天上午9点开会", now)
        assertEquals("开会", r.title)
        assertEquals(ms(2026, 12, 24, 9, 0), r.remindAt)
        assertFalse(r.allDay)
        assertEquals("工作", r.categoryName)
    }

    @Test
    fun tonightEight() {
        val r = TextRemindParser.parse("今晚8点吃药", now)
        assertEquals("吃药", r.title)
        assertEquals(ms(2026, 12, 23, 20, 0), r.remindAt)
        assertFalse(r.allDay)
        assertEquals("生活", r.categoryName)
    }

    @Test
    fun dateOnlyIsAllDay() {
        val r = TextRemindParser.parse("12月25日全天 去银行", now)
        assertEquals("去银行", r.title)
        assertEquals(ms(2026, 12, 25), r.remindAt)
        assertTrue(r.allDay)
    }

    @Test
    fun nextWeekWeekdayAfternoon() {
        // 2026-12-23 是周三 → 下周三 = 2026-12-30
        val r = TextRemindParser.parse("下周三下午3点交报告", now)
        assertEquals("交报告", r.title)
        assertEquals(ms(2026, 12, 30, 15, 0), r.remindAt)
        assertFalse(r.allDay)
    }

    @Test
    fun hoursLater() {
        val r = TextRemindParser.parse("1小时后喝水", now)
        assertEquals("喝水", r.title)
        assertEquals(ms(2026, 12, 23, 19, 0), r.remindAt)
        assertFalse(r.allDay)
    }

    @Test
    fun minutesLater() {
        val r = TextRemindParser.parse("30分钟后关火", now)
        assertEquals("关火", r.title)
        assertEquals(ms(2026, 12, 23, 18, 30), r.remindAt)
    }

    @Test
    fun absoluteFullDate() {
        val r = TextRemindParser.parse("2026年1月5日14:30 体检", now)
        assertEquals("体检", r.title)
        assertEquals(ms(2026, 1, 5, 14, 30), r.remindAt)
        assertFalse(r.allDay)
    }

    @Test
    fun fridayEveningHalf() {
        // 周五 = 2026-12-25
        val r = TextRemindParser.parse("帮我记一下 周五晚上7点半 聚餐", now)
        assertEquals("聚餐", r.title)
        assertEquals(ms(2026, 12, 25, 19, 30), r.remindAt)
    }

    @Test
    fun chineseNumeralDays() {
        val r = TextRemindParser.parse("十天后开会", now)
        assertEquals("开会", r.title)
        assertEquals(ms(2027, 1, 2), r.remindAt)
        assertTrue(r.allDay)
    }

    @Test
    fun pastMonthDayRollsToNextYear() {
        val r = TextRemindParser.parse("1月5日交作业", now)
        assertEquals(ms(2027, 1, 5), r.remindAt)
        assertTrue(r.allDay)
    }

    @Test
    fun nextMonthDay() {
        val r = TextRemindParser.parse("下个月3号交房租", now)
        assertEquals("交房租", r.title)
        assertEquals(ms(2027, 1, 3), r.remindAt)
        assertTrue(r.allDay)
    }

    @Test
    fun noTimeKeepsNull() {
        val r = TextRemindParser.parse("随便写点什么", now)
        assertNull(r.remindAt)
        assertEquals("随便写点什么", r.title)
        assertEquals("", r.content)
    }

    @Test
    fun noTimeWithPrefixStripped() {
        val r = TextRemindParser.parse("记得买牛奶", now)
        assertNull(r.remindAt)
        assertEquals("买牛奶", r.title)
        assertEquals("生活", r.categoryName)
    }

    @Test
    fun timeOnlyEarlierThanNowRollsTomorrow() {
        val r = TextRemindParser.parse("早上8点晨跑", now)
        assertEquals("晨跑", r.title)
        assertEquals(ms(2026, 12, 24, 8, 0), r.remindAt)
    }

    @Test
    fun expiryFromProductionAndShelfLife() {
        val ocr = "白胡椒\n调味料\n净含量：50克\n生产日期2025-03-01\n保质期12个月"
        val r = TextRemindParser.parse(ocr, now)
        assertEquals("白胡椒", r.title)
        assertEquals(ms(2026, 3, 1), r.remindAt)
        assertTrue(r.allDay)
        assertTrue(r.content.contains("保质期12个月"))
    }

    @Test
    fun expiryExplicitDateWins() {
        val ocr = "生产日期 2025/06/01\n保质期 18个月\n有效期至 2026年12月"
        val r = TextRemindParser.parse(ocr, now)
        assertEquals(ms(2026, 12, 1), r.remindAt)
        assertTrue(r.allDay)
        assertEquals("保质期提醒", r.title)
    }

    @Test
    fun expiryShelfLifeOnlyNoDate() {
        val r = TextRemindParser.parse("保质期 12 个月", now)
        assertNull(r.remindAt)
        assertEquals("保质期提醒", r.title)
    }

    @Test
    fun expiryWithProductOnSameLine() {
        val ocr = "全脂纯牛奶 净含量250ml 生产日期2025年11月20日 保质期180天"
        val r = TextRemindParser.parse(ocr, now)
        assertEquals("全脂纯牛奶", r.title)
        // 2025-11-20 + 180 天 = 2026-05-19
        assertEquals(ms(2026, 5, 19), r.remindAt)
    }

    @Test
    fun expiryExplicitValidUntil() {
        val r = TextRemindParser.parse("苏打饼干\n有效期至2027年5月1日", now)
        assertEquals("苏打饼干", r.title)
        assertEquals(ms(2027, 5, 1), r.remindAt)
    }
}
