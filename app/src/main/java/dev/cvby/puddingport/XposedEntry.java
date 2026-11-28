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
import java.util.concurrent.atomic.AtomicBoolean;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

/** Bridges GAIA readings to Bluetooth metadata and requests native UI/widget refresh. */
public final class XposedEntry implements IXposedHookLoadPackage {
    private static final String APP = "dev.cvby.puddingport";
    private static final String BLUETOOTH = "com.android.bluetooth";
    private static final String SETTINGS = "com.android.settings";
    private static final String SYSTEM_UI = "com.android.systemui";
    private static final String ACTION_REFRESH = "dev.cvby.puddingport.REFRESH_BATTERY_UI";
    private static final String ACTION = APP + ".BATTERY_UPDATE";
    private static final AtomicBoolean RECEIVER_REGISTERED = new AtomicBoolean(false);
    private static final java.util.Set<String> UI_RECEIVERS_REGISTERED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    @Override public void handleLoadPackage(LoadPackageParam p) {
        if (Build.VERSION.SDK_INT < 34) return;
        if (BLUETOOTH.equals(p.packageName) && BLUETOOTH.equals(p.processName)) {
            XposedHelpers.findAndHookMethod(Application.class, "attach", Context.class, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    if (!RECEIVER_REGISTERED.compareAndSet(false, true)) return;
                    try {
                        start((Application) param.thisObject);
                    } catch (RuntimeException | LinkageError e) {
                        RECEIVER_REGISTERED.set(false);
                        XposedBridge.log("PuddingPodsPort: bridge setup failed: " + e.getClass().getSimpleName());
                    }
                }
            });
        } else if ((SETTINGS.equals(p.packageName) && SETTINGS.equals(p.processName))
                || (SYSTEM_UI.equals(p.packageName) && SYSTEM_UI.equals(p.processName))) {
            XposedHelpers.findAndHookMethod(Application.class, "attach", Context.class, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam param) {
                    String packageName = p.packageName;
                    if (!UI_RECEIVERS_REGISTERED.add(packageName)) return;
                    try {
                        registerUiRefreshReceiver((Application) param.thisObject);
                    } catch (RuntimeException | LinkageError e) {
                        UI_RECEIVERS_REGISTERED.remove(packageName);
                        XposedBridge.log("PuddingPodsPort: UI refresh receiver setup failed: " + e.getClass().getSimpleName());
                    }
                }
            });
        }
    }

    private static void registerUiRefreshReceiver(Context context) {
        HandlerThread worker = new HandlerThread("PuddingBatteryUiRefresh");
        worker.start();
        context.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context ctx, Intent intent) {
                if (!ACTION_REFRESH.equals(intent.getAction()) || !BLUETOOTH.equals(getSentFromPackage())) return;
                try {
                    if (getSentFromUid() != ctx.getPackageManager().getPackageUid(BLUETOOTH, 0)) return;
                    ctx.sendBroadcast(new Intent("batterywidget.impl.action.update_bluetooth_data")
                            .setPackage("com.google.android.settings.intelligence"));
                    ctx.sendBroadcast(new Intent("PNW.bluetoothStatusChanged")
                            .setPackage("com.google.android.settings.intelligence"));
                } catch (Exception | LinkageError e) {
                    XposedBridge.log("PuddingPodsPort: UI refresh failed: " + e.getClass().getSimpleName());
                }
            }
        }, new IntentFilter(ACTION_REFRESH), null, new Handler(worker.getLooper()), Context.RECEIVER_EXPORTED);
        XposedBridge.log("PuddingPodsPort: UI refresh receiver ready in " + context.getPackageName());
    }

    private static void start(Context context) {
        HandlerThread worker = new HandlerThread("PuddingBatteryBridge");
        worker.start();
        try {
            context.registerReceiver(new BroadcastReceiver() {
                @Override public void onReceive(Context ctx, Intent intent) {
                    if (!ACTION.equals(intent.getAction()) || !APP.equals(getSentFromPackage())) return;
                    try {
                        if (getSentFromUid() != ctx.getPackageManager().getPackageUid(APP, 0)) return;
                        update(ctx, intent);
                    } catch (Exception | LinkageError e) {
                        XposedBridge.log("PuddingPodsPort: update error: " + e.getClass().getSimpleName());
                    }
                }
            }, new IntentFilter(ACTION), null, new Handler(worker.getLooper()), Context.RECEIVER_EXPORTED);
            XposedBridge.log("PuddingPodsPort: Bluetooth metadata bridge ready");
        } catch (RuntimeException | LinkageError e) {
            worker.quitSafely();
            throw e;
        }
    }

    private static void update(Context context, Intent intent) {
        String address = intent.getStringExtra("address");
        BluetoothManager manager = context.getSystemService(BluetoothManager.class);
        if (address == null || manager == null || manager.getAdapter() == null) {
            XposedBridge.log("PuddingPodsPort: missing Bluetooth device/address");
            return;
        }
        BluetoothDevice device = null;
        for (BluetoothDevice candidate : manager.getAdapter().getBondedDevices()) {
            if (address.equals(candidate.getAddress()) && "MOONDROP Pudding".equalsIgnoreCase(candidate.getName())) {
                device = candidate;
                break;
            }
        }
        if (device == null) {
            XposedBridge.log("PuddingPodsPort: bonded Pudding device not found");
            return;
        }

        int[] keys = {10, 11, 12};
        String[] extraNames = {"level1", "level2", "level3"};
        String[] labels = {"left", "right", "case"};
        int updates = 0;
        for (int i = 0; i < keys.length; i++) {
            int level = intent.getIntExtra(extraNames[i], -1);
            if (level < 0 || level > 100) continue;
            if (setMetadata(device, keys[i], Integer.toString(level))) updates++;
            byte[] verify = getMetadata(device, keys[i]);
            String actual = verify == null ? "<null>" : new String(verify, StandardCharsets.UTF_8);
            XposedBridge.log("PuddingPodsPort: verify " + labels[i] + "=" + actual);
        }

        boolean headsetChanged = setMetadata(device, 6, "true");
        boolean deviceTypeChanged = setMetadata(device, 17, "Untethered Headset");
        byte[] oldFields = getMetadata(device, 25);
        String fields = oldFields == null ? "" : new String(oldFields, StandardCharsets.UTF_8);
        String updatedFields = fields.replaceAll("(?s)<BATT>.*?</BATT>", "") + "<BATT>true</BATT>";
        boolean fieldsChanged = setMetadata(device, 25, updatedFields);
        byte[] fieldVerify = getMetadata(device, 25);
        XposedBridge.log("PuddingPodsPort: verify BATT=" + (fieldVerify != null && new String(fieldVerify, StandardCharsets.UTF_8).contains("<BATT>true</BATT>")));
        XposedBridge.log("PuddingPodsPort: metadata result levelsChanged=" + updates
                + " headsetChanged=" + headsetChanged + " deviceTypeChanged=" + deviceTypeChanged
                + " battFieldChanged=" + fieldsChanged);
        if (updates > 0 || headsetChanged || deviceTypeChanged || fieldsChanged) requestRefresh(context, device);
    }

    private static byte[] getMetadata(BluetoothDevice device, int key) {
        return (byte[]) XposedHelpers.callMethod(device, "getMetadata", key);
    }

    private static boolean setMetadata(BluetoothDevice device, int key, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        if (Arrays.equals(getMetadata(device, key), bytes)) return false;
        Object result = XposedHelpers.callMethod(device, "setMetadata", key, bytes);
        if (!Boolean.TRUE.equals(result)) {
            throw new IllegalStateException("setMetadata rejected key " + key);
        }
        return true;
    }

    private static void requestRefresh(Context context, BluetoothDevice device) {
        android.app.BroadcastOptions options = android.app.BroadcastOptions.makeBasic().setShareIdentityEnabled(true);
        context.sendOrderedBroadcast(new Intent(ACTION_REFRESH).setPackage(SETTINGS), null, options.toBundle());
        context.sendOrderedBroadcast(new Intent(ACTION_REFRESH).setPackage(SYSTEM_UI), null, options.toBundle());
        XposedBridge.log("PuddingPodsPort: UI refresh requested");
    }
}