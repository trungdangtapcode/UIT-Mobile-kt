package vn.edu.uit.se114.applinksdemo;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public final class MainActivity extends Activity {
    private static final int INK = 0xff101d39;
    private static final int BLUE = 0xff1849b8;
    private static final int PAPER = 0xfff5f8ff;
    private static final int WHITE = 0xffffffff;
    private static final String LAST_CALLBACK = "lastCallback";
    private static final String LAST_ROUTE = "lastRoute";
    private static final String LAST_DATA = "lastData";

    private String lastCallback;
    private LinkRouter.Route lastRoute;
    private String lastData;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null && state.containsKey(LAST_ROUTE)) {
            lastCallback = state.getString(LAST_CALLBACK);
            lastRoute = LinkRouter.Route.valueOf(state.getString(LAST_ROUTE));
            lastData = state.getString(LAST_DATA);
            render();
            return;
        }
        handleIntent(getIntent(), "onCreate");
    }

    @Override
    public void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent, "onNewIntent");
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString(LAST_CALLBACK, lastCallback);
        state.putString(LAST_ROUTE, lastRoute.name());
        state.putString(LAST_DATA, lastData);
    }

    private void handleIntent(Intent intent, String callback) {
        lastCallback = callback;
        String data = intent.getDataString();
        lastRoute = LinkRouter.resolve(intent.getAction(), data, DemoConfig.APP_LINK_HOST);
        lastData = data != null && data.length() <= LinkRouter.MAX_URI_LENGTH ? data : null;
        render();
    }

    private void openLink(String uri) {
        Intent request = new Intent(Intent.ACTION_VIEW, Uri.parse(uri));
        request.addCategory(Intent.CATEGORY_BROWSABLE);
        try {
            startActivity(request);
        } catch (ActivityNotFoundException missingHandler) {
            Toast.makeText(this, R.string.no_handler, Toast.LENGTH_SHORT).show();
        }
    }

    private void render() {
        getWindow().setStatusBarColor(INK);
        getWindow().setNavigationBarColor(INK);

        ScrollView page = new ScrollView(this);
        page.setFillViewport(true);
        page.setBackgroundColor(PAPER);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(24), dp(24), dp(24), dp(24));
        page.addView(content, new ScrollView.LayoutParams(-1, -2));

        appendLabel(content, R.string.course_label, 14, true, BLUE, 0);
        int title = R.string.home_title;
        int description = R.string.home_description;
        if (lastRoute == LinkRouter.Route.EVENT) {
            title = R.string.event_title;
            description = R.string.event_description;
        } else if (lastRoute == LinkRouter.Route.REJECTED) {
            title = R.string.rejected_title;
            description = R.string.rejected_description;
        }
        appendLabel(content, title, 28, true, INK, 10);
        appendLabel(content, description, 17, false, INK, 10);
        appendLabel(content, getString(R.string.callback_label, lastCallback), 14, true, BLUE, 20);

        if (lastRoute == LinkRouter.Route.HOME) {
            appendButton(content, R.string.open_event, () -> openLink(LinkRouter.EVENT_LINK), 20);
            appendButton(content, R.string.open_unknown, () -> openLink(LinkRouter.UNKNOWN_LINK), 8);
            if (!DemoConfig.APP_LINK_HOST.isEmpty()) {
                appendButton(content, R.string.open_https,
                        () -> openLink("https://" + DemoConfig.APP_LINK_HOST + "/events/114"), 8);
            }
            appendLabel(content, R.string.implicit_note, 14, false, INK, 12);
        } else {
            if (lastData != null) {
                TextView routeLabel = new TextView(this);
                routeLabel.setText(getString(R.string.route_label, lastData));
                routeLabel.setTextColor(INK);
                routeLabel.setTextSize(14);
                routeLabel.setPadding(dp(12), dp(12), dp(12), dp(12));
                GradientDrawable card = new GradientDrawable();
                card.setColor(WHITE);
                card.setCornerRadius(dp(6));
                routeLabel.setBackground(card);
                appendView(content, routeLabel, 16);
            }
            appendButton(content, R.string.show_home, () -> {
                lastRoute = LinkRouter.Route.HOME;
                render();
            }, 16);
        }
        setContentView(page);
    }

    private void appendLabel(
            LinearLayout container, int textId, int size, boolean bold, int color, int topDp) {
        appendLabel(container, getString(textId), size, bold, color, topDp);
    }

    private void appendLabel(
            LinearLayout container, String value, int size, boolean bold, int color, int topDp) {
        TextView label = new TextView(this);
        label.setText(value);
        label.setTextSize(size);
        label.setTextColor(color);
        if (bold) {
            label.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        }
        appendView(container, label, topDp);
    }

    private void appendButton(LinearLayout container, int textId, Runnable action, int topDp) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(textId);
        button.setTextColor(WHITE);
        button.setBackgroundTintList(ColorStateList.valueOf(BLUE));
        button.setMinHeight(dp(52));
        button.setOnClickListener(view -> action.run());
        appendView(container, button, topDp);
    }

    private void appendView(LinearLayout container, View view, int topDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(topDp);
        container.addView(view, params);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
