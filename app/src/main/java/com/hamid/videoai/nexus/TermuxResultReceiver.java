package com.hamid.videoai.nexus;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

public class TermuxResultReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        Bundle result = intent.getBundleExtra("result");

        if (result == null) {
            Log.e("HAMID_NEXUS", "No result received from Termux");
            Toast.makeText(
                context, "NEXUS: No Termux result",
                Toast.LENGTH_LONG
            ).show();
            return;
        }

        String stdout = result.getString("stdout", "");
        String stderr = result.getString("stderr", "");
        int exitCode = result.getInt("exitCode", -1);

        Log.i("HAMID_NEXUS", "Termux exit code: " + exitCode);
        Log.i("HAMID_NEXUS", "Termux output: " + stdout);
        if (!stderr.isEmpty()) {
            Log.e("HAMID_NEXUS", "Termux error: " + stderr);
        }

        String message = exitCode == 0
            ? "NEXUS Bridge connected"
            : "NEXUS Bridge error: " + exitCode;

        Toast.makeText(
            context, message, Toast.LENGTH_LONG
        ).show();
    }
}
