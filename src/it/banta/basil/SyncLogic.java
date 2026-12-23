package it.banta.basil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Pure decisions for WebDAV sync, so the JVM tests can cover them: address safety, conflicts and snapshot rotation. */
final class SyncLogic {
    private SyncLogic() { }

    static final int KEEP_SNAPSHOTS = 7;

    /** Host part of an http(s) URL, lower case, without port or credentials; "" if it can't be read. */
    static String host(String url) {
        if (url == null) return "";
        String u = url.trim();
        int s = u.indexOf("://");
        if (s < 0) return "";
        u = u.substring(s + 3);
        int slash = u.indexOf('/');
        if (slash >= 0) u = u.substring(0, slash);
        int at = u.lastIndexOf('@');
        if (at >= 0) u = u.substring(at + 1);
        if (u.startsWith("[")) { int e = u.indexOf(']'); return e > 0 ? u.substring(1, e).toLowerCase(Locale.ROOT) : ""; }
        int colon = u.indexOf(':');
        if (colon >= 0) u = u.substring(0, colon);
        return u.toLowerCase(Locale.ROOT);
    }

    /** LAN, loopback, link-local, Tailscale/CGNAT or .local/.lan names: the only places plain http is allowed. */
    static boolean privateHost(String host) {
        if (host == null || host.isEmpty()) return false;
        if (host.equals("localhost") || host.endsWith(".local") || host.endsWith(".lan") || host.endsWith(".home.arpa") || host.endsWith(".ts.net")) return true;
        if (host.equals("::1") || host.startsWith("fd") || host.startsWith("fe80:")) return host.contains(":");
        String[] p = host.split("\\.");
        if (p.length != 4) return false;
        int[] n = new int[4];
        try { for (int i = 0; i < 4; i++) { n[i] = Integer.parseInt(p[i]); if (n[i] < 0 || n[i] > 255) return false; } }
        catch (NumberFormatException e) { return false; }
        return n[0] == 10 || n[0] == 127 || (n[0] == 192 && n[1] == 168) || (n[0] == 172 && n[1] >= 16 && n[1] <= 31)
                || (n[0] == 169 && n[1] == 254) || (n[0] == 100 && n[1] >= 64 && n[1] <= 127);
    }

    static final int OK = 0, NEED_CONFIRM = 1, REFUSE = 2;

    /** https is always fine; http only to a private host the user confirmed; anything else is refused. */
    static int addressCheck(String url, String confirmedHost) {
        if (url == null) return REFUSE;
        String u = url.trim().toLowerCase(Locale.ROOT);
        if (u.startsWith("https://")) return host(u).isEmpty() ? REFUSE : OK;
        if (!u.startsWith("http://")) return REFUSE;
        String h = host(u);
        if (!privateHost(h)) return REFUSE;
        return h.equals(confirmedHost) ? OK : NEED_CONFIRM;
    }

    static final int UPLOAD = 0, CONFLICT = 1;

    /**
     * Before an upload: remoteEtag is the server's current ETag ("" if the file doesn't exist), lastEtag the one this
     * phone saw at its last successful sync ("" if never). Uploading is safe only if the remote file is still the one we
     * last saw, or there is none.
     */
    static int beforeUpload(String remoteEtag, String lastEtag) {
        if (remoteEtag == null || remoteEtag.isEmpty()) return UPLOAD;
        if (lastEtag != null && !lastEtag.isEmpty() && strip(remoteEtag).equals(strip(lastEtag))) return UPLOAD;
        return CONFLICT;
    }

    static final int NOTHING = 2, DOWNLOAD = 3;

    /**
     * One-button sync (same rules as Basil for iPhone): remote = the server's ETag now ("" if none), last = what this
     * phone saw at its last sync, localChanged = this phone's data differs from what it last synced.
     */
    static int decide(String remoteEtag, String lastEtag, boolean localChanged) {
        if (remoteEtag == null || remoteEtag.isEmpty()) return UPLOAD;
        if (beforeUpload(remoteEtag, lastEtag) == UPLOAD) return localChanged ? UPLOAD : NOTHING;
        if (!localChanged && lastEtag != null && !lastEtag.isEmpty()) return DOWNLOAD;
        return CONFLICT;
    }

    /** Short fingerprint of backup tables (FNV-1a), to tell whether this phone changed anything since the last sync. */
    static String fingerprint(String tablesJson) {
        int h = 0x811c9dc5;
        for (int i = 0; i < tablesJson.length(); i++) { h ^= tablesJson.charAt(i); h *= 16777619; }
        return Integer.toHexString(h) + ":" + tablesJson.length();
    }

    /** Weak and strong ETags compare equal for this purpose. */
    static String strip(String etag) {
        String e = etag.trim();
        if (e.startsWith("W/")) e = e.substring(2);
        return e;
    }

    /** Snapshot file name for a day key (yyyy-MM-dd). */
    static String snapshotName(String day) { return "basil-" + day + ".json"; }

    /** The snapshots to delete so only the newest KEEP_SNAPSHOTS remain. */
    static List<String> toDelete(List<String> names) {
        List<String> sorted = new ArrayList<String>(names);
        Collections.sort(sorted);
        List<String> del = new ArrayList<String>();
        for (int i = 0; i < sorted.size() - KEEP_SNAPSHOTS; i++) del.add(sorted.get(i));
        return del;
    }

    /** Folder URL the backup lives in (ends with /). */
    static String folder(String fileUrl) {
        int i = fileUrl.lastIndexOf('/');
        return i >= 0 ? fileUrl.substring(0, i + 1) : fileUrl;
    }
}
