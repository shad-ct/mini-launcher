 
package app.mini;

import android.os.Bundle;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction;

/** TalkBack custom actions for app rows. Long press is invisible to TalkBack users, so offer the same choices. */
final class A11y {
    static final int HIDE = 0x7F0A0001, RENAME = 0x7F0A0002, MENU = 0x7F0A0003;

    /** The row's tag must hold its App. */
    static void actions(MainActivity a, View v) {
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View h, AccessibilityNodeInfo i) {
                super.onInitializeAccessibilityNodeInfo(h, i);
                i.addAction(new AccessibilityAction(HIDE, S.g(S.act_hide)));
                i.addAction(new AccessibilityAction(RENAME, S.g(S.act_rename)));
                i.addAction(new AccessibilityAction(MENU, S.g(S.act_more)));
            }

            @Override public boolean performAccessibilityAction(View h, int act, Bundle args) {
                if (!(h.getTag() instanceof App)) return super.performAccessibilityAction(h, act, args);
                App x = (App) h.getTag();
                if (act == HIDE) a.hide(x);
                else if (act == RENAME) a.rename(x, null);
                else if (act == MENU) a.appMenu(x);
                else return super.performAccessibilityAction(h, act, args);
                return true;
            }
        });
    }
}
