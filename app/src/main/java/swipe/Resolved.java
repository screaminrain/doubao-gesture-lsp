package swipe;

import android.content.Context;
import work.doubao.gesture.runtime.HostAnchors;

/** The keyboard container ID varies across host versions. */
public final class Resolved {
    public static int RES_KEYBOARD_WHOLE = 2131363001;

    private Resolved() {}

    public static void remapResources(Context context) {
        RES_KEYBOARD_WHOLE = HostAnchors.resId(context, "keyboard_whole", "id", 2131363001);
    }
}
