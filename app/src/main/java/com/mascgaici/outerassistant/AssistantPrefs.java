package com.mascgaici.outerassistant;

import android.content.Context;
import android.content.SharedPreferences;

final class AssistantPrefs {
    private final SharedPreferences data;
    AssistantPrefs(Context context) {
        data = context.getSharedPreferences("outer_assistant", Context.MODE_PRIVATE);
    }
    boolean enabled() { return data.getBoolean("assistant_enabled", false); }
    void setEnabled(boolean enabled) { data.edit().putBoolean("assistant_enabled", enabled).apply(); }
}
