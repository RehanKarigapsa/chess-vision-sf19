package com.chessvision.sf19;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Extensible Electronic Chessboard Integration Boundary (CVSF19-HARDWARE-001).
 * Checks Bluetooth availability and runtime permissions safely without claiming
 * compatibility for untested hardware protocols.
 */
public class HardwareBoardManager {

    public interface ElectronicBoardAdapter {
        String getProtocolName();
        boolean connect(BluetoothDevice device);
        void disconnect();
        void syncBoardFen(String fen);
    }

    public static class Status {
        public final boolean bluetoothSupported;
        public final boolean bluetoothEnabled;
        public final boolean permissionGranted;
        public final String message;
        public final List<String> bondedDevices = new ArrayList<>();

        Status(boolean sup, boolean en, boolean perm, String msg) {
            this.bluetoothSupported = sup;
            this.bluetoothEnabled = en;
            this.permissionGranted = perm;
            this.message = msg;
        }
    }

    private final Context context;

    public HardwareBoardManager(Context context) {
        this.context = context.getApplicationContext();
    }

    public Status inspectEnvironment() {
        BluetoothManager bm = (BluetoothManager) context.getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter adapter = bm != null ? bm.getAdapter() : BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) {
            return new Status(false, false, false, "Bluetooth hardware not available on this device.");
        }
        boolean perm = true;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perm = context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT)
                    == PackageManager.PERMISSION_GRANTED;
        }
        if (!perm) {
            return new Status(true, adapter.isEnabled(), false,
                    "Bluetooth permission required to scan or connect electronic chessboards.");
        }
        if (!adapter.isEnabled()) {
            return new Status(true, false, true, "Bluetooth is turned off. Enable Bluetooth to discover boards.");
        }
        Status st = new Status(true, true, true,
                "Bluetooth ready. Select a paired board protocol adapter (no active hardware board connected).");
        try {
            Set<BluetoothDevice> bonded = adapter.getBondedDevices();
            if (bonded != null) {
                for (BluetoothDevice d : bonded) {
                    String n = d.getName() != null ? d.getName() : "Unknown";
                    st.bondedDevices.add(n + " (" + d.getAddress() + ")");
                }
            }
        } catch (SecurityException ignored) {}
        return st;
    }
}
