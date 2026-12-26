package com.gathin.tvhome;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Connects Home with the box (GoOn): its address, a code that it shows, and the input it is on. From Launcher settings, or over adb:
 * {@code am start -n com.gathin.tvhome/.GoOnSetupActivity --es address 192.168.1.20 --es code 12345678}, where the box says itself which
 * HDMI it is on; {@code --ei hdmi 2} says it here, and {@code --es input <id>} names any input.
 */
public final class GoOnSetupActivity extends Activity {

    private static final Pattern HDMI = Pattern.compile("HDMI\\D*(\\d)");
    private static final int GOOD = 0xFF5FD39A, BAD = 0xFFFF8A8F;
    /** The choice is made: an input's id, or "" for none. Null until somebody has made one. */
    private String input;
    private EditText address, code;
    private TextView said;
    private ViewGroup inputs;
    private boolean asking;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_go_on_setup);
        address = findViewById(R.id.goOnAddress);
        code = findViewById(R.id.goOnCode);
        said = findViewById(R.id.goOnSaid);
        inputs = findViewById(R.id.goOnInputs);
        SharedPreferences known = GoOn.choices(this);
        if (state == null) address.setText(known.getString("address", "").replace("http://", ""));
        input = known.contains("pass") ? known.getString("input", "") : null;
        TvInputManager all = (TvInputManager) getSystemService(TV_INPUT_SERVICE);
        if (all != null) {
            for (TvInputInfo info : all.getTvInputList()) {
                if (info.isPassthroughInput() && info.getParentId() == null && !info.isHidden(this)) addInput(info.getId(), String.valueOf(info.loadLabel(this)));
            }
        }
        addInput("", getString(R.string.go_on_no_input));
        choose(input);
        findViewById(R.id.goOnShowCode).setOnClickListener(v -> showCode());
        findViewById(R.id.goOnConnect).setOnClickListener(v -> connect());
        View off = findViewById(R.id.goOnTurnOff);
        off.setVisibility(known.contains("pass") ? View.VISIBLE : View.GONE);
        off.setOnClickListener(v -> {
            known.edit().clear().apply();
            finish();
        });
        address.requestFocus();         // not the scrolling page around it
        if (state == null) take(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        take(intent);
    }

    private void take(Intent intent) {
        if (!intent.hasExtra("address")) return;
        address.setText(intent.getStringExtra("address"));
        code.setText(intent.getStringExtra("code"));
        input = intent.getStringExtra("input");
        if (input == null && intent.hasExtra("hdmi")) input = hdmi(intent.getIntExtra("hdmi", 0));
        TvInputManager all = (TvInputManager) getSystemService(TV_INPUT_SERVICE);
        if (input != null && !input.isEmpty() && (all == null || all.getTvInputInfo(input) == null)) input = null;     // there is none of that name
        connect();
    }

    // ---- the input -------------------------------------------------------------------------------

    private void addInput(String id, String label) {
        TextView choice = (TextView) getLayoutInflater().inflate(R.layout.item_go_on_input, inputs, false);
        choice.setText(label);
        choice.setTag(id);
        choice.setOnClickListener(v -> choose(id));
        inputs.addView(choice);
    }

    private void choose(String id) {
        input = id;
        for (int i = 0; i < inputs.getChildCount(); i++) inputs.getChildAt(i).setSelected(inputs.getChildAt(i).getTag().equals(id));
    }

    /** The input called HDMI n here, or null. */
    private String hdmi(int n) {
        for (int i = 0; i < inputs.getChildCount(); i++) {
            TextView choice = (TextView) inputs.getChildAt(i);
            Matcher found = HDMI.matcher(choice.getText().toString().toUpperCase(Locale.ROOT));
            if (found.find() && Integer.parseInt(found.group(1)) == n) return (String) choice.getTag();
        }
        return null;
    }

    // ---- the box ---------------------------------------------------------------------------------

    private void showCode() {
        String where = where();
        if (where == null) return;
        ask(() -> {
            GoOn.Answer answer = new GoOn(where, "").showCode();
            tell(answer.status == 200 ? getString(R.string.go_on_code_shown) : answer.error.isEmpty() ? getString(R.string.go_on_silent) : answer.error, answer.status == 200);
        });
    }

    private void connect() {
        String where = where(), typed = code.getText().toString().replaceAll("\\D", "");
        if (where == null) return;
        SharedPreferences known = GoOn.choices(this);
        String old = where.equals(known.getString("address", "")) ? GoOn.pass(known) : "";
        String chosen = input;
        ask(() -> {
            String[] why = {null};
            String pass = new GoOn(where, "").pass(typed, old, why);
            GoOn box = pass == null ? null : new GoOn(where, pass);
            int status = box == null ? 0 : box.last().status;
            if (box != null && status == 200) {
                String on = chosen != null ? chosen : hdmi(box.hdmi());
                known.edit().putString("address", where).putString("pass", pass).putString("input", on == null ? "" : on).apply();
                runOnUiThread(() -> choose(on));
                tell(getString(on == null ? R.string.go_on_choose_input : R.string.go_on_connected), on != null);
            } else if (status == 401 || why[0] != null && !why[0].isEmpty()) {
                tell(why[0] != null ? why[0] : getString(R.string.go_on_code));
            } else {
                tell(getString(status == 404 ? R.string.go_on_old : R.string.go_on_silent));
            }
        });
    }

    private String where() {
        String clean = GoOn.clean(address.getText().toString());
        if (clean == null) tell(getString(R.string.go_on_wrong_address));
        return clean;
    }

    /** One question at a time, beside the screen. */
    private void ask(Runnable question) {
        if (asking) return;
        asking = true;
        tell("\u2026", true);
        new Thread(() -> {
            question.run();
            runOnUiThread(() -> asking = false);
        }, "go-on-setup").start();
    }

    private void tell(String text) {
        tell(text, false);
    }

    private void tell(String text, boolean good) {
        runOnUiThread(() -> {
            said.setTextColor(good ? GOOD : BAD);
            said.setText(text);
        });
    }
}
