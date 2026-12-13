package com.fluxlauncher.mod.util;

import java.lang.reflect.Method;

/**
 * Universal Fail-Safe Logger for Flux Client across Minecraft 1.16 through modern snapshots.
 * Dynamically resolves SLF4J if available via reflection (zero compile-time/runtime bytecode link errors),
 * and seamlessly falls back to standard output in Minecraft environments lacking SLF4J (e.g. 1.16.5).
 */
public class FluxLogger {
    private final String name;
    private Object slf4jLogger = null;
    private Method infoMethod = null;
    private Method warnMethod = null;
    private Method errorMethod = null;
    private Method debugMethod = null;
    private static boolean reflectionAttempted = false;
    private static boolean slf4jAvailable = false;
    private static Class<?> loggerFactoryClass = null;
    private static Method getLoggerMethod = null;

    private static synchronized void checkSlf4j() {
        if (!reflectionAttempted) {
            reflectionAttempted = true;
            try {
                loggerFactoryClass = Class.forName("org.slf4j.LoggerFactory");
                getLoggerMethod = loggerFactoryClass.getMethod("getLogger", String.class);
                slf4jAvailable = true;
            } catch (Throwable t) {
                slf4jAvailable = false;
            }
        }
    }

    public FluxLogger(String name) {
        this.name = name;
        checkSlf4j();
        if (slf4jAvailable && getLoggerMethod != null) {
            try {
                this.slf4jLogger = getLoggerMethod.invoke(null, name);
                if (this.slf4jLogger != null) {
                    Class<?> logClass = this.slf4jLogger.getClass();
                    for (Method m : logClass.getMethods()) {
                        Class<?>[] p = m.getParameterTypes();
                        if (m.getName().equals("info") && p.length == 2 && p[0] == String.class && p[1] == Object[].class) {
                            this.infoMethod = m;
                        } else if (m.getName().equals("warn") && p.length == 2 && p[0] == String.class && p[1] == Object[].class) {
                            this.warnMethod = m;
                        } else if (m.getName().equals("error") && p.length == 2 && p[0] == String.class && p[1] == Object[].class) {
                            this.errorMethod = m;
                        } else if (m.getName().equals("debug") && p.length == 1 && p[0] == String.class) {
                            this.debugMethod = m;
                        }
                    }
                }
            } catch (Throwable ignored) {
                this.slf4jLogger = null;
            }
        }
    }

    public static FluxLogger getLogger(String name) {
        return new FluxLogger(name);
    }

    public void debug(String msg, Object... args) {
        if (slf4jLogger != null && debugMethod != null) {
            try {
                debugMethod.invoke(slf4jLogger, format(msg, args));
                return;
            } catch (Throwable ignored) {}
        }
        // Silence debug in console by default
    }

    public void info(String msg, Object... args) {
        if (slf4jLogger != null && infoMethod != null) {
            try {
                infoMethod.invoke(slf4jLogger, msg, args);
                return;
            } catch (Throwable ignored) {}
        }
        System.out.println("[" + name + "] " + format(msg, args));
    }

    public void warn(String msg, Object... args) {
        if (slf4jLogger != null && warnMethod != null) {
            try {
                warnMethod.invoke(slf4jLogger, msg, args);
                return;
            } catch (Throwable ignored) {}
        }
        System.err.println("[" + name + "] [WARN] " + format(msg, args));
    }

    public void error(String msg, Object... args) {
        Throwable cause = null;
        if (args != null && args.length > 0 && args[args.length - 1] instanceof Throwable) {
            cause = (Throwable) args[args.length - 1];
        }
        if (slf4jLogger != null && errorMethod != null) {
            try {
                errorMethod.invoke(slf4jLogger, msg, args);
                return;
            } catch (Throwable ignored) {}
        }
        System.err.println("[" + name + "] [ERROR] " + format(msg, args));
        if (cause != null) {
            cause.printStackTrace();
        }
    }

    private static String format(String msg, Object... args) {
        if (args == null || args.length == 0 || msg == null) return msg;
        String result = msg;
        for (Object arg : args) {
            int idx = result.indexOf("{}");
            if (idx == -1) break;
            result = result.substring(0, idx) + String.valueOf(arg) + result.substring(idx + 2);
        }
        return result;
    }
}
