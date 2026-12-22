package dev.pico.assistant;

import android.app.Activity;
import android.app.Dialog;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.view.View;
import android.view.Gravity;
import android.widget.TextView;
import java.util.Collections;
import java.util.List;

/** Native accessible choice control shared by Studio forms and Google settings. */
final class GeminiChoice {
    final TextView view;
    private final Activity activity;
    private final String title;
    private List<String> choices = Collections.emptyList();
    private String value = "";
    private String emptyLabel = "Choose a model";
    private Runnable changed = () -> {};

    GeminiChoice(Activity activity, String title) {
        this.activity = activity;
        this.title = title;
        view = Panels.label(activity, "", 15, Panels.TEXT, true);
        view.setGravity(Gravity.CENTER_VERTICAL);
        int inset = Panels.dp(activity, 16);
        view.setPadding(inset, Panels.dp(activity, 12), inset, Panels.dp(activity, 12));
        view.setMinimumHeight(Panels.dp(activity, 52));
        Panels.press(view, Panels.CARD, 14, title, this::open);
        render();
    }

    void options(List<String> options, String prefer) {
        choices = options;
        value = options.contains(prefer) ? prefer : "";
        render();
    }

    void onChange(Runnable action) { changed = action; }
    String value() { return value; }
    void setEmptyLabel(String label) { emptyLabel = label; render(); }

    private void render() {
        String text = value.isEmpty() ? emptyLabel : value;
        view.setText(text + (choices.size() > 1 || value.isEmpty() && !choices.isEmpty() ? "  ▾" : ""));
        view.setContentDescription(title + ", " + text);
        view.setEnabled(!choices.isEmpty() && (choices.size() > 1 || value.isEmpty()));
        view.setTextColor(value.isEmpty() ? Panels.SUB : Panels.TEXT);
    }

    private int dp(int size) { return Panels.dp(activity,size); }

    private void open() {
        if (choices.isEmpty()) return;
        Dialog picker = new Dialog(activity);
        LinearLayout sheet = Panels.box(activity, false);
        sheet.setBackground(Panels.rounded(activity, Panels.BG, 30));
        sheet.setPadding(dp(20),0,dp(20),dp(20));
        sheet.addView(Panels.handle(activity),-1,dp(20));
        sheet.addView(Panels.head(activity,title,picker::dismiss),-1,-2);
        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body = Panels.box(activity,false);
        body.setPadding(0,dp(12),0,0);
        LinearLayout group = Panels.group(body,null);
        for (String item : choices) {
            if(group.getChildCount()>0) Panels.divider(group,16);
            LinearLayout row = Panels.box(activity,true);
            row.setMinimumHeight(dp(56));
            row.setPadding(dp(16),dp(12),dp(14),dp(12));
            boolean selected = item.equals(value);
            row.setSelected(selected);
            row.addView(Panels.label(activity,item,16,selected ? Panels.ACCENT : Panels.TEXT,false),
                    new LinearLayout.LayoutParams(0,-2,1));
            View check = new Art.Icon(activity,"check",Panels.ACCENT,19);
            check.setVisibility(selected ? View.VISIBLE : View.INVISIBLE);
            row.addView(check,dp(24),dp(24));
            Panels.press(row,0,0,item,()->{
                value = item;
                render();
                picker.dismiss();
                changed.run();
            });
            group.addView(row,-1,-2);
            if(selected) scroll.post(()->scroll.scrollTo(0,Math.max(0,row.getTop()-scroll.getHeight()/2)));
        }
        scroll.addView(body);
        sheet.addView(scroll,new LinearLayout.LayoutParams(-1,-2,1));
        picker.setContentView(sheet);
        Panels.show(picker, activity, -2);
    }
}
