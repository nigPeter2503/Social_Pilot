package com.socialpilot.app.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import com.socialpilot.app.R;
import com.socialpilot.app.databinding.PrototypeHeaderBinding;

/** Shared insets for the prototype shell, including the keyboard when it is visible. */
public final class PrototypeChrome {
    private PrototypeChrome() { }

    public static void applyInsets(Window window, View root) {
        applyInsets(window, root, null);
    }

    public static void applyInsets(Window window, View root, Runnable afterInsets) {
        WindowCompat.getInsetsController(window, root).setAppearanceLightStatusBars(
                root.getResources().getBoolean(R.bool.sp_light_bars));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowCompat.getInsetsController(window, root).setAppearanceLightNavigationBars(
                    root.getResources().getBoolean(R.bool.sp_light_bars));
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                window.setNavigationBarColor(ContextCompat.getColor(root.getContext(), R.color.sp_paper));
            }
        }
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            Insets keyboard = insets.getInsets(WindowInsetsCompat.Type.ime());
            view.setPadding(safe.left, safe.top, safe.right, Math.max(safe.bottom, keyboard.bottom));
            if (afterInsets != null) view.post(afterInsets);
            return insets;
        });
        ViewCompat.requestApplyInsets(root);
    }

    /** The bold block runs under the status bar, so the block takes the top inset instead of the root. */
    public static void applyHeroInsets(Window window, View root, View hero) {
        applyInsets(window, root);
        WindowCompat.getInsetsController(window, root).setAppearanceLightStatusBars(false);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            window.setStatusBarColor(ContextCompat.getColor(root.getContext(), R.color.sp_hero_instagram));
        }
        int heroTop = hero.getPaddingTop();
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(safe.left, 0, safe.right, safe.bottom);
            hero.setPadding(hero.getPaddingLeft(), heroTop + safe.top, hero.getPaddingRight(), hero.getPaddingBottom());
            return insets;
        });
    }

    /** Screens on the bottom bar have no back arrow; their title then starts at the page gutter. */
    public static void showBack(PrototypeHeaderBinding header, boolean shown) {
        header.headerBack.setVisibility(shown ? View.VISIBLE : View.GONE);
        header.headerTitle.setPaddingRelative(shown || header.headerLogo.getVisibility() == View.VISIBLE
                ? 0 : dp(header.getRoot().getContext(), 4), 0, 0, 0);
    }

    static boolean canPinAction(View root) {
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(root);
        int usableHeight = root.getHeight() - root.getPaddingTop() - root.getPaddingBottom();
        return insets != null && !insets.isVisible(WindowInsetsCompat.Type.ime())
                && usableHeight >= dp(root.getContext(), 590)
                && !largeText(root);
    }

    static void placePrimaryAction(LinearLayout inline, LinearLayout footer, View primary) {
        if (footer.getChildCount() > 0 && footer.getChildAt(0) != primary) {
            View previous = footer.getChildAt(0);
            footer.removeView(previous);
            inline.addView(previous);
        }
        if (primary != null && primary.getParent() == inline) {
            inline.removeView(primary);
            footer.addView(primary);
        }
        footer.setVisibility(primary == null ? View.GONE : View.VISIBLE);
    }

    static boolean largeText(View view) {
        return view.getResources().getConfiguration().fontScale >= 1.6f;
    }

    public static void stackAtLargeText(LinearLayout group) {
        if (!largeText(group)) return;
        group.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) child.getLayoutParams();
            params.width = LinearLayout.LayoutParams.MATCH_PARENT;
            params.weight = 0;
            params.setMarginEnd(0);
            params.topMargin = i == 0 ? 0 : dp(group.getContext(), 4);
            child.setLayoutParams(params);
        }
    }

    static ImageView tile(Context context, int icon, int fill, int ink, int size) {
        ImageView view = new ImageView(context);
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        view.setImageResource(icon);
        view.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(context, ink)));
        view.setBackground(rounded(context, fill, 0, size >= 36 ? 10 : 6));
        int padding = dp(context, size >= 36 ? 8 : 5);
        view.setPadding(padding, padding, padding, padding);
        view.setLayoutParams(new LinearLayout.LayoutParams(dp(context, size), dp(context, size)));
        return view;
    }

    static ImageView channelTile(Context context, boolean instagram, int size) {
        return tile(context, instagram ? R.drawable.sp_instagram : R.drawable.sp_facebook,
                instagram ? R.color.sp_instagram_tile : R.color.sp_facebook_tile,
                instagram ? R.color.sp_instagram_mark : R.color.sp_facebook_mark, size);
    }

    static void setChannelMark(TextView text, boolean instagram) {
        Context context = text.getContext();
        Drawable mark = ContextCompat.getDrawable(context, instagram ? R.drawable.sp_instagram : R.drawable.sp_facebook);
        if (mark == null) return;
        mark = mark.mutate();
        mark.setTint(ContextCompat.getColor(context,
                instagram ? R.color.sp_instagram_mark : R.color.sp_facebook_mark));
        int size = dp(context, 18);
        mark.setBounds(0, 0, size, size);
        text.setCompoundDrawablePadding(dp(context, 8));
        text.setCompoundDrawablesRelative(mark, null, null, null);
    }

    static void setStatusMark(TextView text, int icon) {
        Drawable mark = icon == 0 ? null : ContextCompat.getDrawable(text.getContext(), icon);
        if (mark != null) {
            mark = mark.mutate();
            mark.setTint(text.getCurrentTextColor());
            int size = dp(text.getContext(), 16);
            mark.setBounds(0, 0, size, size);
        }
        text.setCompoundDrawablePadding(dp(text.getContext(), 5));
        text.setCompoundDrawablesRelative(mark, null, null, null);
    }

    static void setAccentedCard(View card, int tone) {
        Context context = card.getContext();
        int start = card.getPaddingStart();
        int top = card.getPaddingTop();
        int end = card.getPaddingEnd();
        int bottom = card.getPaddingBottom();
        Drawable body = rounded(context, R.color.sp_surface, R.color.sp_border, 16);
        if (tone == 0) {
            card.setBackground(body);
        } else {
            int rail = dp(context, 4);
            boolean rtl = card.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            card.setBackground(new LayerDrawable(new Drawable[] {
                    rounded(context, tone, 0, 16),
                    new InsetDrawable(body, rtl ? 0 : rail, 0, rtl ? rail : 0, 0)
            }));
        }
        card.setPaddingRelative(start, top, end, bottom);
    }

    static GradientDrawable rounded(Context context, int fill, int stroke, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(ContextCompat.getColor(context, fill));
        background.setCornerRadius(dp(context, radius));
        if (stroke != 0) background.setStroke(dp(context, 1), ContextCompat.getColor(context, stroke));
        return background;
    }

    static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
