package com.motrilog.app.reminder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.motrilog.app.data.DrivingStats;
import com.motrilog.app.model.Reminder;
import com.motrilog.app.util.DateUtils;

import org.junit.Test;

import java.time.LocalDate;

public class ReminderLogicTest {

    private static final LocalDate TODAY = DateUtils.today();
    /** 50 km a day, 80,000 km today. */
    private static final DrivingStats DRIVING = new DrivingStats(50, true, 80_000, TODAY);
    private static final DrivingStats NO_RATE = new DrivingStats(0, false, 80_000, TODAY);

    @Test
    public void theEarlierOfDateAndMileageWins() {
        Reminder r = service(TODAY.plusDays(100), 81_000); // 1,000 km = 20 days
        assertEquals(TODAY.plusDays(20), ReminderLogic.dueDate(r, DRIVING));
        r.dueOdometer = 90_000; // 200 days
        assertEquals(TODAY.plusDays(100), ReminderLogic.dueDate(r, DRIVING));
    }

    @Test
    public void aMileageReminderWithoutARateHasNoDate() {
        assertNull(ReminderLogic.dueDate(service(null, 85_000), NO_RATE));
        assertEquals(ReminderLogic.STATUS_UNKNOWN, ReminderLogic.status(service(null, 85_000), NO_RATE));
    }

    @Test
    public void statusFollowsTheKmAndTheDaysLeft() {
        assertEquals(ReminderLogic.STATUS_OK, ReminderLogic.status(service(null, 85_000), DRIVING));
        assertEquals(ReminderLogic.STATUS_SOON, ReminderLogic.status(service(null, 80_900), DRIVING));
        assertEquals(ReminderLogic.STATUS_OVERDUE, ReminderLogic.status(service(null, 79_900), DRIVING));
        assertEquals(ReminderLogic.STATUS_SOON, ReminderLogic.status(service(TODAY.plusDays(14), 0), DRIVING));
        assertEquals(ReminderLogic.STATUS_OVERDUE, ReminderLogic.status(service(TODAY.minusDays(1), 0), DRIVING));
        assertEquals("A passed mileage is overdue even without a rate",
                ReminderLogic.STATUS_OVERDUE, ReminderLogic.status(service(null, 79_000), NO_RATE));
    }

    @Test
    public void aServiceIsNotifiedBeforeItsMileage() {
        Reminder r = service(null, 82_000); // 2,000 km = 40 days; warning 500 km before = 30 days
        assertEquals(TODAY.plusDays(30), ReminderLogic.notifyDate(r, DRIVING));
        r = service(TODAY.plusDays(10), 0);
        assertEquals(TODAY.plusDays(10 - ReminderLogic.SERVICE_LEAD_DAYS), ReminderLogic.notifyDate(r, DRIVING));
    }

    @Test
    public void aDocumentIsNotifiedAWeekBefore() {
        Reminder r = new Reminder();
        r.type = Reminder.TYPE_INSURANCE;
        r.title = r.type;
        r.dueDate = TODAY.plusDays(30).toString();
        assertEquals(TODAY.plusDays(23), ReminderLogic.notifyDate(r, DRIVING));
    }

    @Test
    public void percentUsedTakesTheFurtherOfKmAndDays() {
        Reminder r = service(TODAY.plusDays(90), 82_500); // 2,500 of 5,000 km left, 90 of 180 days left
        r.repeatKm = 5000;
        r.repeatDays = 180;
        assertEquals(50, ReminderLogic.percentUsed(r, DRIVING));
        r.dueOdometer = 81_000; // 1,000 of 5,000 km left: 80 %
        assertEquals(80, ReminderLogic.percentUsed(r, DRIVING));
        assertEquals("No interval, no bar", -1, ReminderLogic.percentUsed(service(TODAY, 0), DRIVING));
    }

    @Test
    public void aServiceRepeatsFromTheDayItWasDone() {
        Reminder r = service(TODAY.minusDays(5), 79_000);
        r.repeatDays = 180;
        r.repeatKm = 5000;
        r.notified = true;
        ReminderLogic.advance(r, TODAY, 80_000);
        assertEquals(TODAY.plusDays(180).toString(), r.dueDate);
        assertEquals(85_000, r.dueOdometer);
        assertTrue(r.active);
        assertFalse(r.notified);
    }

    @Test
    public void aDocumentRepeatsFromItsOldDate() {
        Reminder r = new Reminder();
        r.type = Reminder.TYPE_REGISTRATION;
        r.title = r.type;
        r.dueDate = "2026-03-01";
        r.repeatDays = 365;
        ReminderLogic.advance(r, TODAY, 80_000);
        assertEquals("2027-03-01", r.dueDate);
    }

    @Test
    public void aReminderWithoutRepeatIsSwitchedOff() {
        Reminder r = service(TODAY, 80_000);
        ReminderLogic.advance(r, TODAY, 80_000);
        assertFalse(r.active);
    }

    private static Reminder service(LocalDate date, long km) {
        Reminder r = new Reminder();
        r.type = Reminder.TYPE_MAINTENANCE;
        r.title = "OIL_CHANGE";
        r.dueDate = date != null ? date.toString() : null;
        r.dueOdometer = km;
        return r;
    }
}
