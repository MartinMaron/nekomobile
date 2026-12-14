package de.eneko.nekomobile.framework.ftp;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateFormat;

import java.util.Date;
import java.util.UUID;

/** Status der drei Startseiten-Aktionen für einen Mitarbeiter. */
public final class FtpTransferHistory {
    private static final String SESSION = UUID.randomUUID().toString();
    private static final String OLD_SEPARATOR = " · ";
    private final Context context;
    private final SharedPreferences preferences;

    public FtpTransferHistory(Context context, String employee) {
        this.context = context.getApplicationContext();
        preferences = this.context.getSharedPreferences("ftp_status_" + employee, Context.MODE_PRIVATE);
        if (!SESSION.equals(preferences.getString("session", null))) {
            SharedPreferences.Editor edit = preferences.edit().putString("session", SESSION)
                    .remove("current_action").remove("current_message");
            for (FTPManager.Action action : FTPManager.Action.values()) edit.remove("waiting_" + action.name());
            edit.apply();
        }
    }

    public void listen(SharedPreferences.OnSharedPreferenceChangeListener listener) {
        preferences.registerOnSharedPreferenceChangeListener(listener);
    }

    public void stopListening(SharedPreferences.OnSharedPreferenceChangeListener listener) {
        preferences.unregisterOnSharedPreferenceChangeListener(listener);
    }

    public String result(FTPManager.Action action) {
        String result = preferences.getString("result_" + action.name(), null);
        if (result != null) {
            // Ältere Einträge trennten Zeitstempel und Meldung mit einem Mittelpunkt.
            int separator = result.indexOf(OLD_SEPARATOR);
            int newline = result.indexOf('\n');
            if (separator >= 0 && (newline < 0 || separator < newline)) {
                return result.substring(0, separator) + "\n" + result.substring(separator + OLD_SEPARATOR.length());
            }
            return result;
        }
        String legacy = preferences.getString("last_message", "");
        if (!legacy.startsWith(action.label + ":")) return "";
        // Die früheste Version speicherte nur die Uhrzeit, hinter der Meldung.
        int separator = legacy.lastIndexOf(OLD_SEPARATOR);
        if (separator < 0) return legacy;
        return legacy.substring(separator + OLD_SEPARATOR.length()) + "\n" + legacy.substring(0, separator);
    }

    public String progress() {
        String running = preferences.getString("current_message", "");
        if (!running.isEmpty()) return running;
        for (FTPManager.Action action : FTPManager.Action.values()) {
            String queued = preferences.getString("waiting_" + action.name(), "");
            if (!queued.isEmpty()) return queued;
        }
        return "";
    }

    Handler handlerFor(FTPManager.Action action) {
        return new Handler(Looper.getMainLooper(), message -> {
            record(action, message.what, (String) message.obj);
            return true;
        });
    }

    private void record(FTPManager.Action action, int kind, String message) {
        SharedPreferences.Editor edit = preferences.edit();
        String waiting = "waiting_" + action.name();
        if (kind == FTPManager.REQUESTED) {
            edit.putString(waiting, action.label + " · " + message);
        } else if (kind == FTPManager.FINISHED) {
            Date now = new Date();
            String timestamp = DateFormat.getDateFormat(context).format(now) + " "
                    + DateFormat.getTimeFormat(context).format(now);
            edit.remove(waiting).putString("result_" + action.name(), timestamp + "\n" + message);
            if (action.name().equals(preferences.getString("current_action", null))) {
                edit.remove("current_action").remove("current_message");
            }
        } else {
            edit.remove(waiting).putString("current_action", action.name()).putString("current_message", message);
        }
        edit.apply();
    }
}
