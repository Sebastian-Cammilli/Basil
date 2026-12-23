package it.banta.basil;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Optional WebDAV backup (Nextcloud, ownCloud, a NAS, Koofr…). Uploads/downloads the same versioned JSON as the file
 * backup. The address and login live in their own prefs file so they are never written into a backup.
 *
 * Safety: an upload only replaces the remote file if it is still the one this phone last saw (ETag + If-Match);
 * otherwise it stops with a {@link Conflict} and the user chooses. Every upload also writes a dated snapshot and keeps
 * the newest 7. Plain http is allowed only to a private address the user confirmed.
 */
final class Sync {
    private Sync() { }

    /** The remote backup changed since this phone last synced. */
    static final class Conflict extends Exception {
        final String remoteDevice; final long remoteCreated;
        Conflict(String device, long created) { super("conflict"); remoteDevice = device; remoteCreated = created; }
    }

    static SharedPreferences sp(Context c) { return c.getSharedPreferences("basil_sync", Context.MODE_PRIVATE); }

    static String url(Context c) { return sp(c).getString("url", ""); }
    static String user(Context c) { return sp(c).getString("user", ""); }
    static boolean auto(Context c) { return sp(c).getBoolean("auto", false); }
    static long last(Context c) { return sp(c).getLong("last", 0); }
    static String httpOkHost(Context c) { return sp(c).getString("httpOk", ""); }
    static boolean conflictPending(Context c) { return sp(c).getBoolean("conflict", false); }
    static boolean configured(Context c) { return SyncLogic.addressCheck(url(c), httpOkHost(c)) == SyncLogic.OK; }

    static void save(Context c, String url, String user, String pass, boolean auto) {
        String old = url(c);
        SharedPreferences.Editor e = sp(c).edit().putString("url", url.trim()).putString("user", user.trim()).putBoolean("auto", auto);
        if (!old.equals(url.trim())) e.remove("etag").remove("conflict");
        if (pass != null) e.putString("pass", SecretBox.seal(pass));
        e.apply();
    }

    /** The WebDAV password; one saved by Basil 2.2 or older in plain text is sealed with the Keystore on first use. */
    static String password(Context c) {
        String v = sp(c).getString("pass", "");
        if (!v.isEmpty() && !SecretBox.sealed(v)) {
            String s = SecretBox.seal(v);
            if (SecretBox.sealed(s)) sp(c).edit().putString("pass", s).apply();
        }
        return SecretBox.open(v);
    }

    static void confirmHttp(Context c, String host) { sp(c).edit().putString("httpOk", host).apply(); }
    static void setAuto(Context c, boolean on) { sp(c).edit().putBoolean("auto", on).apply(); }

    /** A random id for this install, written into backups so a conflict can say where the other copy came from. */
    static String device(Context c) {
        String d = sp(c).getString("device", "");
        if (d.isEmpty()) {
            d = android.os.Build.MODEL + " · " + Long.toHexString(Double.doubleToLongBits(Math.random())).substring(0, 6);
            sp(c).edit().putString("device", d).apply();
        }
        return d;
    }

    /** The backup file: the URL as given if it ends in .json, otherwise basil-backup.json inside that folder. */
    static String fileUrl(Context c) {
        String u = url(c);
        if (u.toLowerCase(Locale.ROOT).endsWith(".json")) return u;
        return (u.endsWith("/") ? u : u + "/") + "basil-backup.json";
    }

    static HttpURLConnection open(Context c, String target, String method) throws Exception {
        if (!configured(c)) throw new Exception("use an https:// address");
        HttpURLConnection h = (HttpURLConnection) new URL(target).openConnection();
        h.setConnectTimeout(15000);
        h.setReadTimeout(30000);
        h.setInstanceFollowRedirects(false); // never resend the login to another address
        h.setRequestMethod(method);
        h.setRequestProperty("User-Agent", "Basil/" + BuildInfo.VERSION);
        String user = user(c), pass = password(c);
        if (!user.isEmpty()) {
            String token = Base64.encodeToString((user + ":" + pass).getBytes("UTF-8"), Base64.NO_WRAP);
            h.setRequestProperty("Authorization", "Basic " + token);
        }
        return h;
    }

    static String read(HttpURLConnection h) throws Exception {
        InputStream in = h.getInputStream();
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return bo.toString("UTF-8");
    }

    /** Current ETag of the remote backup, "" if there is none. */
    static String remoteEtag(Context c) throws Exception {
        HttpURLConnection h = open(c, fileUrl(c), "HEAD");
        int code = h.getResponseCode();
        String e = h.getHeaderField("ETag");
        h.disconnect();
        if (code == 404) return "";
        if (code < 200 || code >= 300) throw new Exception("HTTP " + code);
        return e == null ? "?" : e; // a server without ETags: treat an existing file as unknown
    }

    static int put(Context c, String target, byte[] body, String ifMatch, boolean ifNoneMatch, String[] etagOut) throws Exception {
        HttpURLConnection h = open(c, target, "PUT");
        h.setDoOutput(true);
        h.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        if (ifMatch != null) h.setRequestProperty("If-Match", ifMatch);
        else if (ifNoneMatch) h.setRequestProperty("If-None-Match", "*");
        h.setFixedLengthStreamingMode(body.length);
        OutputStream os = h.getOutputStream();
        os.write(body);
        os.close();
        int code = h.getResponseCode();
        if (etagOut != null) etagOut[0] = h.getHeaderField("ETag");
        h.disconnect();
        return code;
    }

    /** The backup JSON with this phone's revision and id added. */
    static byte[] backupBody(Context c) throws Exception {
        JSONObject o = new JSONObject(new Prefs(c).exportAll());
        long rev = sp(c).getLong("rev", 0) + 1;
        o.put("revision", rev);
        o.put("device", device(c));
        sp(c).edit().putLong("rev", rev).apply();
        return o.toString(1).getBytes("UTF-8");
    }

    /**
     * Uploads a full backup. force = replace the remote file even if it changed elsewhere ("Keep this phone's").
     * Throws {@link Conflict} when the remote file changed since the last sync. Call off the main thread.
     */
    static void upload(Context c, boolean force) throws Exception {
        String last = sp(c).getString("etag", "");
        String remote = remoteEtag(c);
        if (!force && SyncLogic.beforeUpload(remote, last) == SyncLogic.CONFLICT) throw conflict(c);
        byte[] body = backupBody(c);
        String[] et = new String[1];
        String ifMatch = force || remote.isEmpty() || remote.equals("?") ? null : remote;
        int code = put(c, fileUrl(c), body, ifMatch, !force && remote.isEmpty(), et);
        if (code == 412) throw conflict(c);
        if (code < 200 || code >= 300) throw new Exception("HTTP " + code);
        String etag = et[0] != null ? et[0] : remoteEtag(c);
        sp(c).edit().putLong("last", System.currentTimeMillis()).putString("etag", etag).putBoolean("conflict", false).putString("hash", fingerprint(c)).apply();
        try { saveBase(c, new JSONObject(new String(body, "UTF-8")).getJSONObject("tables")); } catch (Exception ignored) { }
        snapshot(c, body);
    }

    static Conflict conflict(Context c) {
        sp(c).edit().putBoolean("conflict", true).apply();
        String dev = ""; long created = 0;
        try {
            JSONObject o = new JSONObject(fetch(c, fileUrl(c), null));
            dev = o.optString("device", ""); created = o.optLong("created", 0);
        } catch (Exception ignored) { }
        return new Conflict(dev, created);
    }

    /**
     * Dated copy next to the backup; keeps the newest 7. The names this phone wrote are remembered locally (Android's
     * HTTP client can't send PROPFIND to list the folder). Best effort: a failure here never fails the upload.
     */
    static void snapshot(Context c, byte[] body) {
        try {
            String folder = SyncLogic.folder(fileUrl(c));
            String day = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date());
            String name = SyncLogic.snapshotName(day);
            int code = put(c, folder + name, body, null, false, null);
            if (code < 200 || code >= 300) return;
            java.util.Set<String> mine = new java.util.TreeSet<String>(sp(c).getStringSet("snaps", new java.util.HashSet<String>()));
            mine.add(name);
            List<String> del = SyncLogic.toDelete(new java.util.ArrayList<String>(mine));
            for (String old : del) {
                HttpURLConnection d = open(c, folder + old, "DELETE");
                int dc = d.getResponseCode();
                d.disconnect();
                if ((dc >= 200 && dc < 300) || dc == 404) mine.remove(old);
            }
            sp(c).edit().putStringSet("snaps", new java.util.HashSet<String>(mine)).apply();
        } catch (Exception ignored) { }
    }

    /** Saves this phone's data as a separate file and leaves the remote backup alone ("Save a copy"). */
    static String uploadCopy(Context c) throws Exception {
        String name = "basil-conflict-" + new SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.ROOT).format(new Date()) + ".json";
        int code = put(c, SyncLogic.folder(fileUrl(c)) + name, backupBody(c), null, true, null);
        if (code < 200 || code >= 300) throw new Exception("HTTP " + code);
        return name;
    }

    static String fetch(Context c, String target, String[] etagOut) throws Exception {
        HttpURLConnection h = open(c, target, "GET");
        int code = h.getResponseCode();
        if (code == 404) { h.disconnect(); throw new Exception("no backup there yet"); }
        if (code < 200 || code >= 300) { h.disconnect(); throw new Exception("HTTP " + code); }
        if (etagOut != null) etagOut[0] = h.getHeaderField("ETag");
        String s = read(h);
        h.disconnect();
        return s;
    }

    /** Downloads the backup text (does not apply it). Call off the main thread. */
    static String download(Context c, String[] etagOut) throws Exception { return fetch(c, fileUrl(c), etagOut); }

    /** After a restore from the remote file: this phone is now in step with it. */
    static void markRestored(Context c, String etag) {
        sp(c).edit().putString("etag", etag == null ? "" : etag).putBoolean("conflict", false).putLong("last", System.currentTimeMillis())
                .putString("hash", fingerprint(c)).apply();
        try { saveBase(c, localTables(c)); } catch (Exception ignored) { }
    }

    /* ---------- three-way merge: the copy both phones had at the last sync ---------- */

    static java.io.File baseFile(Context c) { return new java.io.File(c.getFilesDir(), "sync-base.json"); }

    static void saveBase(Context c, JSONObject tables) {
        try {
            java.io.File tmp = new java.io.File(c.getFilesDir(), "sync-base.json.tmp");
            java.io.FileOutputStream o = new java.io.FileOutputStream(tmp);
            o.write(tables.toString().getBytes("UTF-8"));
            o.close();
            tmp.renameTo(baseFile(c));
        } catch (Exception ignored) { }
    }

    static JSONObject base(Context c) {
        try {
            java.io.File f = baseFile(c);
            if (!f.exists()) return null;
            byte[] b = new byte[(int) f.length()];
            java.io.FileInputStream in = new java.io.FileInputStream(f);
            int n = 0; while (n < b.length) { int r = in.read(b, n, b.length - n); if (r < 0) break; n += r; }
            in.close();
            return new JSONObject(new String(b, 0, n, "UTF-8"));
        } catch (Exception e) { return null; }
    }

    static JSONObject localTables(Context c) throws Exception { return new JSONObject(new Prefs(c).exportAll()).getJSONObject("tables"); }

    /** Result of trying to merge both phones' changes; remoteText/etag are what was merged against. */
    static final class Merged {
        SyncMerge.Result result; String remoteText, etag, device = "";
    }

    /** Downloads the server copy and merges it with this phone's data against the last synced copy. Off the main thread. */
    static Merged prepareMerge(Context c) throws Exception {
        Merged m = new Merged();
        String[] et = new String[1];
        m.remoteText = download(c, et);
        m.etag = et[0];
        JSONObject remote = Migration.upgradeBackup(new JSONObject(m.remoteText), System.currentTimeMillis());
        m.device = remote.optString("device", "");
        m.result = SyncMerge.merge(base(c), localTables(c), remote.getJSONObject("tables"));
        return m;
    }

    /** Applies a merge on this phone (if it changes anything here) and uploads it in place of the server copy it was made from. */
    static void commitMerge(Context c, Merged m) throws Exception {
        JSONObject root = new JSONObject(new Prefs(c).exportAll());
        root.put("tables", m.result.tables);
        if (m.result.changedLocal) new Prefs(c).importAll(root.toString());
        JSONObject o = new JSONObject(new Prefs(c).exportAll());
        long rev = sp(c).getLong("rev", 0) + 1;
        o.put("revision", rev);
        o.put("device", device(c));
        byte[] body = o.toString(1).getBytes("UTF-8");
        String[] tag = new String[1];
        int code = put(c, fileUrl(c), body, m.etag, false, tag);
        if (code == 412) throw conflict(c);
        if (code < 200 || code >= 300) throw new Exception("HTTP " + code);
        sp(c).edit().putLong("rev", rev).putLong("last", System.currentTimeMillis()).putString("etag", tag[0] != null ? tag[0] : remoteEtag(c))
                .putBoolean("conflict", false).putString("hash", fingerprint(c)).apply();
        saveBase(c, o.getJSONObject("tables"));
        snapshot(c, body);
    }

    /** Fingerprint of this phone's data (all tables except the cache and small bookkeeping values). */
    static String fingerprint(Context c) {
        try {
            JSONObject t = new JSONObject(new Prefs(c).exportAll()).getJSONObject("tables");
            org.json.JSONArray meta = t.optJSONArray("meta"), keep = new org.json.JSONArray();
            for (int i = 0; meta != null && i < meta.length(); i++) {
                String k = meta.getJSONObject(i).optString("key");
                if (!k.equals("auditAt") && !k.startsWith("sync") && !k.equals("backupAt") && !k.equals("nudgeAt") && !k.equals("firstUse")) keep.put(meta.get(i));
            }
            t.put("meta", keep);
            StringBuilder sb = new StringBuilder();
            for (String n : Db.TABLES) if (!n.equals("cache")) sb.append(n).append(t.optJSONArray(n) == null ? "[]" : t.optJSONArray(n).toString());
            return SyncLogic.fingerprint(sb.toString());
        } catch (Exception e) { return ""; }
    }

    static boolean changedSinceSync(Context c) { return !fingerprint(c).equals(sp(c).getString("hash", "")); }

    /** What one-button sync should do now (SyncLogic.decide). remote[0] gets the server's ETag. Off the main thread. */
    static int decide(Context c, String[] remote) throws Exception {
        String r = remoteEtag(c);
        if (remote != null) remote[0] = r;
        return SyncLogic.decide(r, sp(c).getString("etag", ""), changedSinceSync(c));
    }

    /**
     * Automatic sync when the app goes to the background: uploads this phone's changes if the server copy is still the
     * one it last saw. Anything else (the other phone changed too) waits for the user. Best effort, silent.
     */
    static void maybeAuto(final Context c) {
        if (!auto(c) || !configured(c) || conflictPending(c) || !changedSinceSync(c)) return;
        new Thread(new Runnable() {
            public void run() {
                try { if (decide(c, null) == SyncLogic.UPLOAD) upload(c, false); else sp(c).edit().putBoolean("remoteNewer", true).apply(); }
                catch (Exception ignored) { }
            }
        }).start();
    }
}
