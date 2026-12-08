package com.kestrelfx.core;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Fixing and settlement date calculation for Asian non-deliverable forwards.
 *
 * <p>Conventions used by Kestrel FX for USD/KRW and USD/TWD:
 * <ul>
 *   <li>Spot date: trade date plus 2 business days on the joint local and New York calendars.</li>
 *   <li>Settlement (value) date for the 1M tenor: spot date plus 1 month, modified following.</li>
 *   <li>Fixing date: 2 local business days before the settlement date, rolling preceding.</li>
 * </ul>
 *
 * <p>Local holidays are loaded from the regional calendar revision. See KFX-140 for the
 * November 2026 calendar update.
 */
public final class NdfFixingCalendar {

    public enum NdfCurrency {
        KRW,
        TWD
    }

    /** A fixing and settlement date pair. */
    public record NdfDates(LocalDate fixingDate, LocalDate settlementDate) {
    }

    private final Map<NdfCurrency, Set<LocalDate>> localHolidays = new EnumMap<>(NdfCurrency.class);
    private final Set<LocalDate> newYorkHolidays = new HashSet<>();

    public NdfFixingCalendar() {
        localHolidays.put(NdfCurrency.KRW, new HashSet<>());
        localHolidays.put(NdfCurrency.TWD, new HashSet<>());
    }

    public void addLocalHoliday(NdfCurrency currency, LocalDate date) {
        localHolidays.get(currency).add(date);
    }

    public void addNewYorkHoliday(LocalDate date) {
        newYorkHolidays.add(date);
    }

    public boolean isLocalBusinessDay(NdfCurrency currency, LocalDate date) {
        return !isWeekend(date) && !localHolidays.get(currency).contains(date);
    }

    public boolean isJointBusinessDay(NdfCurrency currency, LocalDate date) {
        return isLocalBusinessDay(currency, date) && !newYorkHolidays.contains(date);
    }

    /** Spot date: two joint business days after the trade date. */
    public LocalDate spotDate(NdfCurrency currency, LocalDate tradeDate) {
        LocalDate d = tradeDate;
        int added = 0;
        while (added < 2) {
            d = d.plusDays(1);
            if (isJointBusinessDay(currency, d)) {
                added++;
            }
        }
        return d;
    }

    /** Settlement date for a tenor in whole months, modified following. */
    public LocalDate settlementDate(NdfCurrency currency, LocalDate tradeDate, int tenorMonths) {
        LocalDate spot = spotDate(currency, tradeDate);
        LocalDate unadjusted = spot.plusMonths(tenorMonths);
        return modifiedFollowing(currency, unadjusted);
    }

    /** Fixing date: two local business days before settlement, which lands on a local business day. */
    public LocalDate fixingDate(NdfCurrency currency, LocalDate settlementDate) {
        LocalDate d = settlementDate;
        int subtracted = 0;
        while (subtracted < 2) {
            d = d.minusDays(1);
            if (isLocalBusinessDay(currency, d)) {
                subtracted++;
            }
        }
        return d;
    }

    /** Fixing and settlement dates for the 1M tenor. */
    public LocalDate[] oneMonthDates(NdfCurrency currency, LocalDate tradeDate) {
        LocalDate settlement = settlementDate(currency, tradeDate, 1);
        LocalDate fixing = fixingDate(currency, settlement);
        return new LocalDate[] {fixing, settlement};
    }

    public NdfDates oneMonth(NdfCurrency currency, LocalDate tradeDate) {
        LocalDate[] dates = oneMonthDates(currency, tradeDate);
        return new NdfDates(dates[0], dates[1]);
    }

    private LocalDate modifiedFollowing(NdfCurrency currency, LocalDate date) {
        LocalDate following = date;
        while (!isJointBusinessDay(currency, following)) {
            following = following.plusDays(1);
        }
        if (following.getMonth() != date.getMonth()) {
            LocalDate preceding = date;
            while (!isJointBusinessDay(currency, preceding)) {
                preceding = preceding.minusDays(1);
            }
            return preceding;
        }
        return following;
    }

    private static boolean isWeekend(LocalDate date) {
        DayOfWeek dow = date.getDayOfWeek();
        return dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY;
    }

    /** Last business day of the month, used by month-end rolls. */
    public LocalDate lastLocalBusinessDayOfMonth(NdfCurrency currency, LocalDate anyDayInMonth) {
        LocalDate d = anyDayInMonth.with(TemporalAdjusters.lastDayOfMonth());
        while (!isLocalBusinessDay(currency, d)) {
            d = d.minusDays(1);
        }
        return d;
    }
}
