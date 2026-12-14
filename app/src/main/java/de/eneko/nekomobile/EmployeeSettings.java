package de.eneko.nekomobile;

import android.content.Context;
import android.content.SharedPreferences;

public final class EmployeeSettings {
    private EmployeeSettings() {}

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("employee_settings", Context.MODE_PRIVATE);
    }

    public static String getName(Context context) {
        return preferences(context).getString("name", "martin");
    }

    static boolean isValid(String name) {
        return !name.isEmpty() && !name.equals(".") && !name.equals("..")
                && name.indexOf('/') < 0 && name.indexOf('\\') < 0
                && name.chars().noneMatch(Character::isISOControl);
    }

    static void save(Context context, String name) {
        preferences(context).edit().putString("name", name).apply();
    }
}
