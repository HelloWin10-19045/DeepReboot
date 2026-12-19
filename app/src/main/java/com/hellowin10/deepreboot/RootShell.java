package com.hellowin10.deepreboot;

import android.os.SystemClock;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Small, dependency-free root helper.
 *
 * Android apps cannot make their own process root.  The only portable way is
 * to invoke the device's {@code su} binary and let the installed Root manager
 * decide whether to grant the request.  This class deliberately tries the
 * normal PATH lookup first and then the well-known locations used by Magisk,
 * KernelSU, APatch and older SuperSU installations.
 */
final class RootShell {

    private static final String[] CANDIDATES = {
            "su",
            "/system/bin/su",
            "/system/xbin/su",
            "/sbin/su",
            "/su/bin/su",
            "/debug_ramdisk/su",
            "/data/adb/magisk/su",
            "/data/adb/ksu/bin/su",
            "/data/adb/ap/bin/su"
    };

    private static final String ENV_PATH =
            "/sbin:/system/sbin:/system/bin:/system/xbin"
                    + ":/system_ext/bin:/product/bin:/odm/bin:/vendor/bin:/vendor/xbin"
                    + ":/apex/com.android.runtime/bin:/apex/com.android.art/bin"
                    + ":/debug_ramdisk:/data/adb/magisk"
                    + ":/data/adb/ksu/bin:/data/adb/ap/bin";

    private RootShell() {
    }

    static final class Result {
        boolean granted;
        boolean denied;
        boolean timedOut;
        boolean notFound;
        boolean foundAny;
        int code = -1;
        long elapsedMs;
        String output = "";
        String suPath = "";
        String command = "";
        final List<String> tried = new ArrayList<String>();
    }

    /**
     * Requests Root by running {@code su -c id}.  This is the call that makes
     * Magisk/KernelSU display the authorization prompt.
     */
    static Result requestRoot(int timeoutMs) {
        Result aggregate = new Result();
        aggregate.command = "id";
        long start = SystemClock.elapsedRealtime();
        Set<String> seen = new LinkedHashSet<String>();

        for (String candidate : CANDIDATES) {
            if (!seen.add(candidate)) {
                continue;
            }
            Result single = run(candidate, new String[]{"-c", "id"}, timeoutMs);
            aggregate.tried.add(candidate);
            aggregate.foundAny |= !single.notFound;
            aggregate.output = single.output;
            aggregate.code = single.code;
            aggregate.suPath = candidate;

            if (single.granted) {
                aggregate.granted = true;
                aggregate.elapsedMs = SystemClock.elapsedRealtime() - start;
                return aggregate;
            }
            if (single.timedOut) {
                aggregate.timedOut = true;
                aggregate.elapsedMs = SystemClock.elapsedRealtime() - start;
                return aggregate;
            }
            if (single.denied) {
                aggregate.denied = true;
                aggregate.elapsedMs = SystemClock.elapsedRealtime() - start;
                return aggregate;
            }
        }

        aggregate.notFound = !aggregate.foundAny;
        aggregate.elapsedMs = SystemClock.elapsedRealtime() - start;
        return aggregate;
    }

    /**
     * Runs one privileged command.  If a previous root check found a working
     * su path, that one is tried first.
     */
    static Result execute(String command, String knownSu, int timeoutMs) {
        Result aggregate = new Result();
        aggregate.command = command;
        long start = SystemClock.elapsedRealtime();
        Set<String> seen = new LinkedHashSet<String>();

        if (knownSu != null && knownSu.length() > 0) {
            seen.add(knownSu);
        }
        for (String candidate : CANDIDATES) {
            seen.add(candidate);
        }

        for (String candidate : seen) {
            Result single = run(candidate, new String[]{"-c", command}, timeoutMs);
            aggregate.tried.add(candidate);
            aggregate.foundAny |= !single.notFound;
            aggregate.output = single.output;
            aggregate.code = single.code;
            aggregate.suPath = candidate;

            if (single.code == 0) {
                aggregate.granted = true;
                aggregate.elapsedMs = SystemClock.elapsedRealtime() - start;
                return aggregate;
            }
            if (single.timedOut) {
                aggregate.timedOut = true;
                aggregate.elapsedMs = SystemClock.elapsedRealtime() - start;
                return aggregate;
            }
            if (single.denied) {
                aggregate.denied = true;
                aggregate.elapsedMs = SystemClock.elapsedRealtime() - start;
                return aggregate;
            }
        }

        aggregate.notFound = !aggregate.foundAny;
        aggregate.elapsedMs = SystemClock.elapsedRealtime() - start;
        return aggregate;
    }

    private static Result run(String su, String[] suArgs, int timeoutMs) {
        Result result = new Result();
        result.suPath = su;
        long start = SystemClock.elapsedRealtime();
        Process process = null;

        try {
            String[] argv = new String[suArgs.length + 1];
            argv[0] = su;
            System.arraycopy(suArgs, 0, argv, 1, suArgs.length);

            ProcessBuilder builder = new ProcessBuilder(argv);
            builder.redirectErrorStream(true);
            builder.environment().put("PATH", ENV_PATH);
            builder.environment().put("LC_ALL", "C");
            process = builder.start();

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
                        // Closing the stream after the process exits is normal.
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
                    String lower = result.output.toLowerCase(Locale.US);
                    result.granted = code == 0 && result.output.contains("uid=0");
                    result.denied = isDenied(lower);
                    result.notFound = code == 127
                            || lower.contains("not found")
                            || lower.contains("no such file");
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
        } catch (IOException e) {
            result.output = e.getMessage() == null ? "" : e.getMessage();
            result.notFound = true;
            result.elapsedMs = SystemClock.elapsedRealtime() - start;
            return result;
        } catch (SecurityException e) {
            result.output = e.getMessage() == null ? "" : e.getMessage();
            result.notFound = true;
            result.elapsedMs = SystemClock.elapsedRealtime() - start;
            return result;
        } finally {
            if (process != null) {
                try {
                    process.destroy();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private static boolean isDenied(String lower) {
        return lower.contains("permission denied")
                || lower.contains("not allowed")
                || lower.contains("denied")
                || lower.contains("rejected");
    }
}
