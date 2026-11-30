package dev.instinct.f1nowbar.probe;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;

/** After an app update, makes sure the single launcher entry (.MainActivity) is enabled, in case an
 *  older version (0.1.1/0.1.2, dynamic icon colour) had left it disabled. Does nothing else. */
public class UpgradeReset extends BroadcastReceiver {
    @Override public void onReceive(Context ctx, Intent intent) {
        if (!Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())) return;
        ctx.getPackageManager().setComponentEnabledSetting(
                new ComponentName(ctx, ctx.getPackageName() + ".MainActivity"),
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, PackageManager.DONT_KILL_APP);
    }
}
