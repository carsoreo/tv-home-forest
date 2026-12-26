package com.gathin.tvhome;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.SoundEffectConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Home in rows, from a theme's "rows": a line with the clock and three buttons, a stage that says what has the focus beside the lava
 * lamp, and rows of tiles. The row with the focus always stands in the same place; the next one looks in from below, and those above
 * are gone. MainActivity does everything that is not to be seen.
 */
final class RowsHome extends FrameLayout implements GoOnAsk.Shown {

    interface Host {
        void openApp(AppAdapter.Entry app);

        void openAppDetails(AppAdapter.Entry app);

        void openOwn(Rows.Own own);

        void openLiveTv();

        void openCard(GoOn.Card card);

        /** Its picture, or null for now; it comes to picture() below then. */
        Bitmap picture(GoOn.Card card);

        /** The line under its name. */
        String under(GoOn.Card card);
    }

    /** All in px of a 1920x1080 screen. The text's room ends before the lamp begins. */
    private static final int MARGIN = 96, TEXT_ROOM = 880, HEAD_TOP = 44, BUTTON = 64, BUTTON_TOP = 52, BUTTON_GAP = 20;
    private static final int LAMP_W = 880, LAMP_H = 470, LAMP_TOP = 114, LAMP_MARGIN = 40;
    private static final int STAGE_BOTTOM = 540, STAGE_BAR = 8, STAGE_BAR_W = 440;
    private static final int TILE_W = 392, TILE_H = 220, GAP = 32, ROW_TOP = 660, PITCH = 330, LABEL_GAP = 24;
    private static final float TITLE = 104, SMALLEST_TITLE = 76, LINE = 36, LABEL = 30, CLOCK = 52, SMALL = 28;
    private static final int TEXT = TileView.TEXT, SOFT = 0xFFD3DAD4, DIM = 0xFFB4BFB8;
    private static final float FOCUS_SCALE = 1.04f;
    /** As on the other Home: ring, rows, name and lamp arrive together. */
    private static final int MOVE_MS = 180, LEAVE_MS = 120;
    /** So stiff that the ring crosses three tiles in MOVE_MS; a spring, as it can turn on its way. */
    private static final float RING_STIFFNESS = 3000f;
    /** So long after Home came up, what arrives late may still take the focus, unless somebody has pressed a key. */
    private static final long FRESH_MS = 1_200;
    private static final DecelerateInterpolator EASE_OUT = new DecelerateInterpolator(2f);

    /** Outlives the activity, which a TV with little memory throws away while an app is open. */
    private static RowsFocus kept;

    private final class RowView extends FrameLayout {
        final TextView label;
        final FrameLayout strip;
        final Map<String, TileView> tiles = new HashMap<>();
        float toX = Float.NaN, toY = Float.NaN;

        RowView(Context context) {
            super(context);
            setClipChildren(false);
            forceHasOverlappingRendering(false);        // fading it needs no buffer of the screen's width
            label = text(LABEL, DIM, regular);
            addView(label, new LayoutParams(px(TILE_W * 4), LayoutParams.WRAP_CONTENT, side));
            place(label, MARGIN, 0);
            strip = new FrameLayout(context);
            strip.setClipChildren(false);
            strip.forceHasOverlappingRendering(false);
            LayoutParams lp = new LayoutParams(LayoutParams.MATCH_PARENT, px(TILE_H));
            lp.topMargin = labelRoom;
            addView(strip, lp);
        }
    }

    /** How far a film is, under its name. */
    private static final class Bar extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean rtl;
        private final int color;
        private int percent;

        Bar(Context context, boolean rtl, int color) {
            super(context);
            this.rtl = rtl;
            this.color = color;
        }

        void set(int percent) {
            this.percent = percent;
            setVisibility(percent > 0 ? VISIBLE : INVISIBLE);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), done = w * percent / 100;
            paint.setColor(0x33F3F1EA);
            canvas.drawRoundRect(0, 0, w, h, h / 2, h / 2, paint);
            paint.setColor(color);
            canvas.drawRoundRect(rtl ? w - done : 0, 0, rtl ? w : done, h, h / 2, h / 2, paint);
        }
    }

    private final List<Rows.Row> plan;
    private final Host host;
    private final boolean animations, reducedMotion, rtl;
    private final float unit, textScale;
    private final int side, far, labelRoom, accent;
    private final Typeface light, regular;
    private final RowsFocus focus;

    final DriftView lamp;
    final LinearLayout clock;
    final ImageView btnInputs, btnWifi, btnSettings;
    private final TextView lineUpper, lineLower, title, line;
    private final LinearLayout head, buttons;
    private final FrameLayout stage;
    private final Bar bar;
    private final GlassView ring;
    private final SpringAnimation ringX;
    private float ringTo = Float.NaN;
    private boolean ringShown;

    private List<Rows.Filled> filled = new ArrayList<>();
    private List<RowView> rows = new ArrayList<>();
    private Map<String, AppAdapter.Entry> apps = new HashMap<>();
    private List<Rows.App> appList = new ArrayList<>();
    private List<GoOn.Card> cards = Collections.emptyList();
    private boolean liveTv;
    /** Home has only just come up, see RowsFocus.set. */
    private boolean fresh = true;
    private final Runnable notFresh = () -> fresh = false;
    private String network = "", networkLine = "";
    private View lastButton;

    RowsHome(Context context, Config cfg, Host host) {
        super(context);
        plan = cfg.rows;
        this.host = host;
        animations = cfg.animations;
        reducedMotion = cfg.reducedMotion;
        rtl = getResources().getBoolean(R.bool.rtl_app_grid);
        side = rtl ? Gravity.RIGHT : Gravity.LEFT;
        far = rtl ? Gravity.LEFT : Gravity.RIGHT;
        DisplayMetrics screen = getResources().getDisplayMetrics();
        unit = Math.min(screen.widthPixels / 1920f, screen.heightPixels / 1080f);
        textScale = getResources().getConfiguration().fontScale;
        light = getResources().getFont(R.font.forest_inter_light);
        regular = getResources().getFont(R.font.forest_inter_regular);
        accent = color(cfg.driftColors.isEmpty() ? "" : cfg.driftColors.get(cfg.driftColors.size() - 1), TEXT);
        if (kept == null) kept = new RowsFocus();
        focus = kept;
        setClipChildren(false);

        lamp = new DriftView(context, null, Lava.wide());
        lamp.setColors(cfg.driftColors);
        lamp.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        LayoutParams lp = new LayoutParams(px(LAMP_W), px(LAMP_H), Gravity.TOP | far);
        lp.topMargin = px(LAMP_TOP);
        addView(lamp, lp);
        aside(lamp, LAMP_MARGIN);

        // The clock with the date, and today's line under it.
        head = new LinearLayout(context);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setGravity(side);
        clock = new LinearLayout(context);
        TextClock time = clockText(CLOCK, TEXT, light, "h:mm", "HH:mm");
        time.setLetterSpacing(-0.02f);
        String dated = getResources().getString(R.string.date_format_home);
        TextClock date = clockText(SMALL, DIM, regular, dated, dated);
        LinearLayout.LayoutParams between = new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        between.leftMargin = rtl ? 0 : px(28);
        between.rightMargin = rtl ? px(28) : 0;
        if (rtl) clock.addView(date, between);
        clock.addView(time);
        if (!rtl) clock.addView(date, between);
        head.addView(clock, new LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        lineUpper = text(SMALL, TEXT, regular);
        lineLower = text(SMALL, DIM, regular);
        lineLower.setSingleLine(false);
        lineLower.setMaxLines(2);       // two only with the TV's larger text
        head.addView(lineUpper, under(20));
        head.addView(lineLower, under(6));
        addView(head, new LayoutParams(px(TEXT_ROOM), LayoutParams.WRAP_CONTENT, Gravity.TOP | side));
        place(head, MARGIN, HEAD_TOP);

        buttons = new LinearLayout(context);
        buttons.setClipChildren(false);
        buttons.setClipToPadding(false);
        btnInputs = button(R.drawable.ic_row_input, R.string.inputs);
        btnWifi = button(R.drawable.ic_row_wifi, R.string.wifi);
        btnSettings = button(R.drawable.ic_row_settings, R.string.settings);
        for (int i = 0; i < 3; i++) {
            View one = new View[]{btnInputs, btnWifi, btnSettings}[rtl ? 2 - i : i];
            LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(px(BUTTON), px(BUTTON));
            at.leftMargin = rtl ? 0 : px(BUTTON_GAP);
            at.rightMargin = rtl ? px(BUTTON_GAP) : 0;
            buttons.addView(one, at);
        }
        addView(buttons, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.TOP | far));
        aside(buttons, MARGIN);
        ((LayoutParams) buttons.getLayoutParams()).topMargin = px(BUTTON_TOP);
        lastButton = btnInputs;

        // What has the focus. It stands on its last line, so that a long name grows upwards and nothing else moves.
        stage = new FrameLayout(context);
        stage.setClipChildren(false);
        stage.forceHasOverlappingRendering(false);
        title = text(TITLE, TEXT, light);
        title.setLetterSpacing(-0.03f);
        line = text(LINE, SOFT, regular);
        bar = new Bar(context, rtl, accent);
        bar.setVisibility(INVISIBLE);
        int lineHeight = Math.round(LINE * 1.25f * textScale);
        stage.addView(bar, standing(STAGE_BAR_W, STAGE_BAR, 0));
        stage.addView(line, standing(TEXT_ROOM, lineHeight, STAGE_BAR + 26));
        stage.addView(title, standing(TEXT_ROOM, 0, STAGE_BAR + 26 + lineHeight + 8));
        addView(stage, new LayoutParams(px(TEXT_ROOM), px(STAGE_BOTTOM), Gravity.TOP | side));
        place(stage, MARGIN, 0);

        head.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b != ob) post(() -> fitTitle(title.getText().toString()));
        });

        labelRoom = px(Math.round(LABEL * 1.25f * textScale) + LABEL_GAP);

        ring = new GlassView(context, null);
        ring.setAlpha(0f);
        ring.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        ring.setRadius(26 * unit * FOCUS_SCALE);
        int around = Math.round(6 * screen.density);          // GlassView draws that far inside its edge
        int w = Math.round(px(TILE_W) * FOCUS_SCALE) + 2 * around, h = Math.round(px(TILE_H) * FOCUS_SCALE) + 2 * around;
        addView(ring, new LayoutParams(w, h, Gravity.TOP | Gravity.LEFT));
        ring.setTranslationY(px(ROW_TOP) + (px(TILE_H) - h) / 2f);
        ringX = new SpringAnimation(ring, DynamicAnimation.TRANSLATION_X);
        ringX.setSpring(new SpringForce().setStiffness(RING_STIFFNESS).setDampingRatio(1f));
    }

    // ---- building blocks -------------------------------------------------------------------------

    private int px(float design) {
        return Math.round(design * unit);
    }

    private TextView text(float size, int color, Typeface font) {
        return styled(new TextView(getContext()), size, color, font);
    }

    private <T extends TextView> T styled(T view, float size, int color, Typeface font) {
        view.setTypeface(font);
        view.setTextColor(color);
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * unit * textScale);
        view.setIncludeFontPadding(false);
        view.setSingleLine(true);
        view.setEllipsize(TextUtils.TruncateAt.END);
        view.setGravity(side);
        return view;
    }

    private TextClock clockText(float size, int color, Typeface font, String twelve, String full) {
        TextClock view = styled(new TextClock(getContext()), size, color, font);
        view.setFormat12Hour(twelve);
        view.setFormat24Hour(full);
        return view;
    }

    private ImageView button(int icon, int name) {
        ImageView view = new ImageView(getContext());
        view.setImageResource(icon);
        view.setBackgroundResource(R.drawable.pill_bg);
        int pad = px(16);
        view.setPadding(pad, pad, pad, pad);
        view.setFocusable(true);
        view.setClickable(true);
        view.setContentDescription(getResources().getString(name));
        view.setOnFocusChangeListener((v, focused) -> {
            if (!focused) return;
            lastButton = v;
            hideRing();
            showStage(true);
        });
        view.setOnKeyListener(this::onButtonKey);
        Press.on(view, animations && !reducedMotion);
        return view;
    }

    /** From the side where reading begins. */
    private void place(View view, int margin, int top) {
        LayoutParams lp = (LayoutParams) view.getLayoutParams();
        lp.leftMargin = rtl ? 0 : px(margin);
        lp.rightMargin = rtl ? px(margin) : 0;
        lp.topMargin = px(top);
    }

    /** From the other side. */
    private void aside(View view, int margin) {
        LayoutParams lp = (LayoutParams) view.getLayoutParams();
        lp.leftMargin = rtl ? px(margin) : 0;
        lp.rightMargin = rtl ? 0 : px(margin);
    }

    private LinearLayout.LayoutParams under(int gap) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        lp.topMargin = px(gap);
        return lp;
    }

    private LayoutParams standing(int width, int height, int bottom) {
        LayoutParams lp = new LayoutParams(px(width), height == 0 ? LayoutParams.WRAP_CONTENT : px(height), Gravity.BOTTOM | side);
        lp.bottomMargin = px(bottom);
        return lp;
    }

    private static int color(String hex, int otherwise) {
        try {
            return hex.isEmpty() ? otherwise : Color.parseColor(hex) | 0xFF000000;
        } catch (IllegalArgumentException e) {
            return otherwise;
        }
    }

    private boolean moves() {
        return animations && !reducedMotion && ValueAnimator.areAnimatorsEnabled() && isAttachedToWindow();
    }

    // ---- what there is ---------------------------------------------------------------------------

    /** Whether the theme has a place for the box's cards. */
    boolean takesCards() {
        for (Rows.Row row : plan) if (row.tiles.contains(Rows.CONTINUE)) return true;
        return false;
    }

    void setApps(List<AppAdapter.Entry> entries, boolean liveTv) {
        apps = new HashMap<>();
        appList = new ArrayList<>();
        for (AppAdapter.Entry entry : entries) {
            if (entry.kind == AppAdapter.Entry.EMPTY) continue;
            String key = entry.component.flattenToShortString();
            apps.put(key, entry);
            appList.add(new Rows.App(entry.pkg, key));
        }
        this.liveTv = liveTv;
        fill(true);
    }

    void setLiveTv(boolean there) {
        if (there == liveTv) return;
        liveTv = there;
        fill(false);
    }

    @Override
    public void cards(List<GoOn.Card> now) {
        if (now.isEmpty() && cards.isEmpty()) return;
        cards = now;
        fill(false);
    }

    @Override
    public void starting(GoOn.Card card) {
        Rows.Slot slot = slot();
        if (slot != null && slot.kind == Rows.Slot.CARD && slot.card < cards.size() && cards.get(slot.card) == card) line.setText(R.string.go_on_starting);
    }

    @Override
    public void picture(GoOn.Card card) {
        fill(false);
    }

    /** Puts every tile where it belongs now. The tiles that stay keep their views, and with them the focus. apps: they have been read again. */
    private void fill(boolean apps) {
        List<String> kinds = new ArrayList<>();
        for (GoOn.Card card : cards) kinds.add(card.kind);
        boolean onTile = tileHasFocus();
        List<Rows.Filled> now = Rows.fill(plan, appList, kinds, liveTv);
        Map<Integer, RowView> known = new HashMap<>();
        for (int i = 0; i < rows.size(); i++) known.put(filled.get(i).id, rows.get(i));
        filled = now;
        focus.set(now, fresh);

        boolean move = moves();
        List<RowView> next = new ArrayList<>();
        List<View> gone = new ArrayList<>();
        for (Rows.Filled row : now) {
            RowView view = known.remove(row.id);
            if (view == null) {
                view = new RowView(getContext());
                addView(view, indexOfChild(ring), new LayoutParams(LayoutParams.MATCH_PARENT, labelRoom + px(TILE_H)));
            }
            view.label.setText(row.name);
            Map<String, TileView> before = new HashMap<>(view.tiles);
            view.tiles.clear();
            for (int i = 0; i < row.slots.size(); i++) {
                Rows.Slot slot = row.slots.get(i);
                TileView tile = before.remove(slot.key);
                boolean isNew = tile == null;
                if (isNew) tile = tile(slot.key);
                LayoutParams lp = isNew ? new LayoutParams(px(TILE_W), px(TILE_H), Gravity.TOP | side) : (LayoutParams) tile.getLayoutParams();
                int at = px(MARGIN) + i * step(), from = rtl ? lp.rightMargin : lp.leftMargin;
                if (rtl) lp.rightMargin = at;
                else lp.leftMargin = at;
                if (isNew) view.strip.addView(tile, lp);
                else if (from != at) tile.setLayoutParams(lp);
                if (isNew || apps || slot.kind == Rows.Slot.CARD) bind(tile, slot);
                view.tiles.put(slot.key, tile);
                if (!move || !Float.isFinite(view.toX)) continue;
                if (isNew) {
                    tile.setAlpha(0f);
                    tile.animate().alpha(1f).setDuration(MOVE_MS).setInterpolator(EASE_OUT).start();
                } else if (from != at) {
                    tile.setTranslationX(tile.getTranslationX() + (rtl ? at - from : from - at));
                    tile.animate().translationX(0f).setDuration(MOVE_MS).setInterpolator(EASE_OUT).start();
                }
            }
            gone.addAll(before.values());
            next.add(view);
        }
        gone.addAll(known.values());
        rows = next;
        settle(move);
        // The next tile has the focus before the old one goes, so that Android does not look for one itself.
        if (onTile) focusTile();
        else showStage(move);
        for (View view : gone) ((ViewGroup) view.getParent()).removeView(view);
        if (onTile && rows.isEmpty()) focusButtons();
    }

    private int step() {
        return px(TILE_W + GAP);
    }

    private TileView tile(String key) {
        TileView tile = new TileView(getContext(), unit, textScale, rtl, regular);
        tile.setTag(key);
        tile.setOnClickListener(v -> {
            follow(v);
            open();
        });
        tile.setOnLongClickListener(v -> {
            follow(v);
            Rows.Slot slot = slot();
            if (slot == null || slot.kind != Rows.Slot.APP) return false;
            press(v, false);     // OK is let go in another window
            focus.stay();
            host.openAppDetails(apps.get(slot.key));
            return true;
        });
        tile.setOnKeyListener(this::onTileKey);
        tile.setOnFocusChangeListener((v, focused) -> {
            grow(v, focused ? FOCUS_SCALE : 1f, focused ? 150 : LEAVE_MS);
            if (focused) follow(v);
        });
        return tile;
    }

    /** Android or a mouse has picked a tile, and not the remote through RowsFocus: go on from there, so that what opens is what is seen. */
    private void follow(View tile) {
        if (tile.getTag().equals(focus.key()) || !focus.to((String) tile.getTag())) return;
        settle(moves());
        showRing();
        showStage(moves());
    }

    private void bind(TileView tile, Rows.Slot slot) {
        switch (slot.kind) {
            case Rows.Slot.APP:
                AppAdapter.Entry app = apps.get(slot.key);
                tile.app(app.label, app.banner, app.icon);
                break;
            case Rows.Slot.OWN:
                tile.own(slot.own.name, sign(slot.own.icon), color(slot.own.color, TileView.PLAIN), accent);
                break;
            case Rows.Slot.LIVE:
                tile.own(getResources().getString(R.string.live_tv), sign("tv"), TileView.PLAIN, accent);
                break;
            default:
                GoOn.Card card = cards.get(slot.card);
                tile.card(card.name, host.picture(card), sign(card.isGame() ? "game" : "film"), card.percent, accent);
        }
    }

    private Drawable sign(String name) {
        int id = name.equals("game") ? R.drawable.ic_row_game : name.equals("film") ? R.drawable.ic_row_film
                : name.equals("tv") ? R.drawable.ic_row_tv : R.drawable.ic_row_input;
        return getContext().getDrawable(id).mutate();
    }

    // ---- where it stands -------------------------------------------------------------------------

    /** Brings rows, tiles and ring to where the focus wants them; a move under way turns from where it is. */
    private void settle(boolean move) {
        for (int i = 0; i < rows.size(); i++) {
            RowView row = rows.get(i);
            int below = i - focus.row();
            // Those above go a part of the way only and are gone before they reach the name.
            float y = px(ROW_TOP) - labelRoom + (below < 0 ? -px(PITCH) * 0.3f : below * px(PITCH));
            float x = focus.first(i) * step() * (rtl ? 1 : -1);
            row.label.setTextColor(below == 0 ? TEXT : DIM);
            if (y != row.toY) {
                boolean placed = Float.isFinite(row.toY);
                row.toY = y;
                row.animate().cancel();
                float alpha = below < 0 ? 0f : 1f;
                if (move && placed) row.animate().translationY(y).alpha(alpha).setDuration(below < 0 ? LEAVE_MS : MOVE_MS).setInterpolator(EASE_OUT).start();
                else {
                    row.setTranslationY(y);
                    row.setAlpha(alpha);
                }
            }
            if (x != row.toX) {
                boolean placed = Float.isFinite(row.toX);
                row.toX = x;
                row.strip.animate().cancel();
                if (move && placed) row.strip.animate().translationX(x).setDuration(MOVE_MS).setInterpolator(EASE_OUT).start();
                else row.strip.setTranslationX(x);
            }
        }
        if (focus.isEmpty()) return;
        int slot = focus.at(focus.row()) - focus.first(focus.row());
        float middle = px(MARGIN) + slot * step() + px(TILE_W) / 2f;
        ringTo = (rtl ? getResources().getDisplayMetrics().widthPixels - middle : middle) - ring.getLayoutParams().width / 2f;
        if (move && ringShown) ringX.animateToFinalPosition(ringTo);
        else {
            ringX.cancel();
            ring.setTranslationX(ringTo);
        }
    }

    private void grow(View tile, float scale, int ms) {
        tile.animate().scaleX(scale).scaleY(scale).setDuration(moves() ? ms : 0).setInterpolator(EASE_OUT).start();
    }

    /** The tile gives way inside its ring while OK is held down. */
    private void press(View tile, boolean down) {
        if (animations && !reducedMotion && tile.isFocused()) grow(tile, FOCUS_SCALE * (down ? Press.SCALE : 1f), down ? Press.DOWN_MS : Press.UP_MS);
    }

    private void showRing() {
        if (ringShown) return;
        ringShown = true;
        ring.animate().alpha(1f).setDuration(animations ? MOVE_MS : 0).setInterpolator(EASE_OUT).start();
    }

    private void hideRing() {
        if (!ringShown) return;
        ringShown = false;
        ring.animate().alpha(0f).setDuration(animations ? LEAVE_MS : 0).setInterpolator(EASE_OUT).start();
    }

    // ---- the stage -------------------------------------------------------------------------------

    private void showStage(boolean move) {
        View on = findFocus();
        Rows.Slot slot = slot();
        if (on == btnInputs) say(getResources().getString(R.string.inputs), "", 0, null, move);
        else if (on == btnWifi) say(network, networkLine, 0, null, move);
        else if (on == btnSettings) say(getResources().getString(R.string.settings), "", 0, null, move);
        else if (slot == null) say("", "", 0, null, move);
        else if (slot.kind == Rows.Slot.OWN) say(slot.own.name, slot.own.line, 0, null, move);
        else if (slot.kind == Rows.Slot.LIVE) say(getResources().getString(R.string.live_tv), "", 0, null, move);
        else if (slot.kind == Rows.Slot.APP) {
            AppAdapter.Entry app = apps.get(slot.key);
            // A module card has a caption after its name.
            say(app.label, app.name.length() > app.label.length() + 3 ? app.name.substring(app.label.length() + 3) : "", 0, null, move);
        } else {
            GoOn.Card card = cards.get(slot.card);
            say(card.name, host.under(card), card.percent, host.picture(card), move);
        }
    }

    private void say(String name, String under, int percent, Bitmap picture, boolean move) {
        boolean changed = !name.contentEquals(title.getText());
        if (changed) fitTitle(name);
        if (!under.contentEquals(line.getText())) line.setText(under);
        bar.set(percent);
        lamp.setPicture(picture, move);
        if (!changed) return;
        // The new name at once, so it never lags behind the ring. A quick second move goes on from where the first one is.
        stage.animate().cancel();
        if (!move) {
            stage.setAlpha(1f);
            stage.setTranslationX(0f);
            return;
        }
        if (stage.getAlpha() == 1f && stage.getTranslationX() == 0f) {
            stage.setAlpha(0.4f);
            stage.setTranslationX((rtl ? -1 : 1) * px(24));
        }
        stage.animate().alpha(1f).translationX(0f).setDuration(150).setInterpolator(EASE_OUT).start();
    }

    /** As large as it fits on one line; a name that would become small there takes two. */
    private void fitTitle(String name) {
        float most = Math.min(textScale, 1.1f), full = TITLE * unit * most, room = px(TEXT_ROOM);
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX, full);
        float wide = title.getPaint().measureText(name), size = wide <= room ? full : full * room / wide * 0.985f;
        boolean two = size < SMALLEST_TITLE * unit * most;
        if (two) {
            size = SMALLEST_TITLE * unit * most;
            // With the TV's larger text today's line may need that room: then one line, cut at its end.
            int foot = px(STAGE_BOTTOM) - ((LayoutParams) title.getLayoutParams()).bottomMargin;
            two = foot - 2.5f * size >= head.getBottom();
        }
        title.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        title.setSingleLine(!two);
        title.setMaxLines(two ? 2 : 1);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setText(name);
    }

    /** The two rows of a theme's "lines" for today, or null. */
    void setLine(String[] today) {
        lineUpper.setText(today == null ? "" : today[0]);
        lineLower.setText(today == null ? "" : today[1]);
    }

    void setNetwork(String name, String line, int icon) {
        network = name;
        networkLine = line;
        btnWifi.setImageResource(icon);
        btnWifi.setContentDescription(line.isEmpty() ? name : name + ", " + line);
        if (btnWifi.isFocused()) showStage(false);
    }

    // ---- the remote ------------------------------------------------------------------------------

    /** The slot that has the focus, or had it last while a button has it; null without any tile. */
    private Rows.Slot slot() {
        return focus.isEmpty() || filled.isEmpty() ? null : filled.get(focus.row()).slots.get(focus.at(focus.row()));
    }

    private boolean tileHasFocus() {
        return findFocus() instanceof TileView;
    }

    private void open() {
        Rows.Slot slot = slot();
        if (slot == null) return;
        focus.stay();
        if (slot.kind == Rows.Slot.APP) host.openApp(apps.get(slot.key));
        else if (slot.kind == Rows.Slot.OWN) host.openOwn(slot.own);
        else if (slot.kind == Rows.Slot.LIVE) host.openLiveTv();
        else host.openCard(cards.get(slot.card));
    }

    private boolean onTileKey(View tile, int key, KeyEvent event) {
        touched();
        if (Press.isOk(key) && event.getRepeatCount() == 0) press(tile, event.getAction() == KeyEvent.ACTION_DOWN);
        if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
        switch (key) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                boolean right = key == KeyEvent.KEYCODE_DPAD_RIGHT;
                if (focus.along(right != rtl ? 1 : -1)) moved(right ? SoundEffectConstants.NAVIGATION_RIGHT : SoundEffectConstants.NAVIGATION_LEFT);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
                if (focus.across(-1)) moved(SoundEffectConstants.NAVIGATION_UP);
                else if (focusButtons()) playSoundEffect(SoundEffectConstants.NAVIGATION_UP);
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (focus.across(1)) moved(SoundEffectConstants.NAVIGATION_DOWN);
                return true;
            default:
                return false;
        }
    }

    private void moved(int sound) {
        settle(moves());
        focusTile();
        playSoundEffect(sound);
    }

    private boolean onButtonKey(View button, int key, KeyEvent event) {
        touched();
        if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
        switch (key) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                int step = key == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1;
                View next = buttons.getChildAt(buttons.indexOfChild(button) + step);
                if (next != null && next.getVisibility() == VISIBLE && next.requestFocus()) {
                    playSoundEffect(step > 0 ? SoundEffectConstants.NAVIGATION_RIGHT : SoundEffectConstants.NAVIGATION_LEFT);
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (!focus.isEmpty()) moved(SoundEffectConstants.NAVIGATION_DOWN);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
                return true;
            default:
                return false;
        }
    }

    private boolean focusButtons() {
        return (lastButton.getVisibility() == VISIBLE ? lastButton : btnWifi).requestFocus();
    }

    /** Puts the focus on the tile that has it in RowsFocus. Everything stands where it belongs then, also when it had it already. */
    void focusTile() {
        if (focus.isEmpty() || rows.isEmpty()) {
            focusButtons();
            return;
        }
        rows.get(focus.row()).tiles.get(focus.key()).requestFocus();
        showRing();
        showStage(moves());
    }

    /** The Home button out of an app or an input: the tile that it was opened from keeps the focus, and a second press goes to the first. */
    void comeHome() {
        if (!focus.used()) goHome(false);
    }

    /** The Home button on Home, or Back: up to the first tile. */
    void goHome(boolean move) {
        focus.home();
        settle(move && moves());
        focusTile();
    }

    /** Home came to the front. */
    void start() {
        fresh = true;
        removeCallbacks(notFresh);
        postDelayed(notFresh, FRESH_MS);
    }

    private void touched() {
        removeCallbacks(notFresh);
        fresh = false;
    }
}
