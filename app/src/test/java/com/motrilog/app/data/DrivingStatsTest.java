package com.motrilog.app.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.motrilog.app.util.DateUtils;

import org.junit.Test;

import java.time.LocalDate;

public class DrivingStatsTest {

    private static final LocalDate TODAY = DateUtils.today();

    @Test
    public void theOdometerTodayIsTheLastReadingPlusTheDaysSince() {
        DrivingStats s = new DrivingStats(50, true, 80_000, TODAY.minusDays(10));
        assertEquals(80_500, s.estimatedOdometer());
    }

    @Test
    public void withoutARateTheOdometerIsTheLastReading() {
        DrivingStats s = new DrivingStats(0, false, 80_000, TODAY.minusDays(10));
        assertEquals(80_000, s.estimatedOdometer());
        assertNull("The day of a mileage cannot be known", s.dateAtOdometer(85_000));
    }

    @Test
    public void aReadingFromTheFutureDoesNotMoveTheOdometerBack() {
        DrivingStats s = new DrivingStats(50, true, 80_000, TODAY.plusDays(3));
        assertEquals(80_000, s.estimatedOdometer());
    }

    @Test
    public void theDayOfAMileageIsRoundedUp() {
        DrivingStats s = new DrivingStats(40, true, 80_000, TODAY);
        assertEquals("1,000 km at 40 km a day is 25 days", TODAY.plusDays(25), s.dateAtOdometer(81_000));
        assertEquals("1,010 km takes a 26th day", TODAY.plusDays(26), s.dateAtOdometer(81_010));
    }

    @Test
    public void aMileageAlreadyPassedIsDueOnTheDayOfTheLastReading() {
        DrivingStats s = new DrivingStats(40, true, 80_000, TODAY.minusDays(5));
        assertEquals(TODAY.minusDays(5), s.dateAtOdometer(79_000));
    }
}
