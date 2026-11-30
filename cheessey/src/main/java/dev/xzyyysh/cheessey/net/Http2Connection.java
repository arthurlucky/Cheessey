package dev.xzyyysh.cheessey.net;

import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class Http2Connection {

    public interface Sink {
        void onHeaders(String host, boolean outbound, int streamId, List<String[]> headers);

        void onData(String host, boolean outbound, int streamId, byte[] data, int offset, int length);
    }

    private static final int TYPE_DATA = 0x0;
    private static final int TYPE_HEADERS = 0x1;
    private static final int TYPE_CONTINUATION = 0x9;
    private static final int FLAG_END_HEADERS = 0x4;
    private static final int FLAG_PADDED = 0x8;
    private static final int FLAG_PRIORITY = 0x20;
    private static final int FRAME_HEADER = 9;

    private final Hpack inbound = new Hpack();
    private final Hpack outbound = new Hpack();
    private final ByteArrayOutputStream inboundPending = new ByteArrayOutputStream();
    private final ByteArrayOutputStream outboundPending = new ByteArrayOutputStream();
    private final Map<Integer, ByteArrayOutputStream> inboundBlocks = new HashMap<>();
    private final Map<Integer, ByteArrayOutputStream> outboundBlocks = new HashMap<>();

    public void feed(String host, boolean outbound, byte[] data, int offset, int length, Sink sink) {
        ByteArrayOutputStream pending = outbound ? outboundPending : inboundPending;
        pending.write(data, offset, length);
        byte[] bytes = pending.toByteArray();
        int cursor = 0;
        while (bytes.length - cursor >= FRAME_HEADER) {
            int frameLength = ((bytes[cursor] & 0xFF) << 16) | ((bytes[cursor + 1] & 0xFF) << 8) | (bytes[cursor + 2] & 0xFF);
            int type = bytes[cursor + 3] & 0xFF;
            int flags = bytes[cursor + 4] & 0xFF;
            int streamId = ((bytes[cursor + 5] & 0x7F) << 24) | ((bytes[cursor + 6] & 0xFF) << 16)
                    | ((bytes[cursor + 7] & 0xFF) << 8) | (bytes[cursor + 8] & 0xFF);
            if (bytes.length - cursor - FRAME_HEADER < frameLength) {
                break;
            }
            handle(host, outbound, type, flags, streamId, bytes, cursor + FRAME_HEADER, frameLength, sink);
            cursor += FRAME_HEADER + frameLength;
        }
        pending.reset();
        if (cursor < bytes.length) {
            pending.write(bytes, cursor, bytes.length - cursor);
        }
    }

    private void handle(String host, boolean outbound, int type, int flags, int streamId,
                        byte[] bytes, int payload, int frameLength, Sink sink) {
        int start = payload;
        int end = payload + frameLength;
        if ((flags & FLAG_PADDED) != 0 && frameLength > 0) {
            int padding = bytes[start] & 0xFF;
            start += 1;
            end = Math.max(start, end - padding);
        }
        if (type == TYPE_DATA) {
            if (end > start) {
                sink.onData(host, outbound, streamId, bytes, start, end - start);
            }
            return;
        }
        if (type == TYPE_HEADERS) {
            if ((flags & FLAG_PRIORITY) != 0) {
                start += 5;
            }
            if (start > end) {
                return;
            }
            collect(host, outbound, streamId, flags, bytes, start, end - start, sink);
            return;
        }
        if (type == TYPE_CONTINUATION) {
            collect(host, outbound, streamId, flags, bytes, start, end - start, sink);
        }
    }

    private void collect(String host, boolean outbound, int streamId, int flags,
                         byte[] bytes, int offset, int length, Sink sink) {
        Map<Integer, ByteArrayOutputStream> blocks = outbound ? outboundBlocks : inboundBlocks;
        ByteArrayOutputStream block = blocks.get(streamId);
        if (block == null) {
            block = new ByteArrayOutputStream();
            blocks.put(streamId, block);
        }
        block.write(bytes, offset, length);
        if ((flags & FLAG_END_HEADERS) == 0) {
            return;
        }
        blocks.remove(streamId);
        byte[] raw = block.toByteArray();
        Hpack hpack = outbound ? this.outbound : inbound;
        List<String[]> headers = hpack.decode(raw, 0, raw.length);
        sink.onHeaders(host, outbound, streamId, headers);
    }
}
