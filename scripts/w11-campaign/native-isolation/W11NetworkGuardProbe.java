import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.channels.SocketChannel;

public final class W11NetworkGuardProbe {
    private static void connect(String host, int port, boolean nio, boolean allowed) throws Exception {
        boolean permitted = false;
        try {
            if (nio) {
                try (SocketChannel channel = SocketChannel.open()) {
                    channel.connect(new InetSocketAddress(host, port));
                }
            } else {
                try (Socket socket = new Socket(host, port)) { }
            }
            permitted = true;
        } catch (SecurityException expected) {
            if (allowed) throw expected;
        }
        if (permitted != allowed) throw new AssertionError(host + ":" + port + " nio=" + nio);
    }

    public static void main(String[] args) throws Exception {
        int proxy = Integer.parseInt(args[0]);
        int db = Integer.parseInt(args[1]);
        int blocked = Integer.parseInt(args[2]);
        for (boolean nio : new boolean[] {false, true}) {
            connect("127.0.0.1", proxy, nio, true);
            connect("127.0.0.1", db, nio, true);
            connect("127.0.0.1", blocked, nio, false);
            connect("192.0.2.1", proxy, nio, false);
        }
        try { System.setSecurityManager(null); throw new AssertionError("guard removed"); }
        catch (SecurityException expected) { }
        try { W11NetworkGuard.releaseAfterRehearsal(); throw new AssertionError("unauthorized cleanup"); }
        catch (SecurityException expected) { }
        try { Runtime.getRuntime().exec("cmd.exe"); throw new AssertionError("child allowed"); }
        catch (SecurityException expected) { }
        System.out.println("PASS JVM socket, NIO, guard replacement and child-process probes");
    }
}
