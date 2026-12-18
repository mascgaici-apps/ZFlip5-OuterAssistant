package com.mascgaici.outerassistant;

import android.content.Context;
import android.content.SharedPreferences;

final class AssistantPrefs {
    private final SharedPreferences data;
    AssistantPrefs(Context context) {
        data = context.getSharedPreferences("outer_assistant", Context.MODE_PRIVATE);
    }
    boolean enabled() { return data.getBoolean("assistant_enabled", false); }
    boolean pendingEnable() { return data.getBoolean("pending_enable", false); }
    void setPendingEnable(boolean pending) { data.edit().putBoolean("pending_enable", pending).apply(); }
    void setEnabled(boolean enabled) { data.edit().putBoolean("assistant_enabled", enabled).apply(); }
    int buttonCount() { return data.getInt("button_count", 5); }
    void setButtonCount(int count) { data.edit().putInt("button_count", Math.max(2, Math.min(5, count))).apply(); }
    int iconSizeDp() { return data.getInt("icon_size_dp", 11); }
    void setIconSizeDp(int size) { data.edit().putInt("icon_size_dp", Math.max(8, Math.min(14, size))).apply(); }
}
