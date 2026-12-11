package com.kestrelfx.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class NdfFixingCalendarTest {

    private NdfFixingCalendar calendar() {
        NdfFixingCalendar cal = new NdfFixingCalendar();
        // Korea: Chuseok 2026 (Sep 24-26), National Foundation Day (Oct 3, Saturday), Hangul Day (Oct 9)
        cal.addLocalHoliday(NdfFixingCalendar.NdfCurrency.KRW, LocalDate.of(2026, 9, 24));
        cal.addLocalHoliday(NdfFixingCalendar.NdfCurrency.KRW, LocalDate.of(2026, 9, 25));
        cal.addLocalHoliday(NdfFixingCalendar.NdfCurrency.KRW, LocalDate.of(2026, 10, 9));
        // Taiwan: Mid-Autumn Festival 2026 (Sep 25), National Day (Oct 10, Saturday)
        cal.addLocalHoliday(NdfFixingCalendar.NdfCurrency.TWD, LocalDate.of(2026, 9, 25));
        // New York: Thanksgiving 2026
        cal.addNewYorkHoliday(LocalDate.of(2026, 11, 26));
        return cal;
    }

    @Test
    void spotDateSkipsWeekends() {
        // Friday 2026-10-02 + 2 business days = Tuesday 2026-10-06
        assertEquals(LocalDate.of(2026, 10, 6),
                calendar().spotDate(NdfFixingCalendar.NdfCurrency.KRW, LocalDate.of(2026, 10, 2)));
    }

    @Test
    void usdKrwOneMonthFixingRollsOverHangulDay() {
        NdfFixingCalendar.NdfDates dates = calendar().oneMonth(NdfFixingCalendar.NdfCurrency.KRW, LocalDate.of(2026, 9, 8));
        // Spot 2026-09-10, +1M = Saturday 2026-10-10 -> Monday 2026-10-12
        assertEquals(LocalDate.of(2026, 10, 12), dates.settlementDate());
        // Two Seoul business days before Oct 12: Oct 8 (Oct 9 is Hangul Day), then Oct 7
        assertEquals(LocalDate.of(2026, 10, 7), dates.fixingDate());
    }

    @Test
    void usdTwdOneMonthWithoutLocalHolidayInFixingWindow() {
        NdfFixingCalendar.NdfDates dates = calendar().oneMonth(NdfFixingCalendar.NdfCurrency.TWD, LocalDate.of(2026, 9, 8));
        assertEquals(LocalDate.of(2026, 10, 12), dates.settlementDate());
        assertEquals(LocalDate.of(2026, 10, 8), dates.fixingDate());
    }

    @Test
    void settlementUsesModifiedFollowingAtMonthEnd() {
        // Trade Wed 2026-07-29, spot Fri 2026-07-31, +1M = Mon 2026-08-31.
        NdfFixingCalendar.NdfDates dates = calendar().oneMonth(NdfFixingCalendar.NdfCurrency.TWD, LocalDate.of(2026, 7, 29));
        assertEquals(LocalDate.of(2026, 8, 31), dates.settlementDate());
    }

    @Test
    void spotDateSkipsNewYorkHoliday() {
        // Wednesday 2026-11-25, Thanksgiving Thursday -> spot Monday 2026-11-30
        assertEquals(LocalDate.of(2026, 11, 30),
                calendar().spotDate(NdfFixingCalendar.NdfCurrency.KRW, LocalDate.of(2026, 11, 25)));
    }
}
