package cvapps.simplestickies;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Shown when a Note widget is placed (or reconfigured): pick a note or start a new one. */
public class WidgetConfigActivity extends Activity {
    private int widgetId = AppWidgetManager.INVALID_APPWIDGET_ID;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        Prefs.applyTheme(this, base);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Bundle extras = getIntent().getExtras();
        if (extras != null) widgetId = extras.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
        setResult(RESULT_CANCELED, result());
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish();
            return;
        }
        if (NoteWidget.settlePin(this, widgetId)) {
            setResult(RESULT_OK, result());
            finish();
            return;
        }
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        setContentView(R.layout.activity_config);
        View root = findViewById(R.id.root);
        ScrollView scroll = findViewById(R.id.scroll);
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets s = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(s.left, s.top, s.right, 0);
                scroll.setPadding(0, 0, 0, s.bottom + Ui.dp(this, 16));
            }
            return ins;
        });

        final boolean lists = NoteWidget.isTodoWidget(AppWidgetManager.getInstance(this), widgetId);
        ((TextView) findViewById(R.id.pick_title)).setText(lists ? R.string.pick_title_list : R.string.pick_title);
        TextView newBtn = findViewById(R.id.new_note);
        newBtn.setText(lists ? R.string.pick_new_list : R.string.pick_new);

        NoteStore store = NoteStore.get(this);
        newBtn.setOnClickListener(v -> {
            Note n = store.create(lists ? Note.LIST : Note.NOTE);
            store.save(n);
            NoteWidget.bind(this, widgetId, n.id);
            setResult(RESULT_OK, result());
            startActivity(MainActivity.openNoteIntent(this, n.id));
            finish();
        });

        MasonryLayout grid = findViewById(R.id.grid);
        int i = 0;
        for (Note n : store.all()) {
            if (n.isBlank() || n.isList() != lists) continue;
            LinearLayout card = Ui.makeCard(this, n, null);
            card.setOnClickListener(v -> {
                NoteWidget.bind(this, widgetId, n.id);
                setResult(RESULT_OK, result());
                finish();
            });
            grid.addView(card);
            card.setAlpha(0f);
            card.setTranslationY(Ui.dp(this, 20));
            card.animate().alpha(1f).translationY(0f).setStartDelay(Math.min(i++, 10) * 30L)
                    .setDuration(340).setInterpolator(Ui.EASE).start();
        }
    }

    private Intent result() {
        return new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
    }
}
