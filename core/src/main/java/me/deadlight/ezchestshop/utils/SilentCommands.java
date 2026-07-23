package me.deadlight.ezchestshop.utils;

import org.bukkit.Bukkit;

import java.lang.reflect.Proxy;

/**
 * Dispatches a console command while suppressing its INFO-level feedback in the
 * server log (e.g. the "Summoned new Block Display" line printed by /summon).
 *
 * <p>It uses the <b>real</b> console sender — a proxy sender cannot be turned
 * into a vanilla command listener by Paper, which is why the plain proxy
 * approach crashed — and installs a thread-local Log4j2 filter (once, via
 * reflection) that drops INFO log events only while this thread is dispatching.
 * There is no compile-time dependency on Log4j and no NMS; if any of it is
 * unavailable it silently falls back to a normal console dispatch (which works,
 * it just isn't silent).
 */
public final class SilentCommands {

    private SilentCommands() {}

    private static final ThreadLocal<Boolean> SUPPRESS = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static boolean installed = false;
    private static boolean installFailed = false;

    /** Run a console command with its INFO feedback kept out of the log. */
    public static void dispatch(String command) {
        boolean silent = install();
        if (silent) SUPPRESS.set(Boolean.TRUE);
        try {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
        } finally {
            if (silent) SUPPRESS.set(Boolean.FALSE);
        }
    }

    /** @return true if the log filter is installed and suppression will work. */
    private static synchronized boolean install() {
        if (installed) return true;
        if (installFailed) return false;
        try {
            ClassLoader cl = SilentCommands.class.getClassLoader();
            Class<?> logManager = Class.forName("org.apache.logging.log4j.LogManager");
            Object ctx = logManager.getMethod("getContext", boolean.class).invoke(null, false);

            Class<?> loggerContextClass = Class.forName("org.apache.logging.log4j.core.LoggerContext");
            Object config = loggerContextClass.getMethod("getConfiguration").invoke(ctx);
            Class<?> configClass = Class.forName("org.apache.logging.log4j.core.config.Configuration");
            Object rootLoggerConfig = configClass.getMethod("getRootLogger").invoke(config);

            final Class<?> filterClass = Class.forName("org.apache.logging.log4j.core.Filter");
            final Class<?> resultClass = Class.forName("org.apache.logging.log4j.core.Filter$Result");
            @SuppressWarnings({"unchecked", "rawtypes"})
            final Object DENY = Enum.valueOf((Class<Enum>) resultClass, "DENY");
            @SuppressWarnings({"unchecked", "rawtypes"})
            final Object NEUTRAL = Enum.valueOf((Class<Enum>) resultClass, "NEUTRAL");
            final Class<?> stateClass = Class.forName("org.apache.logging.log4j.core.LifeCycle$State");
            @SuppressWarnings({"unchecked", "rawtypes"})
            final Object STARTED = Enum.valueOf((Class<Enum>) stateClass, "STARTED");

            final Class<?> levelClass = Class.forName("org.apache.logging.log4j.Level");
            final Object INFO = levelClass.getField("INFO").get(null);
            final java.lang.reflect.Method intLevel = levelClass.getMethod("intLevel");
            final int infoInt = (int) intLevel.invoke(INFO);

            Object filterProxy = Proxy.newProxyInstance(cl, new Class[]{filterClass}, (proxy, method, args) -> {
                String name = method.getName();
                Class<?> ret = method.getReturnType();

                if (name.equals("filter")) {
                    if (!SUPPRESS.get()) return NEUTRAL;
                    Object level = null;
                    if (args != null) {
                        for (Object a : args) {
                            if (a != null && levelClass.isInstance(a)) { level = a; break; }
                        }
                        if (level == null && args.length == 1 && args[0] != null) {
                            try {
                                level = args[0].getClass().getMethod("getLevel").invoke(args[0]);
                            } catch (Throwable ignore) { /* not a LogEvent */ }
                        }
                    }
                    if (level != null && levelClass.isInstance(level)) {
                        int li = (int) intLevel.invoke(level);
                        // Higher intLevel = less severe (INFO=400, WARN=300, ERROR=200).
                        return li >= infoInt ? DENY : NEUTRAL;
                    }
                    return DENY;
                }
                if (ret == boolean.class) return name.equals("isStarted") ? Boolean.TRUE : Boolean.FALSE;
                if (ret == void.class) return null;
                if (resultClass.equals(ret)) return NEUTRAL;
                if (stateClass.equals(ret)) return STARTED;
                if (name.equals("toString")) return "EcsSilentFilter";
                if (name.equals("hashCode")) return System.identityHashCode(proxy);
                if (name.equals("equals")) return proxy == (args != null ? args[0] : null);
                return null;
            });

            Class<?> loggerConfigClass = Class.forName("org.apache.logging.log4j.core.config.LoggerConfig");
            loggerConfigClass.getMethod("addFilter", filterClass).invoke(rootLoggerConfig, filterProxy);
            loggerContextClass.getMethod("updateLoggers").invoke(ctx);

            installed = true;
            return true;
        } catch (Throwable t) {
            installFailed = true;
            return false;
        }
    }
}
