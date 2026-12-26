package com.motrilog.app.data;

import static org.junit.Assert.assertEquals;

import com.motrilog.app.model.FuelEntry;

import org.junit.Test;

import java.util.Arrays;

public class FuelStatsTest {

    private long nextId = 1;

    private FuelEntry full(String date, long odometer, double liters) {
        FuelEntry f = new FuelEntry();
        f.id = nextId++;
        f.fillDate = date;
        f.odometer = odometer;
        f.liters = liters;
        return f;
    }

    private FuelEntry partial(String date, long odometer, double liters) {
        FuelEntry f = full(date, odometer, liters);
        f.fullTank = false;
        return f;
    }

    private static FuelStats stats(FuelEntry... entries) {
        return new FuelStats(Arrays.asList(entries));
    }

    @Test
    public void nothingIsKnownBeforeTwoFullTanks() {
        FuelEntry first = full("2026-01-05", 10_000, 40);
        FuelEntry partial = partial("2026-01-09", 10_200, 15);
        assertEquals(0, stats().average(), 0);
        assertEquals(0, stats(first).average(), 0);
        assertEquals(0, stats(first, partial).average(), 0);
        assertEquals(0, stats(first, partial).lastTank(), 0);
    }

    @Test
    public void measuresFromOneFullTankToTheNext() {
        FuelEntry first = full("2026-01-05", 10_000, 40);
        FuelEntry second = full("2026-01-15", 10_500, 50);
        FuelStats s = stats(first, second);
        assertEquals(10, s.average(), 0.001);
        assertEquals(0, s.ofEntry(first), 0);
        assertEquals(10, s.ofEntry(second), 0.001);
        assertEquals(10, s.lastTank(), 0.001);
    }

    @Test
    public void partialFillUpsAreCountedInTheTankTheyAreIn() {
        FuelEntry partial = partial("2026-01-09", 10_200, 20);
        FuelStats s = stats(full("2026-01-05", 10_000, 40), partial, full("2026-01-15", 10_600, 30));
        assertEquals(12, s.average(), 0.001); // 600 km on 20 + 30 litres
        assertEquals(0, s.ofEntry(partial), 0);
    }

    @Test
    public void aLongTankCountsMoreThanAShortOne() {
        FuelStats s = stats(full("2026-01-05", 10_000, 40), full("2026-01-15", 11_000, 100), full("2026-01-16", 11_100, 5));
        assertEquals(1_100 / 105.0, s.average(), 0.001); // not the middle of 10 and 20
        assertEquals(20, s.lastTank(), 0.001);
    }

    @Test
    public void theOrderOfTheListDoesNotMatter() {
        FuelStats s = stats(full("2026-01-25", 11_000, 40), full("2026-01-05", 10_000, 40), full("2026-01-15", 10_500, 50));
        assertEquals(1_000 / 90.0, s.average(), 0.001);
        assertEquals(12.5, s.lastTank(), 0.001);
    }

    @Test
    public void aTankBelongsToTheMonthItWasRefilledIn() {
        FuelStats s = stats(full("2025-12-20", 10_000, 40), full("2026-01-03", 10_500, 50), full("2026-02-10", 11_100, 50));
        double[] months = s.monthlyAverages(2026);
        assertEquals(10, months[0], 0.001);
        assertEquals(12, months[1], 0.001);
        assertEquals(0, months[2], 0);
        assertEquals(11, s.averageOfYear(2026), 0.001);
        assertEquals(0, s.averageOfYear(2025), 0);
    }
}
