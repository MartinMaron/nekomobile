package de.eneko.nekomobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.content.Context;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import de.eneko.nekomobile.controllers.Dict;

public final class CredentialDialog {
    // Accessed only from the main thread. A reopened dialog observes the same download.
    private static CompletableFuture<Void> catalogUpdate;

    private CredentialDialog() {}

    public static void show(Activity activity) {
        CredentialStore current;
        String message;
        try {
            current = CredentialStore.read(activity);
            message = "Leere Zugangsdaten-Felder werden beim Speichern gelöscht.";
        } catch (IOException ex) {
            current = new CredentialStore("", "", "", "");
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
        EditText nekoToken = field(form, "NEKO-API-Token", current.nekoApiToken, true);
        addCatalogUpdate(activity, form, nekoToken);
        ScrollView scroll = new ScrollView(builder.getContext());
        scroll.addView(form);
        AlertDialog dialog = builder.setTitle("Einstellungen").setMessage(message).setView(scroll)
                .setPositiveButton("Speichern", null).setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton("Alle löschen", null).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            CredentialStore values = new CredentialStore(user.getText().toString(),
                    password.getText().toString(), token.getText().toString(), nekoToken.getText().toString());
            if (!values.nekoApiToken.isEmpty() && !values.nekoApiToken.matches("[!-~]+")) {
                nekoToken.setError("Bitte ein gültiges NEKO-API-Token eingeben.");
                return;
            }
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
                        .setMessage("Alle Zugangsdaten von diesem Gerät löschen?")
                        .setNegativeButton(android.R.string.cancel, null)
                        .setPositiveButton("Löschen", (d, which) -> persist(activity,
                                new CredentialStore("", "", "", ""), dialog, "Zugangsdaten gelöscht.")).show());
    }

    private static void addCatalogUpdate(Activity activity, LinearLayout form, EditText nekoToken) {
        Context app = activity.getApplicationContext();
        Dict dict = Dict.getInstance();
        Button update = new Button(form.getContext());
        update.setText("Zählermodelle aktualisieren");
        form.addView(update);
        TextView status = new TextView(form.getContext());
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        form.addView(status);
        status.setText(dict.catalogStatus(app));
        Runnable observe = () -> {
            update.setEnabled(false);
            status.setText("Zählermodelle werden geladen …");
            CompletableFuture<Void> running = catalogUpdate;
            running.whenComplete((unused, error) -> activity.runOnUiThread(() -> {
                if (catalogUpdate == running) catalogUpdate = null;
                if (activity.isFinishing() || activity.isDestroyed()) return;
                update.setEnabled(true);
                String info = dict.catalogStatus(app);
                if (error != null) {
                    Throwable cause = error.getCause() == null ? error : error.getCause();
                    info = "Aktualisierung fehlgeschlagen: " + cause.getLocalizedMessage() + "\n" + info;
                }
                status.setText(info);
            }));
        };
        update.setOnClickListener(v -> {
            String apiToken = CredentialStore.normalizeToken(nekoToken.getText().toString());
            if (apiToken.isEmpty() || !apiToken.matches("[!-~]+")) {
                nekoToken.setError("Für den Download ein gültiges NEKO-API-Token eingeben.");
                nekoToken.requestFocus();
                return;
            }
            if (catalogUpdate == null) {
                catalogUpdate = CompletableFuture.runAsync(() -> {
                    try {
                        dict.updateCatalog(app, apiToken);
                    } catch (IOException e) {
                        throw new CompletionException(e);
                    }
                });
            }
            observe.run();
        });
        if (catalogUpdate != null) observe.run();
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
