package dev.pico.fixture;

import android.app.Activity;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class MainActivity extends Activity {
    private LinearLayout page;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH.equals(getIntent().getAction())
                && "Fixture artist".equals(getIntent().getStringExtra(android.app.SearchManager.QUERY))){
            android.util.Log.i("PicoFixture","Received synthetic playback request");
            results();
        }
        else if ("Copper Comet".equals(getIntent().getStringExtra(android.app.SearchManager.QUERY)))playable(false);
        else if ("Twin Comets".equals(getIntent().getStringExtra(android.app.SearchManager.QUERY)))playable(true);
        else if ("Silver Sky by Glass Moon".equals(getIntent().getStringExtra(android.app.SearchManager.QUERY))){
            screen("Songs");
            button(page,"Silver Sky · Remix · Song · Glass Moon",v->screen("Wrong mix"));
            button(page,"Silver Sky · Song · Other artist",v->screen("Wrong artist"));
            LinearLayout row=new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            for(String value:new String[]{"Silver Sky","Song · Glass Moon"}){
                TextView label=new TextView(this);label.setText(value);row.addView(label);
            }
            row.setOnClickListener(v->{screen("Now playing");button(page,"Pause Silver Sky by Glass Moon",w->screen("Paused incorrectly"));});
            page.addView(row);
        }
        else if ("Blue Sky".equals(getIntent().getStringExtra(android.app.SearchManager.QUERY))){
            screen("Search results");
            button(page,"Blue Sky",v->{
                screen("Search results");
                button(page,"Blue Sky",w->screen("Retried selection"));
                button(page,"Pause",w->screen("Wrong pause"));
            });
        }
        else home();
    }
    private void playable(boolean duplicate){
        String title=duplicate?"Twin Comets":"Copper Comet";
        screen("Songs");
        button(page,"Copper Clouds",v->screen("Wrong track"));
        button(page,"More options for "+title,v->screen("Wrong control"));
        button(page,title,v->{
            screen(title);
            button(page,"Play",play->{
                screen(title);
                button(page,"Pause",pause->screen("Tapped twice"));
            });
        });
        if(duplicate)button(page,title,v->screen("Ambiguous track tapped"));
    }

    private void screen(String heading) {
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(24, 24, 24, 24);
        TextView title = new TextView(this);
        title.setText(heading);
        title.setTextSize(24);
        page.addView(title);
        setContentView(page);
    }

    private Button button(LinearLayout parent, String label, View.OnClickListener action) {
        Button b = new Button(this);
        b.setText(label);
        b.setOnClickListener(action);
        parent.addView(b);
        return b;
    }

    private void home() {
        screen("Media browser");
        button(page, "Search", v -> search());
        button(page, "Sensitive screen", v -> sensitive());
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setId(R.id.conversation_list_view_host);
        page.addView(list);
        button(list, "Archived", v -> screen("Wrong row"));
        button(list, "Synthetic first chat", v -> {
            screen("Conversation");
            EditText field = new EditText(this);
            field.setId(R.id.entry);
            field.setHint("Synthetic private message");
            page.addView(field);
        }).setId(R.id.contact_row_container);
        // Only the first chat has an entry field. A tap on this row must fail verification.
        button(list, "Synthetic second chat", v -> screen("Other screen")).setId(R.id.contact_row_container);
    }

    private void search() {
        screen("Search music");
        EditText query = new EditText(this);
        query.setId(R.id.search_box);
        query.setSingleLine(true);
        query.setHint("Search tracks");
        page.addView(query);
        button(page, "Results", v -> results());
    }

    private void results() {
        screen("Search results");
        ScrollView scroll = new ScrollView(this);
        LinearLayout tracks = new LinearLayout(this);
        tracks.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(tracks);
        page.addView(scroll);
        for (int i = 1; i <= 12; i++) {
            TextView track = new TextView(this);
            track.setText("Track " + i);
            track.setTextSize(20);
            track.setMinHeight((int) (90 * getResources().getDisplayMetrics().density));
            tracks.addView(track);
        }
        TextView status = new TextView(this);
        status.setText("Not playing");
        button(tracks, "Play track", v -> status.setText("Playing track"));
        tracks.addView(status);
    }

    private void sensitive() {
        screen("Sensitive screen");
        EditText password = new EditText(this);
        password.setHint("Password");
        password.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        page.addView(password);
    }
}
