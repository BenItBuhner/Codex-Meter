package dev.bennett.codexmeter;

import android.content.Context;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;

/**
 * A release's notes, closed until asked for: a "What's new" line with the number of changes that
 * opens the list when tapped. Used by the update page and release history in the designs drawn
 * with Android views.
 */
public final class ReleaseNotesUi {
    private ReleaseNotesUi() {
    }

    /** The disclosure for {@code markdown}, or null when no change applies to this platform. */
    public static LinearLayout disclosure(Context context, String markdown, boolean dark) {
        List<ReleaseNotes.Group> groups = ReleaseNotes.parse(markdown, ReleaseNotes.PLATFORM);
        if (groups.isEmpty()) {
            return null;
        }
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setMinimumHeight(Ui.dp(context, 48));
        TextView title = Ui.text(context, "What’s new", 15, Ui.mainText(dark));
        title.setTypeface(Ui.mediumTypeface(context));
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        String count = ReleaseNotes.countLabel(groups);
        TextView state = Ui.text(context, count, 14, Ui.secondaryText(dark));
        header.addView(state);
        TextView body = Ui.text(context, "", 14, Ui.mainText(dark));
        body.setText(styled(groups));
        body.setLineSpacing(Ui.dp(context, 3), 1f);
        body.setVisibility(android.view.View.GONE);
        header.setOnClickListener(view -> {
            boolean open = body.getVisibility() != android.view.View.VISIBLE;
            body.setVisibility(open ? android.view.View.VISIBLE : android.view.View.GONE);
            state.setText(open ? "Hide" : count);
            header.setContentDescription("What’s new, " + (open ? "shown" : count));
        });
        header.setContentDescription("What’s new, " + count);
        box.addView(header, new LinearLayout.LayoutParams(-1, -2));
        box.addView(body, new LinearLayout.LayoutParams(-1, -2));
        return box;
    }

    private static CharSequence styled(List<ReleaseNotes.Group> groups) {
        SpannableStringBuilder text = new SpannableStringBuilder();
        for (ReleaseNotes.Group group : groups) {
            if (text.length() > 0) {
                text.append("\n\n");
            }
            if (!group.heading.isEmpty()) {
                int start = text.length();
                text.append(group.heading);
                text.setSpan(new StyleSpan(Typeface.BOLD), start, text.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                text.append("\n");
            }
            for (int i = 0; i < group.items.size(); i++) {
                text.append(i == 0 ? "" : "\n").append("•  ").append(group.items.get(i).line());
            }
        }
        return text;
    }
}
