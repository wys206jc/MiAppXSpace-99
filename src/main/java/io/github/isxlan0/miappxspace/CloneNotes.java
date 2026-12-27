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

    private static synchronized Properties load() {
        try {
            // Stamp cache (mtime+length): system_server reads this on
            // the PMS hot path (1.1.12 DisplayHooks), so do not re-read
            // the file per call; a remark edit changes length and/or
            // mtime (set() also bumps mtime explicitly).
            String stamp = FILE.isFile() ? FILE.lastModified() + ":" + FILE.length() : "none";
            if (cache == null || !stamp.equals(cacheStamp)) {
                Properties p = new Properties();
                if (FILE.isFile()) try (InputStream in = new FileInputStream(FILE)) { p.load(in); }
                cache = p;
                cacheStamp = stamp;
            }
            return cache;
        } catch (Throwable ignored) { return new Properties(); }
    }

    static String get(String pkg, int user) {
        String v = load().getProperty(pkg + "@" + user);
        return v == null ? "" : v;
    }

    // True when value is some remark name registered for this space.
    // The launcher fallback hook uses it to recognise a title the
    // server-side DisplayHooks already replaced with the remark, so
    // it does not append the space suffix a second time (1.1.12
    // device: "remark\u00b7998" when the package lookup missed).
    static boolean isNoteForUser(String value, int user) {
        if (value == null || value.isEmpty()) return false;
        Properties notes = load();
        for (String key : notes.stringPropertyNames())
            if (key.endsWith("@" + user) && value.equals(notes.getProperty(key))) return true;
        return false;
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
        Registry.DIR.setReadable(true, false);
    }
}
