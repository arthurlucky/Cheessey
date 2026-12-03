package dev.xzyyysh.cheessey;

import android.util.Log;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.xzyyysh.cheessey.net.Http2Connection;

public final class CheesseyNet {

    public static final String TAG = "CheesseyNet";

    private static final boolean DEBUG = BuildConfig.DEBUG;

    private static final byte[] H2_PREFACE = "PRI * HTTP/2.0\r\n\r\nSM\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1);
    private static final int LOG_CHUNK = 3500;
    private static final int HEAD_LIMIT = 2048;
    private static final int BODY_PREVIEW = 512;
    private static final int CONNECTION_LIMIT = 64;

    private static final Map<Long, Connection> connections = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Connection> eldest) {
            return size() > CONNECTION_LIMIT;
        }
    };

    private static final Http2Connection.Sink sink = new Http2Connection.Sink() {
        @Override
        public void onHeaders(String host, boolean outbound, int streamId, List<String[]> headers) {
            if (bodies) {
                StringBuilder detail = new StringBuilder(outbound ? ">" : "<");
                for (String[] header : headers) {
                    detail.append('\n').append(header[0]).append(": ").append(header[1]);
                }
                emit(detail.toString());
            }
            emit(summary(host, outbound, streamId, headers));
        }

        @Override
        public void onData(String host, boolean outbound, int streamId, byte[] data, int offset, int length) {
            if (!bodies) {
                emit(prefix(outbound) + " " + host + " h2 data " + length + "B stream=" + streamId);
                return;
            }
            String text = readable(data, offset, length);
            emit(prefix(outbound) + " " + host + " h2 body " + length + "B stream=" + streamId + "\n"
                    + text.substring(0, Math.min(text.length(), BODY_PREVIEW)));
        }
    };

    private static volatile boolean available;
    private static volatile boolean bodies;

    static {
        try {
            System.loadLibrary("cheessey");
            available = true;
        } catch (Throwable throwable) {
            Log.w(TAG, "native library unavailable: " + throwable);
        }
    }

    private CheesseyNet() {
    }

    public static boolean start() {
        if (!available) {
            return false;
        }
        try {
            boolean started = nativeStart(CheesseyNet.class);
            if (DEBUG) {
                Log.i(TAG, "capture " + (started ? "started" : "not started"));
            }
            return started;
        } catch (Throwable throwable) {
            Log.e(TAG, "capture start failed", throwable);
            return false;
        }
    }

    public static void stop() {
        if (!available) {
            return;
        }
        try {
            nativeStop();
            if (DEBUG) {
                Log.i(TAG, "capture stopped");
            }
        } catch (Throwable throwable) {
            Log.e(TAG, "capture stop failed", throwable);
        }
    }

    public static boolean isActive() {
        return available && nativeActive();
    }

    public static void setBodies(boolean enabled) {
        bodies = enabled;
    }

    private static void onSslEvent(long ssl, String host, int direction, byte[] data, int length) {
        if (data == null || length <= 0) {
            return;
        }
        String label = host == null || host.isEmpty() ? "?" : host;
        boolean outbound = direction == 1;
        Connection connection = connectionOf(ssl);
        synchronized (connection) {
            connection.consume(label, outbound, data, length);
        }
    }

    private static Connection connectionOf(long ssl) {
        synchronized (connections) {
            Connection connection = connections.get(ssl);
            if (connection == null) {
                connection = new Connection();
                connections.put(ssl, connection);
            }
            return connection;
        }
    }

    private static String prefix(boolean outbound) {
        return outbound ? ">" : "<";
    }

    private static String summary(String host, boolean outbound, int streamId, List<String[]> headers) {
        String method = null;
        String path = null;
        String status = null;
        StringBuilder extra = new StringBuilder();
        for (String[] header : headers) {
            String name = header[0];
            String value = header[1];
            if (":method".equals(name)) {
                method = value;
            } else if (":path".equals(name)) {
                path = value;
            } else if (":status".equals(name)) {
                status = value;
            } else if ("content-type".equals(name) || "content-length".equals(name)
                    || "content-encoding".equals(name) || ":authority".equals(name)) {
                extra.append(' ').append(name).append('=').append(value);
            }
        }
        StringBuilder line = new StringBuilder(prefix(outbound)).append(' ').append(host).append(" h2 ");
        if (outbound) {
            line.append(method == null ? "?" : method).append(' ').append(path == null ? "?" : path);
        } else {
            line.append("status=").append(status == null ? "?" : status);
        }
        line.append(" stream=").append(streamId).append(extra);
        return line.toString();
    }

    private static String readable(byte[] data, int offset, int length) {
        int limit = Math.min(data.length - offset, length);
        if (printable(data, offset, limit)) {
            return new String(data, offset, limit, StandardCharsets.ISO_8859_1);
        }
        StringBuilder hex = new StringBuilder();
        for (int index = 0; index < Math.min(limit, BODY_PREVIEW); index++) {
            hex.append(String.format("%02x", data[offset + index] & 0xFF));
            if ((index + 1) % 32 == 0) {
                hex.append('\n');
            }
        }
        return hex.toString();
    }

    private static boolean printable(byte[] data, int offset, int limit) {
        if (limit <= 0) {
            return false;
        }
        int sample = Math.min(limit, 512);
        int ok = 0;
        for (int index = 0; index < sample; index++) {
            int value = data[offset + index] & 0xFF;
            if (value == 0x09 || value == 0x0A || value == 0x0D || (value >= 0x20 && value < 0x7F)) {
                ok++;
            }
        }
        return ok * 100 / sample >= 85;
    }

    private static void emit(String message) {
        if (!DEBUG) {
            return;
        }
        int total = message.length();
        if (total <= LOG_CHUNK) {
            Log.i(TAG, message);
            return;
        }
        int offset = 0;
        while (offset < total) {
            int end = Math.min(total, offset + LOG_CHUNK);
            Log.i(TAG, message.substring(offset, end));
            offset = end;
        }
    }

    private static final class Connection {

        private final Http2Connection http2 = new Http2Connection();
        private final Head outbound = new Head(true);
        private final Head inbound = new Head(false);
        private boolean multiplexed;

        void consume(String host, boolean outbound, byte[] data, int length) {
            if (!multiplexed && outbound && prefaceOffset(data, length) > 0) {
                multiplexed = true;
            }
            if (multiplexed) {
                int offset = outbound ? prefaceOffset(data, length) : 0;
                if (length > offset) {
                    http2.feed(host, outbound, data, offset, length - offset, sink);
                }
                return;
            }
            (outbound ? this.outbound : inbound).consume(host, data, length);
        }

        private static int prefaceOffset(byte[] data, int length) {
            if (length < H2_PREFACE.length) {
                return 0;
            }
            for (int index = 0; index < H2_PREFACE.length; index++) {
                if (data[index] != H2_PREFACE[index]) {
                    return 0;
                }
            }
            return H2_PREFACE.length;
        }
    }

    private static final class Head {

        private final boolean outbound;
        private final StringBuilder buffer = new StringBuilder();
        private boolean identified;

        Head(boolean outbound) {
            this.outbound = outbound;
        }

        void consume(String host, byte[] data, int length) {
            int size = Math.min(data.length, length);
            if (identified) {
                if (bodies) {
                    String text = readable(data, 0, length);
                    emit(prefix(outbound) + " " + host + " body " + length + "B\n"
                            + text.substring(0, Math.min(text.length(), BODY_PREVIEW)));
                }
                return;
            }
            if (!printable(data, 0, size)) {
                if (buffer.length() == 0) {
                    identified = true;
                    emit(prefix(outbound) + " " + host + " " + length + "B binary");
                }
                return;
            }
            buffer.append(new String(data, 0, size, StandardCharsets.ISO_8859_1));
            int breakIndex = buffer.indexOf("\n");
            if (breakIndex < 0 && buffer.length() < HEAD_LIMIT) {
                return;
            }
            identified = true;
            String first = buffer.substring(0, breakIndex < 0 ? Math.min(buffer.length(), HEAD_LIMIT) : breakIndex).trim();
            buffer.setLength(0);
            emit(prefix(outbound) + " " + host + " " + first);
        }
    }

    private static native boolean nativeStart(Class<?> receiver);

    private static native void nativeStop();

    private static native boolean nativeActive();
}
