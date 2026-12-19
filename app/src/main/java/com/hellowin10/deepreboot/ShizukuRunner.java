package com.hellowin10.deepreboot;

import android.content.pm.PackageManager;
import android.os.SystemClock;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;

import rikka.shizuku.Shizuku;

/** Executes a shell command through an authorized Shizuku service. */
final class ShizukuRunner {

    private ShizukuRunner() {
    }

    static RootShell.Result execute(String command, int timeoutMs) {
        RootShell.Result result = new RootShell.Result();
        result.command = command;
        result.suPath = "shizuku";

        if (!Shizuku.pingBinder()) {
            result.denied = true;
            result.output = "Shizuku service is not running";
            return result;
        }

        try {
            if (!Shizuku.isPreV11()
                    && Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                result.denied = true;
                result.output = "Shizuku permission not granted";
                return result;
            }

            Method newProcess = Shizuku.class.getDeclaredMethod(
                    "newProcess", String[].class, String[].class, String.class);
            newProcess.setAccessible(true);
            Process process = (Process) newProcess.invoke(null,
                    new String[]{"/system/bin/sh", "-c", command + " 2>&1"},
                    null, null);

            return drain(process, result, timeoutMs);
        } catch (SecurityException e) {
            result.denied = true;
            result.output = e.getMessage() == null ? "" : e.getMessage();
            return result;
        } catch (Throwable e) {
            result.output = e.getMessage() == null ? e.toString() : e.getMessage();
            return result;
        }
    }

    private static RootShell.Result drain(Process process, RootShell.Result result, int timeoutMs) {
        long start = SystemClock.elapsedRealtime();
        final InputStream input = process.getInputStream();
        final StringBuffer output = new StringBuffer();
        Thread reader = new Thread(new Runnable() {
            @Override
            public void run() {
                byte[] buffer = new byte[1024];
                try {
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        output.append(new String(buffer, 0, count, "UTF-8"));
                    }
                } catch (IOException ignored) {
                } finally {
                    try {
                        input.close();
                    } catch (IOException ignored) {
                    }
                }
            }
        });
        reader.setDaemon(true);
        reader.start();

        long deadline = start + timeoutMs;
        while (true) {
            try {
                int code = process.exitValue();
                try {
                    reader.join(700);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                result.code = code;
                result.output = output.toString();
                result.elapsedMs = SystemClock.elapsedRealtime() - start;
                return result;
            } catch (IllegalThreadStateException stillRunning) {
                if (SystemClock.elapsedRealtime() >= deadline) {
                    process.destroy();
                    try {
                        reader.join(300);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    result.code = -1;
                    result.output = output.toString();
                    result.elapsedMs = SystemClock.elapsedRealtime() - start;
                    result.timedOut = true;
                    return result;
                }
                try {
                    Thread.sleep(60);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    process.destroy();
                    result.code = -1;
                    result.output = output.toString();
                    result.elapsedMs = SystemClock.elapsedRealtime() - start;
                    return result;
                }
            }
        }
    }
}
