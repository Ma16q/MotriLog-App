package com.motrilog.app.util;

import android.content.Context;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Car makes common in Saudi Arabia and their popular models, offered as suggestions
 * in the vehicle form. The user can still type any make or model.
 */
public final class CarCatalog {

    private static final Map<String, List<String>> MODELS = new LinkedHashMap<>();

    static {
        add("Toyota", "Camry", "Corolla", "Land Cruiser", "Hilux", "Yaris", "RAV4", "Prado", "Fortuner", "Avalon", "Innova", "Rush", "Raize", "Highlander", "Sequoia", "Crown");
        add("Hyundai", "Elantra", "Accent", "Sonata", "Tucson", "Santa Fe", "Creta", "Azera", "Palisade", "Kona", "Staria", "Grand i10");
        add("Nissan", "Sunny", "Altima", "Patrol", "Maxima", "X-Trail", "Pathfinder", "Kicks", "Navara", "Sentra", "Juke");
        add("Kia", "Cerato", "K5", "Sportage", "Sorento", "Pegas", "Rio", "Picanto", "Seltos", "Carnival", "Telluride", "K8");
        add("Lexus", "ES", "LX", "GX", "RX", "IS", "NX", "LS", "UX");
        add("Chevrolet", "Tahoe", "Suburban", "Silverado", "Malibu", "Captiva", "Groove", "Spark", "Traverse", "Camaro");
        add("GMC", "Yukon", "Sierra", "Acadia", "Terrain");
        add("Ford", "Explorer", "Expedition", "F-150", "Taurus", "Edge", "Territory", "Mustang", "Ranger", "Bronco");
        add("Honda", "Accord", "Civic", "CR-V", "Pilot", "City", "HR-V");
        add("Mazda", "Mazda 3", "Mazda 6", "CX-5", "CX-9", "CX-30", "CX-60", "CX-90");
        add("Mitsubishi", "Lancer", "Pajero", "Attrage", "ASX", "Outlander", "L200", "Montero Sport", "Xpander");
        add("Isuzu", "D-Max", "MU-X");
        add("Suzuki", "Dzire", "Swift", "Ciaz", "Ertiga", "Jimny", "Vitara", "Grand Vitara");
        add("Changan", "Alsvin", "Eado", "CS35 Plus", "CS75 Plus", "CS85", "CS95", "UNI-K", "UNI-T");
        add("Geely", "Emgrand", "Coolray", "Tugella", "Okavango", "Monjaro", "Azkarra");
        add("MG", "MG5", "MG6", "MG ZS", "MG RX5", "MG HS", "MG GT", "MG RX8");
        add("Chery", "Tiggo 4", "Tiggo 7", "Tiggo 8", "Arrizo 6");
        add("Haval", "Jolion", "H6", "H9", "Dargo");
        add("Jetour", "X70", "X90", "Dashing", "T2");
        add("Dodge", "Charger", "Durango", "Challenger", "Ram");
        add("Jeep", "Grand Cherokee", "Wrangler", "Cherokee", "Compass", "Gladiator");
        add("Mercedes-Benz", "C-Class", "E-Class", "S-Class", "GLE", "GLS", "G-Class", "GLC", "A-Class");
        add("BMW", "3 Series", "5 Series", "7 Series", "X5", "X6", "X7", "X3");
        add("Audi", "A4", "A6", "A8", "Q5", "Q7", "Q8");
        add("Volkswagen", "Teramont", "Tiguan", "Passat", "Golf", "Touareg");
        add("Land Rover", "Range Rover", "Range Rover Sport", "Defender", "Discovery", "Evoque", "Velar");
        add("Cadillac", "Escalade", "CT5", "XT5", "XT6");
        add("Infiniti", "QX80", "QX60", "QX50", "Q50");
        add("Peugeot", "3008", "5008", "508", "2008", "Partner");
        add("Renault", "Duster", "Koleos", "Megane", "Symbol");
        add("Porsche", "Cayenne", "Macan", "911", "Panamera");
        add("Tesla", "Model 3", "Model Y", "Model S", "Model X");
        add("Lucid", "Air", "Gravity");
    }

    private CarCatalog() {
    }

    private static void add(String make, String... models) {
        MODELS.put(make, Arrays.asList(models));
    }

    public static String[] makes() {
        return MODELS.keySet().toArray(new String[0]);
    }

    /** Models of a make (case-insensitive); empty for an unknown make. */
    public static String[] models(String make) {
        if (make == null) return new String[0];
        for (Map.Entry<String, List<String>> e : MODELS.entrySet()) {
            if (e.getKey().equalsIgnoreCase(make.trim())) return e.getValue().toArray(new String[0]);
        }
        return new String[0];
    }

    /** The make as written in the catalog ("toyota" → "Toyota"), or the text as typed. */
    public static String normalizeMake(String make) {
        for (String m : MODELS.keySet()) {
            if (m.equalsIgnoreCase(make.trim())) return m;
        }
        return make.trim();
    }

    /**
     * Drawable of the make's logo, if the team has added a licensed logo file named
     * make_&lt;name&gt; (e.g. res/drawable/make_toyota.png). 0 when there is none: the app then
     * shows the make's initial instead.
     */
    public static int logoRes(Context c, String make) {
        if (make == null || make.trim().isEmpty()) return 0;
        String name = "make_" + make.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
        return c.getResources().getIdentifier(name, "drawable", c.getPackageName());
    }

    /** One or two letters for the badge: "Toyota" → "T", "Land Rover" → "LR", "MG" → "MG". */
    public static String initials(String make) {
        if (make == null || make.trim().isEmpty()) return "";
        String m = make.trim();
        if (m.length() <= 3 && m.equals(m.toUpperCase(Locale.ROOT))) return m;
        String[] parts = m.split("[\\s-]+");
        if (parts.length >= 2) {
            return ("" + parts[0].charAt(0) + parts[1].charAt(0)).toUpperCase(Locale.ROOT);
        }
        return m.substring(0, 1).toUpperCase(Locale.ROOT);
    }

    public static List<String> allMakes() {
        return new ArrayList<>(MODELS.keySet());
    }
}
