package com.motrilog.app.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Car make logos, downloaded once from a public dataset (github.com/filippofilip95/car-logos-dataset)
 * on a network thread and saved in the app's cache, so they show offline afterwards and the APK
 * stays small. Logos are the trademarks of their makers and are used only to identify the make.
 * Without internet the card keeps showing the make's initials.
 */
public final class LogoLoader {

    private static final String BASE =
            "https://raw.githubusercontent.com/filippofilip95/car-logos-dataset/master/logos/optimized/";
    private static final int MAX_BYTES = 300 * 1024;

    private static final ExecutorService NETWORK = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "motrilog-logos");
        t.setDaemon(true);
        return t;
    });
    private static final LruCache<String, Bitmap> MEMORY = new LruCache<>(40);
    /** Makes that failed this session (no internet, not in the dataset): not retried until restart. */
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();

    private LogoLoader() {
    }

    /** "Land Rover" -> "land-rover", "Mercedes-Benz" -> "mercedes-benz". Null for makes not in the catalog. */
    static String slug(String make) {
        String m = CarCatalog.normalizeMake(make);
        if (CarCatalog.models(m).length == 0) return null; // only known makes
        return m.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
    }

    /** Gives the logo to onLoaded on the UI thread, or nothing if there is none. */
    public static void load(Context context, String make, Consumer<Bitmap> onLoaded) {
        String slug = slug(make);
        if (slug == null || FAILED.contains(slug)) return;
        Bitmap cached = MEMORY.get(slug);
        if (cached != null) {
            onLoaded.accept(cached);
            return;
        }
        File file = new File(new File(context.getCacheDir(), "logos"), slug + ".png");
        NETWORK.execute(() -> {
            Bitmap bmp = file.exists() ? BitmapFactory.decodeFile(file.getPath()) : download(slug, file);
            if (bmp == null) {
                FAILED.add(slug);
                return;
            }
            MEMORY.put(slug, bmp);
            AppExecutors.main(() -> onLoaded.accept(bmp));
        });
    }

    private static Bitmap download(String slug, File file) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(BASE + slug + ".png").openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            if (conn.getResponseCode() != 200) return null;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = conn.getInputStream()) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    if (out.size() > MAX_BYTES) return null;
                }
            }
            byte[] bytes = out.toByteArray();
            Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            if (bmp == null) return null; // not an image
            File dir = file.getParentFile();
            if (dir != null && (dir.exists() || dir.mkdirs())) {
                try (FileOutputStream fos = new FileOutputStream(file)) {
                    fos.write(bytes);
                }
            }
            return bmp;
        } catch (Exception e) {
            return null; // offline or blocked: keep the initials
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
