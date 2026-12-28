package com.jack23247.wp34s;

import android.view.View;
import android.view.WindowManager;

import androidx.appcompat.app.AlertDialog;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/* Keeps popup content clear of the system bars and the IME; edge-to-edge is
 * enforced on recent Android versions, so dialogs can otherwise slide under
 * the status/nav bars or behind the keyboard. */
final class DialogInsets {
    private DialogInsets() {
    }

    static void apply(AlertDialog dialog) {
        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        View content = dialog.findViewById(android.R.id.content);
        if (content != null) {
            /* System bars only: the IME is handled by the window resize */
            ViewCompat.setOnApplyWindowInsetsListener(content, (v, insets) -> {
                androidx.core.graphics.Insets bars =
                        insets.getInsets(WindowInsetsCompat.Type.systemBars());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return WindowInsetsCompat.CONSUMED;
            });
        }
    }
}