package work.doubao.gesture.runtime;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

final class LaunchReceiver {
    private LaunchReceiver() {
    }

    static int start(Context context, String pkg, String activity, int mode, String uri) {
        if (uri != null && !uri.isEmpty()) {
            Intent uriIntent = null;
            try {
                uriIntent = Intent.parseUri(uri, 0);
            } catch (Throwable error) {
                Bridge.logError("module uri parse", error);
            }
            if (uriIntent == null) {
                Bridge.log("module uri launch: no intent for " + uri);
                return HostBridgeService.RESULT_FAILED;
            }
            uriIntent.setSelector(null);
            uriIntent.setSourceBounds(null);
            uriIntent.removeFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
            uriIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (mode > 0) {
                Bundle options = AppLauncher.buildFreeformOptions(context, mode);
                if (options != null) {
                    try {
                        context.startActivity(uriIntent, options);
                        Bridge.log("module freeform uri launch " + uri + " mode=" + mode);
                        return HostBridgeService.RESULT_OK;
                    } catch (Throwable error) {
                        Bridge.logError("module freeform uri launch failed", error);
                    }
                }
            }
            try {
                context.startActivity(uriIntent);
                Bridge.log("module uri launch " + uri);
                return HostBridgeService.RESULT_OK;
            } catch (Throwable error) {
                Bridge.logError("module uri launch failed " + uri, error);
                return HostBridgeService.RESULT_FAILED;
            }
        }
        if (pkg == null || pkg.isEmpty() || "none".equals(pkg)) {
            return HostBridgeService.RESULT_FAILED;
        }
        Intent launch = null;
        if (activity != null && !activity.isEmpty() && !"none".equals(activity)) {
            try {
                launch = new Intent(Intent.ACTION_MAIN);
                launch.addCategory(Intent.CATEGORY_LAUNCHER);
                launch.setComponent(new ComponentName(pkg, activity));
            } catch (Throwable error) {
                Bridge.logError("module launch component", error);
            }
        }
        if (launch == null) {
            try {
                launch = context.getPackageManager().getLaunchIntentForPackage(pkg);
            } catch (Throwable error) {
                Bridge.logError("module launch intent", error);
            }
        }
        if (launch == null) {
            Bridge.log("module launch: no intent for " + pkg);
            return HostBridgeService.RESULT_FAILED;
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (mode > 0) {
            Bundle options = AppLauncher.buildFreeformOptions(context, mode);
            if (options != null) {
                try {
                    context.startActivity(launch, options);
                    Bridge.log("module freeform launch " + pkg + " mode=" + mode);
                    return HostBridgeService.RESULT_OK;
                } catch (Throwable error) {
                    Bridge.logError("module freeform launch failed", error);
                }
            }
        }
        try {
            context.startActivity(launch);
            Bridge.log("module launch " + pkg);
            return HostBridgeService.RESULT_OK;
        } catch (Throwable error) {
            Bridge.logError("module launch failed " + pkg, error);
            return HostBridgeService.RESULT_FAILED;
        }
    }
}
