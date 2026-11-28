package dev.cvby.puddingport;
import android.app.Application;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

public final class XposedEntry implements IXposedHookLoadPackage {
    private static final String APP = "dev.cvby.puddingport";
    private static final String BLUETOOTH = "com.android.bluetooth";
    private static final String ACTION = APP + ".BATTERY_UPDATE";

    @Override public void handleLoadPackage(LoadPackageParam p) {
        if (Build.VERSION.SDK_INT < 34 || !BLUETOOTH.equals(p.packageName)
                || !BLUETOOTH.equals(p.processName)) return;
        XposedHelpers.findAndHookMethod(Application.class, "attach", Context.class, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                try {
                    start((Application) param.thisObject);
                } catch (RuntimeException | LinkageError e) {
                    XposedBridge.log("PuddingPodsPort: bridge setup failed: " + e.getClass().getSimpleName());
                }
            }
        });
    }

    private static void start(Context context) {
        HandlerThread worker = new HandlerThread("PuddingBatteryBridge");
        worker.start();
        try {
            context.registerReceiver(new BroadcastReceiver() {
                private boolean reportedFailure;
                @Override public void onReceive(Context ctx, Intent intent) {
                    if (!ACTION.equals(intent.getAction()) || !APP.equals(getSentFromPackage())) return;
                    try {
                        if (getSentFromUid() != ctx.getPackageManager().getPackageUid(APP, 0)) return;
                        if (update(ctx, intent)) reportedFailure = false;
                    } catch (Exception | LinkageError e) {
                        if (!reportedFailure) {
                            XposedBridge.log("PuddingPodsPort: metadata update failed: " + e.getClass().getSimpleName());
                            reportedFailure = true;
                        }
                    }
                }
            }, new IntentFilter(ACTION), null, new Handler(worker.getLooper()), Context.RECEIVER_EXPORTED);
            XposedBridge.log("PuddingPodsPort: Bluetooth metadata bridge ready");
        } catch (RuntimeException | LinkageError e) {
            worker.quitSafely();
            throw e;
        }
    }

    private static boolean update(Context context, Intent intent) {
        String address = intent.getStringExtra("address");
        BluetoothManager manager = context.getSystemService(BluetoothManager.class);
        if (address == null || manager == null || manager.getAdapter() == null) return false;
        BluetoothDevice device = null;
        for (BluetoothDevice candidate : manager.getAdapter().getBondedDevices()) {
            if (address.equals(candidate.getAddress()) && "MOONDROP Pudding".equalsIgnoreCase(candidate.getName())) {
                device = candidate;
                break;
            }
        }
        if (device == null) return false;
        boolean changed = false;
        for (int slot = 1; slot <= 3; slot++) {
            int level = intent.getIntExtra("level" + slot, -1);
            if (level >= 0 && level <= 100) changed |= set(device, 9 + slot, Integer.toString(level));
        }
        changed |= set(device, 6, "true");  // METADATA_IS_UNTETHERED_HEADSET
        byte[] fields = get(device, 25);     // METADATA_FAST_PAIR_CUSTOMIZED_FIELDS
        String current = fields == null ? "" : new String(fields, StandardCharsets.UTF_8);
        if (!current.contains("<BATT>true</BATT>") || current.replace("<BATT>true</BATT>", "").contains("<BATT>")) {
            changed |= set(device, 25, current.replaceAll("(?s)<BATT>.*?</BATT>", "") + "<BATT>true</BATT>");
        }
        if (changed) XposedBridge.log("PuddingPodsPort: Bluetooth metadata updated");
        return true;
    }

    private static byte[] get(BluetoothDevice device, int key) {
        return (byte[]) XposedHelpers.callMethod(device, "getMetadata", key);
    }

    private static boolean set(BluetoothDevice device, int key, String text) {
        byte[] value = text.getBytes(StandardCharsets.UTF_8);
        if (Arrays.equals(get(device, key), value)) return false;
        if (!Boolean.TRUE.equals(XposedHelpers.callMethod(device, "setMetadata", key, value))) {
            throw new IllegalStateException("metadata key rejected: " + key);
        }
        return true;
    }
}