package com.mascgaici.outerassistant;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

final class AssistantPrefs {
    private final SharedPreferences data;
    AssistantPrefs(Context context) { data = context.getSharedPreferences("outer_assistant", Context.MODE_PRIVATE); }
    boolean enabled() { return data.getBoolean("assistant_enabled", false); }
    boolean pendingEnable() { return data.getBoolean("pending_enable", false); }
    void setPendingEnable(boolean v) { data.edit().putBoolean("pending_enable", v).apply(); }
    void setEnabled(boolean v) { data.edit().putBoolean("assistant_enabled", v).apply(); }
    int buttonCount() { return data.getInt("button_count", 5); }
    void setButtonCount(int v) { data.edit().putInt("button_count", Math.max(2, Math.min(5, v))).apply(); }
    int iconSizeDp() { return data.getInt("icon_size_dp", 11); }
    void setIconSizeDp(int v) { data.edit().putInt("icon_size_dp", Math.max(8, Math.min(22, v))).apply(); }
    int[] actionOrder() {
        String raw=data.getString("action_order","0,1,2,3,4");
        String[] parts=raw.split(","); List<Integer> out=new ArrayList<>();
        for(String p:parts) try { int n=Integer.parseInt(p); if(n>=0&&n<5&&!out.contains(n)) out.add(n); } catch(Exception ignored) {}
        for(int i=0;i<5;i++) if(!out.contains(i)) out.add(i);
        int[] result=new int[5]; for(int i=0;i<5;i++) result[i]=out.get(i); return result;
    }
    void setActionOrder(int[] order) {
        StringBuilder b=new StringBuilder();
        for(int i=0;i<order.length;i++){ if(i>0)b.append(','); b.append(order[i]); }
        data.edit().putString("action_order",b.toString()).apply();
    }
    boolean[] selectedActions() {
        boolean[] defaults={true,true,true,true,true};
        for(int i=0;i<5;i++) defaults[i]=data.getBoolean("action_"+i,true);
        return defaults;
    }
    void setActionSelected(int action, boolean selected) { data.edit().putBoolean("action_"+action,selected).apply(); }
}
