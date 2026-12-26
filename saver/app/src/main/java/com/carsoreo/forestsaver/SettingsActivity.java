package com.carsoreo.forestsaver;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

/**
 * The address of the server, reached from the TV's screensaver settings. Over adb without the screen:
 * {@code am start -n com.carsoreo.forestsaver/.SettingsActivity --es address http://192.168.1.20:8095}
 */
public final class SettingsActivity extends Activity {

    private static final String FILE = "settings";
    private static final String ADDRESS = "address";

    private EditText field;
    private TextView wrong;

    /** Empty until one is typed: then there is the clock, and what is in the cache. */
    static String address(Context context) {
        return choices(context).getString(ADDRESS, "");
    }

    private static SharedPreferences choices(Context context) {
        return context.getSharedPreferences(FILE, MODE_PRIVATE);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_settings);
        field = findViewById(R.id.address);
        wrong = findViewById(R.id.wrong);
        field.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_DONE && event == null) return false;
            save();
            return true;
        });
        if (state == null) {
            field.setText(address(this));
            take(getIntent());
        }
        field.setSelection(field.length());
    }

    /** From adb, while this screen is open on the TV. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        take(intent);
    }

    private void take(Intent intent) {
        String given = intent.getStringExtra(ADDRESS);
        if (given == null) return;
        field.setText(given);
        save();
    }

    private void save() {
        String typed = field.getText().toString().trim();
        String address = typed.isEmpty() ? "" : Address.clean(typed);     // empty: no server any more
        if (address == null) {
            wrong.setText(R.string.address_wrong);
        } else if (Address.isPlainHttp(address) && !Address.isAtHome(address)) {
            wrong.setText(R.string.address_no_http);
        } else {
            choices(this).edit().putString(ADDRESS, address).apply();
            finish();
        }
    }
}
