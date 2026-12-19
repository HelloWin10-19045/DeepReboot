package com.hellowin10.deepreboot;

import android.os.Build;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.util.Locale;

/**
 * Fastbootd is the userspace fastboot implementation shipped with devices that
 * support dynamic partitions (Android 10+).  The most reliable public signals
 * are the bootconfig/property values below; when none are present we keep the
 * Fastbootd row disabled rather than sending an unsupported reboot command.
 */
final class DeviceSupport {

    private DeviceSupport() {
    }

    static boolean supportsFastbootd() {
        if (Build.VERSION.SDK_INT < 29) {
            return false;
        }

        String props = readGetprop();
        if (props != null && props.length() > 0) {
            if (isTrue(props, "ro.boot.dynamic_partitions")) {
                return true;
            }
            if (isTrue(props, "ro.fastbootd.available")) {
                return true;
            }
            if (isTrue(props, "ro.fastbootd.support")) {
                return true;
            }
            if (isTrue(props, "ro.fastbootd")) {
                return true;
            }
        } else {
            String[] keys = {
                    "ro.boot.dynamic_partitions",
                    "ro.fastbootd.available",
                    "ro.fastbootd.support",
                    "ro.fastbootd"
            };
            for (String key : keys) {
                if (isTrueValue(reflectGet(key))) {
                    return true;
                }
            }
        }

        try {
            return new File("/system/bin/fastbootd").exists();
        } catch (SecurityException e) {
            return false;
        }
    }

    private static String readGetprop() {
        Process process = null;
        try {
            process = new ProcessBuilder("/system/bin/getprop")
                    .redirectErrorStream(true).start();
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), "UTF-8"));
            StringBuilder output = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                output.append(line).append('\n');
            }
            return output.toString();
        } catch (Exception e) {
            return null;
        } finally {
            if (process != null) {
                try {
                    process.destroy();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private static boolean isTrue(String props, String key) {
        String marker = "[" + key + "]: [";
        int start = props.indexOf(marker);
        if (start < 0) {
            return false;
        }
        start += marker.length();
        int end = props.indexOf(']', start);
        if (end < 0) {
            return false;
        }
        return isTrueValue(props.substring(start, end).trim());
    }

    private static boolean isTrueValue(String value) {
        if (value == null) {
            return false;
        }
        String normalized = value.trim().toLowerCase(Locale.US);
        return normalized.equals("true")
                || normalized.equals("1")
                || normalized.equals("yes");
    }

    private static String reflectGet(String key) {
        try {
            Class<?> clazz = Class.forName("android.os.SystemProperties");
            Method get = clazz.getMethod("get", String.class, String.class);
            Object value = get.invoke(null, key, "");
            return value == null ? "" : value.toString();
        } catch (Throwable ignored) {
            return "";
        }
    }
}
