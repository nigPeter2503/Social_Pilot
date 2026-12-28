package com.socialpilot.app.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.socialpilot.app.R;
import com.socialpilot.app.databinding.ItemLinkRowBinding;
import java.util.List;
import java.util.function.IntConsumer;

/** Shared components for rows and cards that a screen has to build in code. Colors and type come from resources. */
public final class UiKit {
    public enum Tone {
        INFO(R.color.sp_inset_surface, R.color.sp_accent),
        OK(R.color.sp_success_surface, R.color.sp_success),
        WARN(R.color.sp_warning_surface, R.color.sp_warning),
        PLAIN(R.color.sp_inset_surface, R.color.sp_muted);

        final int surface;
        final int ink;

        Tone(int surface, int ink) {
            this.surface = surface;
            this.ink = ink;
        }
    }

    private UiKit() { }

    public static int dp(Context context, int value) {
        return PrototypeChrome.dp(context, value);
    }

    /** Spacing that skips hidden children, so a card never shows a double gap. */
    public static <T extends LinearLayout> T gap(T layout, int size) {
        int drawable = switch (size) {
            case 4 -> R.drawable.sp_gap_4;
            case 8 -> R.drawable.sp_gap_8;
            case 12 -> R.drawable.sp_gap_12;
            case 16 -> R.drawable.sp_gap_16;
            default -> R.drawable.sp_gap_20;
        };
        layout.setDividerDrawable(ContextCompat.getDrawable(layout.getContext(), drawable));
        layout.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
        return layout;
    }

    public static LinearLayout column(ViewGroup parent, int gap) {
        LinearLayout column = new LinearLayout(parent.getContext());
        column.setOrientation(LinearLayout.VERTICAL);
        parent.addView(column, matchWidth());
        return gap(column, gap);
    }

    public static LinearLayout row(ViewGroup parent, int gap) {
        LinearLayout row = new LinearLayout(parent.getContext());
        row.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(row, matchWidth());
        return gap(row, gap);
    }

    public static LinearLayout card(ViewGroup parent) {
        LinearLayout card = column(parent, 12);
        card.setBackgroundResource(R.drawable.sp_card);
        int inset = parent.getResources().getDimensionPixelSize(R.dimen.sp_page_gutter);
        card.setPadding(inset, inset, inset, inset);
        card.setClipToPadding(false);
        return card;
    }

    public static TextView text(ViewGroup parent, int appearance, CharSequence value) {
        TextView text = new TextView(parent.getContext());
        text.setTextAppearance(appearance);
        text.setText(value);
        ViewCompat.setAccessibilityHeading(text, appearance == R.style.TextAppearance_SocialPilot_Section
                || appearance == R.style.TextAppearance_SocialPilot_Headline);
        parent.addView(text, matchWidth());
        return text;
    }

    /** Takes the width a horizontal row has left over. */
    public static <T extends View> T grow(T view) {
        view.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        return view;
    }

    /** Sits at the end of a row. At large text it moves under the row's text, so names never break mid-word. */
    public static TextView badge(LinearLayout row) {
        TextView badge = new TextView(row.getContext());
        LinearLayout.LayoutParams params = wrap();
        View text = row.getChildAt(row.getChildCount() - 1);
        if (!PrototypeChrome.largeText(row)) {
            row.addView(badge, params);
            return badge;
        }
        LinearLayout labels;
        if (text instanceof LinearLayout column && column.getOrientation() == LinearLayout.VERTICAL) {
            labels = column;
        } else {
            labels = new LinearLayout(row.getContext());
            labels.setOrientation(LinearLayout.VERTICAL);
            row.removeView(text);
            row.addView(grow(labels));
            labels.addView(text, matchWidth());
        }
        params.topMargin = dp(row.getContext(), 4);
        labels.addView(badge, params);
        return badge;
    }

    public static void setBadge(TextView badge, Tone tone, int icon, CharSequence label) {
        Context context = badge.getContext();
        badge.setTextAppearance(R.style.TextAppearance_SocialPilot_Label);
        badge.setTextSize(13);
        badge.setBackgroundResource(R.drawable.sp_badge);
        badge.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(context, tone.surface)));
        badge.setPadding(dp(context, 8), dp(context, 4), dp(context, 8), dp(context, 4));
        badge.setTextColor(ContextCompat.getColor(context, tone.ink));
        if (!label.toString().contentEquals(badge.getText())) badge.setText(label);
        PrototypeChrome.setStatusMark(badge, icon);
    }

    public static TextView message(ViewGroup parent, Tone tone, CharSequence value) {
        TextView message = new TextView(parent.getContext());
        parent.addView(message, matchWidth());
        setMessage(message, tone, value);
        return message;
    }

    public static void setMessage(TextView message, Tone tone, CharSequence value) {
        Context context = message.getContext();
        message.setTextAppearance(R.style.TextAppearance_SocialPilot_Body);
        message.setTextSize(13);
        message.setLineSpacing(dp(context, 2), 1);
        message.setGravity(Gravity.TOP);
        message.setBackground(PrototypeChrome.rounded(context, tone.surface, 0, 10));
        int inset = dp(context, 12);
        message.setPadding(inset, inset, inset, inset);
        int ink = ContextCompat.getColor(context, tone.ink);
        message.setTextColor(tone == Tone.WARN ? ink : ContextCompat.getColor(context, R.color.sp_ink));
        Drawable mark = ContextCompat.getDrawable(context, tone == Tone.WARN ? R.drawable.sp_warn : R.drawable.sp_info);
        if (mark != null) {
            mark = mark.mutate();
            mark.setTint(ink);
            int size = dp(context, 18);
            mark.setBounds(0, 0, size, size);
        }
        message.setCompoundDrawablePadding(dp(context, 10));
        message.setCompoundDrawablesRelative(mark, null, null, null);
        if (!value.toString().contentEquals(message.getText())) message.setText(value);
    }

    public static MaterialButton primary(ViewGroup parent, CharSequence label, int icon, View.OnClickListener action) {
        MaterialButton button = new MaterialButton(parent.getContext());
        return place(parent, button, label, icon, action);
    }

    public static MaterialButton outline(ViewGroup parent, CharSequence label, int icon, View.OnClickListener action) {
        return place(parent, inflate(parent, R.layout.item_workspace_outline_action), label, icon, action);
    }

    public static MaterialButton textButton(ViewGroup parent, CharSequence label, int icon, View.OnClickListener action) {
        MaterialButton button = place(parent, inflate(parent, R.layout.item_workspace_text_action), label, icon, action);
        button.setGravity(Gravity.CENTER);
        return button;
    }

    private static MaterialButton inflate(ViewGroup parent, int layout) {
        return (MaterialButton) LayoutInflater.from(parent.getContext()).inflate(layout, parent, false);
    }

    private static MaterialButton place(ViewGroup parent, MaterialButton button, CharSequence label, int icon,
            View.OnClickListener action) {
        button.setText(label);
        if (icon != 0) {
            button.setIconResource(icon);
            button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
            button.setIconSize(dp(parent.getContext(), 18));
        }
        button.setOnClickListener(action);
        parent.addView(button, wrap());
        return button;
    }

    public static <T extends View> T fullWidth(T view) {
        view.getLayoutParams().width = LinearLayout.LayoutParams.MATCH_PARENT;
        return view;
    }

    /** A channel's tile, name and account, with room for a badge at the end of the row. */
    public static LinearLayout identity(ViewGroup parent, boolean instagram, CharSequence name, CharSequence account) {
        LinearLayout row = row(parent, 12);
        row.addView(PrototypeChrome.channelTile(parent.getContext(), instagram, 36));
        LinearLayout labels = grow(column(row, 4));
        gap(labels, 4).setShowDividers(LinearLayout.SHOW_DIVIDER_NONE);
        text(labels, R.style.TextAppearance_SocialPilot_Section, name);
        TextView line = text(labels, R.style.TextAppearance_SocialPilot_Support, account == null ? "" : account);
        line.setVisibility(account == null ? View.GONE : View.VISIBLE);
        return row;
    }

    public static ImageView channelTile(Context context, boolean instagram, int size) {
        return PrototypeChrome.channelTile(context, instagram, size);
    }

    public static ItemLinkRowBinding linkRow(ViewGroup parent, int icon, CharSequence title, CharSequence subtitle,
            View.OnClickListener action) {
        ItemLinkRowBinding row = ItemLinkRowBinding.inflate(LayoutInflater.from(parent.getContext()), parent, true);
        bindRow(row, icon, title, subtitle, action);
        return row;
    }

    public static void bindRow(ItemLinkRowBinding row, int icon, CharSequence title, CharSequence subtitle,
            View.OnClickListener action) {
        row.rowIcon.setImageResource(icon);
        row.rowTitle.setText(title);
        row.rowSubtitle.setText(subtitle);
        row.rowSubtitle.setVisibility(subtitle == null || subtitle.length() == 0 ? View.GONE : View.VISIBLE);
        row.rowNext.setVisibility(action == null ? View.GONE : View.VISIBLE);
        row.getRoot().setOnClickListener(action);
        row.getRoot().setClickable(action != null);
        row.getRoot().setFocusable(action != null);
        ViewCompat.setScreenReaderFocusable(row.getRoot(), true);
    }

    public static void setChannelIcon(ItemLinkRowBinding row, boolean instagram) {
        setTile(row.rowIcon, instagram);
    }

    public static void setTile(ImageView tile, boolean instagram) {
        Context context = tile.getContext();
        tile.setImageResource(instagram ? R.drawable.sp_instagram : R.drawable.sp_facebook);
        tile.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(context,
                instagram ? R.color.sp_instagram_mark : R.color.sp_facebook_mark)));
        tile.setBackground(PrototypeChrome.rounded(context,
                instagram ? R.color.sp_instagram_tile : R.color.sp_facebook_tile, 0, 10));
    }

    /** Border above a card's text actions; the actions line up with the card's own padding. */
    public static LinearLayout cardActions(LinearLayout card) {
        Context context = card.getContext();
        int inset = card.getPaddingLeft();
        LinearLayout actions = new LinearLayout(context);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setBackgroundResource(R.drawable.sp_row);
        // The buttons add 8dp of their own, so their labels start where the card text starts.
        actions.setPadding(inset - dp(context, 8), 0, inset - dp(context, 8), 0);
        LinearLayout.LayoutParams params = matchWidth();
        params.setMargins(-inset, 0, -inset, 0);
        card.setPadding(inset, card.getPaddingTop(), inset, dp(context, 4));
        card.addView(actions, params);
        return actions;
    }

    /** Date and time for use inside a sentence; the platform's own long form already carries a word for "at". */
    public static String time(Context context, long value) {
        return java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT,
                context.getResources().getConfiguration().locale).format(new java.util.Date(value));
    }

    /** Pushes whatever follows to the end of a horizontal row. */
    public static void spacer(LinearLayout row) {
        row.addView(new View(row.getContext()), new LinearLayout.LayoutParams(0, 0, 1));
    }

    /** One choice from a short list. The caller keeps the selection; the dialog holds no state. */
    public static AlertDialog choose(Context context, CharSequence title, List<String> labels, int selected,
            IntConsumer picked) {
        return new MaterialAlertDialogBuilder(context).setTitle(title)
                .setSingleChoiceItems(labels.toArray(new String[0]), selected, (dialog, index) -> {
                    dialog.dismiss();
                    if (index != selected) picked.accept(index);
                })
                .setNegativeButton(R.string.sp_close, null).show();
    }

    private static LinearLayout.LayoutParams matchWidth() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
    }

    private static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
    }
}
