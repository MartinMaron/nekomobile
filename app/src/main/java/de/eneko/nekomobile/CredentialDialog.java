package de.eneko.nekomobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;

public final class CredentialDialog {
    private CredentialDialog() {}

    public static void show(Activity activity) {
        CredentialStore current;
        String message;
        try {
            current = CredentialStore.read(activity);
            message = "Leere FTP- und Sontex-Felder werden beim Speichern gelöscht.";
        } catch (IOException ex) {
            current = new CredentialStore("", "", "");
            message = ex.getMessage();
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(activity, R.style.FtpTestDialog);
        LinearLayout form = new LinearLayout(builder.getContext());
        form.setOrientation(LinearLayout.VERTICAL);
        int padding = (int) (20 * activity.getResources().getDisplayMetrics().density);
        form.setPadding(padding, padding, padding, padding);
        form.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        String previousEmployee = EmployeeSettings.getName(activity);
        EditText employee = field(form, "Mitarbeiter (FTP-Ordner)", previousEmployee, false);
        EditText user = field(form, "FTP-Benutzer", current.user, false);
        EditText password = field(form, "FTP-Passwort", current.password, true);
        EditText token = field(form, "Sontex-Token", current.token, true);
        ScrollView scroll = new ScrollView(builder.getContext());
        scroll.addView(form);
        AlertDialog dialog = builder.setTitle("Zugangsdaten").setMessage(message).setView(scroll)
                .setPositiveButton("Speichern", null).setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton("Alle löschen", null).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            CredentialStore values = new CredentialStore(user.getText().toString(),
                    password.getText().toString(), token.getText().toString());
            if (!values.token.isEmpty() && !values.token.matches("[!-~]+")) {
                token.setError("Der Token darf keine Leerzeichen oder Sonderzeichen außerhalb von ASCII enthalten.");
                return;
            }
            String name = employee.getText().toString().trim();
            if (!EmployeeSettings.isValid(name)) {
                employee.setError("Bitte einen Mitarbeiternamen als einzelnen Ordnernamen eingeben.");
                return;
            }
            if (persist(activity, values, dialog, "Einstellungen gespeichert.") && !previousEmployee.equals(name)) {
                EmployeeSettings.save(activity, name);
                activity.recreate();
            }
        });
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v ->
                new AlertDialog.Builder(activity, R.style.FtpTestDialog)
                        .setMessage("Alle drei Zugangsdaten von diesem Gerät löschen?")
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton("Löschen", (d, which) -> persist(activity,
                                new CredentialStore("", "", ""), dialog, "Zugangsdaten gelöscht.")).show());
    }

    private static EditText field(LinearLayout form, String title, String value, boolean secret) {
        TextView label = new TextView(form.getContext());
        label.setText(title);
        form.addView(label);
        EditText field = new EditText(form.getContext());
        field.setId(View.generateViewId());
        label.setLabelFor(field.getId());
        field.setSingleLine(true);
        field.setSaveEnabled(false);
        field.setInputType(InputType.TYPE_CLASS_TEXT | (secret ? InputType.TYPE_TEXT_VARIATION_PASSWORD
                : InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));
        field.setText(value);
        form.addView(field);
        return field;
    }

    private static boolean persist(Activity activity, CredentialStore values, AlertDialog dialog, String message) {
        try {
            values.save(activity);
            dialog.dismiss();
            Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
            return true;
        } catch (IOException ex) {
            Toast.makeText(activity, ex.getMessage(), Toast.LENGTH_LONG).show();
            return false;
        }
    }
}
