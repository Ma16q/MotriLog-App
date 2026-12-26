package com.motrilog.app.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.textfield.TextInputLayout;
import com.motrilog.app.DatabaseTest;
import com.motrilog.app.R;
import com.motrilog.app.model.FuelEntry;
import com.motrilog.app.model.MaintenanceRecord;
import com.motrilog.app.util.AppExecutors;
import com.motrilog.app.util.DateUtils;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowContentResolver;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowLooper;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Runs on the oldest Android version that the app supports, and on a new one. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = {26, 35}, qualifiers = "en-w392dp-h850dp")
public class ScreensTest extends DatabaseTest {

    private long car;

    @Before
    public void addCar() {
        car = addVehicle(50_000);
        MaintenanceRecord oil = new MaintenanceRecord();
        oil.vehicleId = car;
        oil.serviceType = "oil_change";
        oil.serviceDate = DateUtils.today().toString();
        oil.cost = 150;
        db.insertRecord(oil);
    }

    @Test
    public void everyScreenOpensInEnglish() throws Exception {
        openEveryScreen();
    }

    @Test
    @Config(qualifiers = "ar-w392dp-h850dp")
    public void everyScreenOpensInArabic() throws Exception {
        openEveryScreen();
        assertEquals(View.LAYOUT_DIRECTION_RTL, context.getResources().getConfiguration().getLayoutDirection());
    }

    private void openEveryScreen() throws Exception {
        LocalDate today = DateUtils.today();
        addFuel(car, today.minusDays(10).toString(), 50_400, 40, 93);
        long fuel = addFuel(car, today.toString(), 50_900, 42.35, 98.68).id;
        long record = db.getRecordsForVehicle(car).get(0).id;
        for (Class<? extends Activity> screen : new Class[]{MainActivity.class, OnboardingActivity.class,
                VehicleDetailsActivity.class, AddEditVehicleActivity.class, AddEditRecordActivity.class,
                FuelLogActivity.class, AddEditFuelActivity.class, RemindersActivity.class,
                AddEditReminderActivity.class, ReportsActivity.class, SaleReportActivity.class, SettingsActivity.class}) {
            open(screen, new Intent());
            Activity a = open(screen, new Intent().putExtra(BaseActivity.EXTRA_VEHICLE_ID, car)
                    .putExtra(BaseActivity.EXTRA_RECORD_ID, record).putExtra(BaseActivity.EXTRA_FUEL_ID, fuel));
            assertFalse(screen.getSimpleName() + " closed itself", a.isFinishing());
        }
    }

    @Test
    public void fuelLogShowsTheConsumption() throws Exception {
        Activity log = open(FuelLogActivity.class, forCar());
        assertEquals("—", text(log, R.id.tvAverage));
        assertEquals(View.VISIBLE, log.findViewById(R.id.emptyState).getVisibility());

        addFuel(car, "2026-01-05", 50_500, 40, 90);
        addFuel(car, "2026-01-15", 51_000, 40, 100);
        log = open(FuelLogActivity.class, forCar());
        assertEquals("12.5 km/L", text(log, R.id.tvAverage));
        assertEquals("190.00 SAR", text(log, R.id.tvTotalCost));
        assertEquals(View.GONE, log.findViewById(R.id.emptyState).getVisibility());
        assertTrue(text(open(VehicleDetailsActivity.class, forCar()), R.id.btnFuelLog).endsWith("12.5 km/L"));
    }

    @Test
    public void aFillUpIsSavedFromTheForm() throws Exception {
        Activity form = open(AddEditFuelActivity.class, forCar());
        assertEquals("50000", text(form, R.id.etOdometer));
        form.findViewById(R.id.btnSave).performClick();
        assertEquals("The first fill-up of a car asks for the fuel",
                View.VISIBLE, form.findViewById(R.id.tvFuelTypeError).getVisibility());
        ((MaterialButtonToggleGroup) form.findViewById(R.id.groupFuelType)).check(R.id.btnFuel95);
        type(form, R.id.etOdometer, "50450");
        type(form, R.id.etLiters, "42.5");
        type(form, R.id.etCost, "99");
        assertEquals("= 2.33 SAR per litre", layout(form, R.id.tilCost).getHelperText());
        ((CheckBox) form.findViewById(R.id.cbFullTank)).setChecked(false);
        form.findViewById(R.id.btnSave).performClick();
        waitForBackgroundWork();

        assertTrue(form.isFinishing());
        assertEquals(1, db.getFuelEntries(car).size());
        FuelEntry saved = db.getFuelEntries(car).get(0);
        assertEquals(DateUtils.today().toString(), saved.fillDate);
        assertEquals(50_450, saved.odometer);
        assertEquals(42.5, saved.liters, 0);
        assertEquals(99, saved.cost, 0);
        assertFalse(saved.fullTank);
        assertEquals("95", saved.fuelType);
        assertEquals(50_450, db.getVehicle(car).currentOdometer);
        assertEquals("The car's next fill-up starts with 95", "95", db.getVehicle(car).fuelType);
    }

    @Test
    public void theLitresAreEstimatedFromTheCost() throws Exception {
        Activity form = open(AddEditFuelActivity.class, forCar());
        ((MaterialButtonToggleGroup) form.findViewById(R.id.groupFuelType)).check(R.id.btnFuel95);
        type(form, R.id.etCost, "100");
        assertEquals("100 SAR at 2.33 SAR per litre", "42.9", text(form, R.id.etLiters));
        ((MaterialButtonToggleGroup) form.findViewById(R.id.groupFuelType)).check(R.id.btnFuel91);
        assertEquals("At 2.18 SAR per litre", "45.9", text(form, R.id.etLiters));

        type(form, R.id.etLiters, "46.2"); // the pump showed the litres
        type(form, R.id.etCost, "101");
        assertEquals("Typed litres are not changed", "46.2", text(form, R.id.etLiters));
    }

    @Test
    public void theEstimateFollowsThePriceOfTheLastFillUp() throws Exception {
        FuelEntry last = addFuel(car, DateUtils.today().minusDays(7).toString(), 50_100, 40, 96); // 2.40 a litre
        last.fuelType = "95";
        db.updateFuelEntry(last);
        db.setVehicleFuelType(car, "95");

        Activity form = open(AddEditFuelActivity.class, forCar());
        assertEquals(R.id.btnFuel95, ((MaterialButtonToggleGroup) form.findViewById(R.id.groupFuelType)).getCheckedButtonId());
        type(form, R.id.etCost, "120");
        assertEquals("50", text(form, R.id.etLiters));
    }

    @Test
    public void theFormRefusesValuesThatCannotBeRight() throws Exception {
        LocalDate today = DateUtils.today();
        addFuel(car, today.minusDays(20).toString(), 50_400, 40, 93);
        FuelEntry middle = addFuel(car, today.minusDays(10).toString(), 50_900, 40, 93);
        addFuel(car, today.toString(), 51_400, 40, 93);

        Activity form = open(AddEditFuelActivity.class, forCar().putExtra(BaseActivity.EXTRA_FUEL_ID, middle.id));
        type(form, R.id.etLiters, "0");
        type(form, R.id.etCost, "");
        for (String wrong : new String[]{"50400", "51400", ""}) { // the fill-ups before and after, and nothing
            type(form, R.id.etOdometer, wrong);
            form.findViewById(R.id.btnSave).performClick();
            assertNotNull(wrong, layout(form, R.id.tilOdometer).getError());
        }
        assertNotNull(layout(form, R.id.tilLiters).getError());
        assertNotNull(layout(form, R.id.tilCost).getError());
        assertFalse(form.isFinishing());

        type(form, R.id.etOdometer, "50950");
        type(form, R.id.etLiters, "41");
        type(form, R.id.etCost, "0");
        form.findViewById(R.id.btnSave).performClick();
        waitForBackgroundWork();
        assertNull(layout(form, R.id.tilOdometer).getError());
        assertEquals(50_950, db.getFuelEntry(middle.id).odometer);
    }

    @Test
    public void theReportSplitsServicesAndFuel() throws Exception {
        LocalDate today = DateUtils.today();
        addFuel(car, today.toString(), 50_400, 40, 93);
        Activity report = open(ReportsActivity.class, new Intent());
        assertEquals("243.00 SAR", text(report, R.id.tvYearTotal));
        assertEquals("Services: 150.00 SAR • Fuel: 93.00 SAR", text(report, R.id.tvCostSplit));
        assertEquals(View.GONE, report.findViewById(R.id.cardConsumption).getVisibility());

        addFuel(car, today.toString(), 50_900, 40, 93);
        report = open(ReportsActivity.class, new Intent());
        assertEquals("Average for the year: 12.5 km/L", text(report, R.id.tvYearConsumption));
        report.findViewById(R.id.btnShare).performClick();
        Intent chooser = Shadows.shadowOf(report).getNextStartedActivity();
        String shared = ((Intent) chooser.getParcelableExtra(Intent.EXTRA_INTENT)).getStringExtra(Intent.EXTRA_TEXT);
        assertTrue(shared, shared.contains("Total: 336.00 SAR") && shared.contains("Average for the year: 12.5 km/L"));
    }

    @Test
    public void aBackupIsRestoredOnlyAfterTheUserConfirms() throws Exception {
        Uri file = Uri.parse("content://files/backup.zip");
        ByteArrayOutputStream contents = new ByteArrayOutputStream();
        ShadowContentResolver resolver = Shadows.shadowOf(context.getContentResolver());
        resolver.registerOutputStreamSupplier(file, () -> contents);
        resolver.registerInputStreamSupplier(file, () -> new ByteArrayInputStream(contents.toByteArray()));

        Activity settings = open(SettingsActivity.class, new Intent());
        pickFile(settings, R.id.btnExport, Intent.ACTION_CREATE_DOCUMENT, file);
        db.deleteVehicle(car);

        pickFile(settings, R.id.btnImport, Intent.ACTION_OPEN_DOCUMENT, file);
        AlertDialog question = (AlertDialog) ShadowDialog.getLatestDialog();
        String message = ((TextView) question.findViewById(android.R.id.message)).getText().toString();
        assertTrue(message, message.contains("Vehicles: 1\nServices: 1\nFill-ups: 0\nReminders: 0"));
        question.getButton(DialogInterface.BUTTON_NEGATIVE).performClick();
        waitForBackgroundWork();
        assertTrue(db.getAllVehicles().isEmpty());

        pickFile(settings, R.id.btnImport, Intent.ACTION_OPEN_DOCUMENT, file);
        question = (AlertDialog) ShadowDialog.getLatestDialog();
        question.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        waitForBackgroundWork();
        assertEquals("Camry", db.getVehicle(car).model);
    }

    @Test
    public void theBuyerReportKeepsTheSellersChoiceWhenTheScreenTurns() throws Exception {
        ActivityController<SaleReportActivity> screen = Robolectric.buildActivity(SaleReportActivity.class, forCar()).setup();
        waitForBackgroundWork();
        CompoundButton costs = screen.get().findViewById(R.id.swCosts);
        assertFalse("Costs are hidden from the buyer at first", costs.isChecked());
        costs.setChecked(true);
        screen.recreate();
        waitForBackgroundWork();
        assertTrue(((CompoundButton) screen.get().findViewById(R.id.swCosts)).isChecked());
        assertTrue(((CompoundButton) screen.get().findViewById(R.id.swReceipts)).isChecked());
    }

    @Test
    public void theReportKeepsTheChosenCarWhenTheScreenTurns() throws Exception {
        ActivityController<ReportsActivity> screen = Robolectric.buildActivity(ReportsActivity.class, new Intent()).setup();
        waitForBackgroundWork();
        AutoCompleteTextView vehicle = screen.get().findViewById(R.id.dropVehicle);
        vehicle.setText("Toyota Camry 2021", false);
        vehicle.getOnItemClickListener().onItemClick(null, null, 1, 1);
        screen.recreate();
        waitForBackgroundWork();
        assertEquals("Toyota Camry 2021", text(screen.get(), R.id.dropVehicle));
        screen.get().findViewById(R.id.btnShare).performClick();
        Intent chooser = Shadows.shadowOf(screen.get()).getNextStartedActivity();
        String shared = ((Intent) chooser.getParcelableExtra(Intent.EXTRA_INTENT)).getStringExtra(Intent.EXTRA_TEXT);
        assertTrue(shared, shared.contains("Vehicle: Toyota Camry 2021"));
    }

    @Test
    public void theReminderFormKeepsWhatWasChosenWhenTheScreenTurns() throws Exception {
        ActivityController<AddEditReminderActivity> screen =
                Robolectric.buildActivity(AddEditReminderActivity.class, forCar()).setup();
        waitForBackgroundWork();
        AutoCompleteTextView kind = screen.get().findViewById(R.id.dropKind);
        kind.getOnItemClickListener().onItemClick(null, null, 0, 0); // periodic inspection
        screen.recreate();
        waitForBackgroundWork();
        screen.get().findViewById(R.id.btnSave).performClick();
        assertNull("The kind is still chosen", layout(screen.get(), R.id.tilKind).getError());
        assertNotNull("Only the date is missing", layout(screen.get(), R.id.tilDueDate).getError());
        assertFalse(screen.get().isFinishing());
    }

    /** Presses a backup button and answers the system file picker that it opens. */
    private static void pickFile(Activity settings, int button, String action, Uri file) throws Exception {
        settings.findViewById(button).performClick();
        Intent picker = Shadows.shadowOf(settings).getNextStartedActivity();
        assertEquals(action, picker.getAction());
        Shadows.shadowOf(settings).receiveResult(picker, Activity.RESULT_OK, new Intent().setData(file));
        waitForBackgroundWork();
    }

    // ------------------------------------------------------------------ helpers

    private Intent forCar() {
        return new Intent().putExtra(BaseActivity.EXTRA_VEHICLE_ID, car);
    }

    private static <T extends Activity> T open(Class<T> screen, Intent intent) throws Exception {
        T activity = Robolectric.buildActivity(screen, intent).setup().get();
        waitForBackgroundWork();
        return activity;
    }

    /** Lets a click start its work, waits for the database thread, then shows the results on the screen. */
    private static void waitForBackgroundWork() throws Exception {
        ShadowLooper.idleMainLooper();
        CountDownLatch done = new CountDownLatch(1);
        AppExecutors.db(done::countDown);
        assertTrue(done.await(10, TimeUnit.SECONDS));
        ShadowLooper.idleMainLooper();
    }

    private static String text(Activity a, int id) {
        return ((TextView) a.findViewById(id)).getText().toString();
    }

    private static void type(Activity a, int id, String text) {
        ((EditText) a.findViewById(id)).setText(text);
    }

    private static TextInputLayout layout(Activity a, int id) {
        return a.findViewById(id);
    }
}
