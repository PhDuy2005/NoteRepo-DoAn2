import java.security.Permission;

/** Offline rehearsal guard for JDK socket APIs; this is not an OS sandbox. */
@SuppressWarnings("removal")
public final class W11NetworkGuard extends SecurityManager {
    private final int proxy = port("w11.proxy.port");
    private final int database = port("w11.database.port");
    private Thread releasing;
    private boolean released;

    private static int port(String name) {
        int value = Integer.parseInt(System.getProperty(name, ""));
        if (value < 1 || value > 65535) throw new IllegalArgumentException(name);
        return value;
    }

    @Override public void checkConnect(String host, int port) {
        // Do not resolve arbitrary hostnames: name lookup may itself use the network.
        if (!"127.0.0.1".equals(host) || (port != -1 && port != proxy && port != database)) {
            throw new SecurityException("W11 offline rehearsal denied connection");
        }
    }

    @Override public void checkExec(String command) {
        throw new SecurityException("W11 offline rehearsal denied child process");
    }

    @Override public void checkPermission(Permission permission) {
        if (permission instanceof RuntimePermission && "setSecurityManager".equals(permission.getName())) {
            if (Thread.currentThread() == releasing) return;
            throw new SecurityException("W11 offline rehearsal guard cannot be replaced");
        }
    }

    /** Allow the owning test to restore Gradle state after all rehearsal work is drained. */
    public static void releaseAfterRehearsal() {
        Class<?> caller = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).getCallerClass();
        if (!"com.uit.se.doan2.edumate.W11ComparativeTest".equals(caller.getName())
                || !"1".equals(System.getenv("W11_INSTALL_REHEARSAL_GUARD"))
                || !(System.getSecurityManager() instanceof W11NetworkGuard guard)) {
            throw new SecurityException("W11 offline rehearsal cleanup denied");
        }
        synchronized (guard) {
            if (guard.released) throw new SecurityException("W11 offline rehearsal guard already released");
            guard.releasing = Thread.currentThread();
            try {
                System.setSecurityManager(null);
                guard.released = true;
            } finally {
                guard.releasing = null;
            }
        }
    }
}
