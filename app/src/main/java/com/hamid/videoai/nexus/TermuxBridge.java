package com.hamid.videoai.nexus;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public final class TermuxBridge {

    private static int requestId = 1000;

    private TermuxBridge() {}

    public static void testConnection(Context context) {
        try {
            Intent command = new Intent();
            command.setClassName(
                "com.termux",
                "com.termux.app.RunCommandService"
            );
            command.setAction("com.termux.RUN_COMMAND");

            command.putExtra(
                "com.termux.RUN_COMMAND_PATH",
                "/data/data/com.termux/files/usr/bin/bash"
            );
            command.putExtra(
                "com.termux.RUN_COMMAND_ARGUMENTS",
                new String[]{"-lc", "printf 'NEXUS_BRIDGE_OK\\n'; pwd"}
            );
            command.putExtra(
                "com.termux.RUN_COMMAND_WORKDIR",
                "/data/data/com.termux/files/home"
            );
            command.putExtra("com.termux.RUN_COMMAND_BACKGROUND", true);

            Intent callback = new Intent(
                context, TermuxResultReceiver.class
            );
            callback.setAction("com.hamid.videoai.TERMUX_RESULT");

            int flags = PendingIntent.FLAG_ONE_SHOT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                flags |= PendingIntent.FLAG_MUTABLE;
            }

            PendingIntent result = PendingIntent.getBroadcast(
                context, ++requestId, callback, flags
            );

            command.putExtra(
                "com.termux.RUN_COMMAND_PENDING_INTENT",
                result
            );

            context.startService(command);

        } catch (Exception e) {
            android.util.Log.e(
                "HAMID_NEXUS", "Termux bridge failed", e
            );
        }
    }
}
