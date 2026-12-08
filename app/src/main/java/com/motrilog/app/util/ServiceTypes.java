package com.motrilog.app.util;

import android.content.Context;

import com.motrilog.app.R;

import java.util.Arrays;
import java.util.List;

/**
 * Service types with their default life span (km and/or days).
 * These are common, general intervals; the user can change them for each reminder
 * and should follow the vehicle's owner manual.
 */
public final class ServiceTypes {

    public static final class Type {
        public final String key;
        public final int labelRes;
        /** Default km until the next service, 0 = none. */
        public final int defaultKm;
        /** Default days until the next service, 0 = none. */
        public final int defaultDays;

        Type(String key, int labelRes, int defaultKm, int defaultDays) {
            this.key = key;
            this.labelRes = labelRes;
            this.defaultKm = defaultKm;
            this.defaultDays = defaultDays;
        }

        public boolean hasDefaultInterval() {
            return defaultKm > 0 || defaultDays > 0;
        }
    }

    public static final List<Type> ALL = Arrays.asList(
            new Type("OIL_CHANGE", R.string.st_oil_change, 5000, 180),
            new Type("OIL_FILTER", R.string.st_oil_filter, 5000, 180),
            new Type("AIR_FILTER", R.string.st_air_filter, 15000, 365),
            new Type("AC_FILTER", R.string.st_ac_filter, 15000, 365),
            new Type("TIRE_ROTATION", R.string.st_tire_rotation, 10000, 0),
            new Type("TIRES", R.string.st_tires, 40000, 1460),
            new Type("BRAKE_PADS", R.string.st_brake_pads, 30000, 0),
            new Type("BATTERY", R.string.st_battery, 0, 730),
            new Type("COOLANT", R.string.st_coolant, 40000, 730),
            new Type("SPARK_PLUGS", R.string.st_spark_plugs, 40000, 0),
            new Type("TRANSMISSION_OIL", R.string.st_transmission_oil, 60000, 0),
            new Type("REPAIR", R.string.st_repair, 0, 0),
            new Type("OTHER", R.string.st_other, 0, 0));

    private ServiceTypes() {
    }

    public static Type find(String key) {
        for (Type t : ALL) {
            if (t.key.equals(key)) return t;
        }
        return null;
    }

    public static String label(Context c, String key) {
        Type t = find(key);
        return t != null ? c.getString(t.labelRes) : key;
    }

    public static String[] labels(Context c) {
        String[] out = new String[ALL.size()];
        for (int i = 0; i < out.length; i++) out[i] = c.getString(ALL.get(i).labelRes);
        return out;
    }
}
