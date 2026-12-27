package io.github.isxlan0.miappxspace;

import java.io.*;
import java.util.Properties;

/** Clone remark names shared with the launcher hook via the registry dir.
 *  Written only by root ProfileControl; read by the home-process hook.
 *  Any failure degrades to "no remark", never breaks the launcher. */
final class CloneNotes {
    static final File FILE = new File(Registry.DIR, "notes.properties");
    private static Properties cache;
    private static String cacheStamp = "";

    static synchronized String get(String pkg, int user) {
        try {
            // Stamp includes length: mtime alone has coarse granularity
            // and a same-second remark edit was served stale from cache.
            // No cache: remark edits must be seen on the very next title
            // bind; stamp-based caching served stale remarks on device
            // even after the launcher restarted (1.1.10).
            if (true) {
                Properties p = new Properties();
                if (FILE.isFile()) try (InputStream in = new FileInputStream(FILE)) { p.load(in); }
                cache = p; cacheStamp = stamp;
            }
            String v = cache.getProperty(pkg + "@" + user);
            return v == null ? "" : v;
        } catch (Throwable ignored) { return ""; }
    }

    static void set(String pkg, int user, String value) throws Exception {
        Registry.DIR.mkdirs();
        Properties p = new Properties();
        if (FILE.isFile()) try (InputStream in = new FileInputStream(FILE)) { p.load(in); }
        if (value == null || value.isEmpty()) p.remove(pkg + "@" + user);
        else p.setProperty(pkg + "@" + user, value);
        File temp = new File(Registry.DIR, "notes.properties.new");
        try (OutputStream out = new FileOutputStream(temp)) { p.store(out, "clone notes"); }
        if (!temp.renameTo(FILE)) throw new IOException("notes rename failed");
        // Launcher (system app) must be able to read it; contents are only
        // user-chosen remark names, no sensitive data.
        FILE.setReadable(true, false);
        FILE.setLastModified(System.currentTimeMillis());
        Registry.DIR.setExecutable(true, false);
    }
}
