package fixture;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.telecom.*;
import java.util.ArrayList;
import java.util.List;

/** AndroidTest APK only. Simulate a second provider on emulators whose GSM modem ignores waiting calls. */
public final class TestLine extends ConnectionService {
    private final List<Connection> lines = new ArrayList<>();

    private static boolean emulator() {
        return "ranchu".equals(Build.HARDWARE) || "goldfish".equals(Build.HARDWARE);
    }

    public static final class Incoming extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            if (!emulator()) return;
            TelecomManager manager = context.getSystemService(TelecomManager.class);
            PhoneAccountHandle handle = new PhoneAccountHandle(new ComponentName(context, TestLine.class), "fixture");
            if ("register".equals(intent.getAction())) {
                manager.registerPhoneAccount(PhoneAccount.builder(handle, "Waiting test")
                    .setCapabilities(PhoneAccount.CAPABILITY_CALL_PROVIDER)
                    .addSupportedUriScheme(PhoneAccount.SCHEME_SIP).build());
            } else if ("ring".equals(intent.getAction())) {
                manager.addNewIncomingCall(handle, Bundle.EMPTY);
            } else if ("remove".equals(intent.getAction())) {
                manager.unregisterPhoneAccount(handle);
            }
        }
    }

    private Connection line(Uri address) {
        Connection call = new Connection() {
            @Override public void onAnswer() { setActive(); }
            @Override public void onAnswer(int videoState) { setActive(); }
            @Override public void onHold() { setOnHold(); }
            @Override public void onUnhold() { setActive(); }
            @Override public void onReject() { onDisconnect(); }
            @Override public void onDisconnect() {
                lines.remove(this);
                setDisconnected(new DisconnectCause(DisconnectCause.LOCAL));
                destroy();
            }
        };
        call.setAddress(address, TelecomManager.PRESENTATION_ALLOWED);
        call.setConnectionCapabilities(Connection.CAPABILITY_HOLD | Connection.CAPABILITY_SUPPORT_HOLD);
        for (Connection other : lines) other.setConferenceableConnections(List.of(call));
        call.setConferenceableConnections(new ArrayList<>(lines));
        lines.add(call);
        return call;
    }

    @Override public Connection onCreateOutgoingConnection(PhoneAccountHandle manager, ConnectionRequest request) {
        Uri target = request.getAddress();
        if (!emulator() || target == null || !"sip".equals(target.getScheme()) ||
                !"outgoing@fixture.invalid".equals(target.getSchemeSpecificPart()))
            return Connection.createCanceledConnection();
        Connection call = line(target);
        call.setDialing();
        new android.os.Handler(getMainLooper()).postDelayed(call::setActive, 300);
        return call;
    }

    @Override public Connection onCreateIncomingConnection(PhoneAccountHandle manager, ConnectionRequest request) {
        if (!emulator()) return Connection.createCanceledConnection();
        Connection call = line(Uri.parse("sip:waiting@fixture.invalid"));
        call.setRinging();
        return call;
    }

    @Override public void onConference(Connection first, Connection second) {
        if (!emulator() || !lines.contains(first) || !lines.contains(second) || first == second) return;
        PhoneAccountHandle account = new PhoneAccountHandle(new ComponentName(this, TestLine.class), "fixture");
        Conference group = new Conference(account) {
            @Override public void onSeparate(Connection call) {
                removeConnection(call);
                for (Connection other : new ArrayList<>(getConnections())) {
                    removeConnection(other);
                    other.setOnHold();
                }
                call.setActive();
                destroy();
            }
            @Override public void onDisconnect() {
                for (Connection child : new ArrayList<>(getConnections())) child.onDisconnect();
                destroy();
            }
        };
        for (Connection call : List.of(first, second)) {
            call.setConnectionCapabilities(Connection.CAPABILITY_HOLD | Connection.CAPABILITY_SUPPORT_HOLD |
                Connection.CAPABILITY_SEPARATE_FROM_CONFERENCE | Connection.CAPABILITY_DISCONNECT_FROM_CONFERENCE);
            group.addConnection(call);
        }
        group.setActive();
        addConference(group);
    }
}
