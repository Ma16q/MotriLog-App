package com.motrilog.app.report;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.motrilog.app.DatabaseTest;
import com.motrilog.app.model.MaintenanceRecord;
import com.motrilog.app.model.OdometerReading;
import com.motrilog.app.model.Reminder;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
public class CarHistoryTest extends DatabaseTest {

    @Test
    public void aCarThatIsGoneHasNoHistory() {
        assertNull(CarHistory.load(db, 7));
    }

    @Test
    public void aNewCarHasAnEmptyHistory() {
        CarHistory history = CarHistory.load(db, addVehicle(50_000));
        assertTrue(history.records.isEmpty());
        assertTrue(history.latest.isEmpty());
        assertTrue(history.oddReadings.isEmpty());
        assertFalse(history.knowsWhenTyped());
        assertEquals("One reading does not say how far the car goes", 0, history.kmPerMonth);
        assertEquals(0, history.kmPerLiter, 0);
    }

    @Test
    public void oneMistypedReadingIsOneOddReading() {
        assertEquals(List.of(), oddReadings(50_000, 51_000, 51_000, 52_000));
        assertEquals("One digit too many", List.of(510_000L), oddReadings(50_000, 510_000, 52_000, 53_000));
        assertEquals("One digit too few", List.of(5_200L), oddReadings(50_000, 51_000, 5_200, 53_000));
    }

    private static List<Long> oddReadings(long... odometer) {
        List<OdometerReading> readings = new ArrayList<>();
        for (int i = 0; i < odometer.length; i++) {
            OdometerReading r = new OdometerReading();
            r.reading = odometer[i];
            r.readingDate = LocalDate.of(2026, 1 + i, 1).toString();
            readings.add(r);
        }
        List<Long> odd = new ArrayList<>();
        for (OdometerReading r : CarHistory.findOddReadings(readings)) odd.add(r.reading);
        return odd;
    }

    @Test
    public void aMistypedReadingDoesNotChangeTheKmPerMonth() {
        long car = addVehicle(0);
        db.addOdometerReading(car, 50_000, "2026-01-01");
        db.addOdometerReading(car, 520_000, "2026-01-31");
        db.addOdometerReading(car, 53_000, "2026-03-02"); // 60 days after the first
        assertEquals(1_500, CarHistory.load(db, car).kmPerMonth);
    }

    @Test
    public void onlyAServiceTypedWithinAWeekIsOnTime() {
        long car = addVehicle(50_000);
        setTypedOn(addService(car, "OIL_CHANGE", "2026-01-10", 50_100, 150), "2026-01-17");
        setTypedOn(addService(car, "TIRES", "2026-02-10", 51_000, 900), "2026-02-18");
        MaintenanceRecord beforeTheAppKeptIt = addService(car, "BATTERY", "2026-03-10", 52_000, 400);
        setTypedOn(beforeTheAppKeptIt, null);

        CarHistory history = CarHistory.load(db, car);
        assertTrue(history.knowsWhenTyped());
        assertEquals(1, history.typedOnTime());
        assertEquals(1_450, history.totalCost(), 0);
    }

    @Test
    public void theNewestServiceOfATypeShowsItsNextOne() {
        long car = addVehicle(50_000);
        addService(car, "OIL_CHANGE", "2026-01-10", 50_100, 150);
        addService(car, "OIL_CHANGE", "2026-06-10", 60_100, 160);
        Reminder next = new Reminder();
        next.vehicleId = car;
        next.type = Reminder.TYPE_MAINTENANCE;
        next.title = "OIL_CHANGE";
        next.dueOdometer = 60_000;
        next.active = true;
        db.insertReminder(next);

        CarHistory history = CarHistory.load(db, car);
        assertEquals(1, history.latest.size());
        assertEquals("2026-06-10", history.latest.get(0).record.serviceDate);
        assertEquals(60_000, history.latest.get(0).next.dueOdometer);
        assertTrue("The odometer has passed it", history.isOverdue(history.latest.get(0).next));
    }
}
