package dev.xzyyysh.chessengine.engine;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ChessyProto {

    private static final int WIRE_VARINT = 0;
    private static final int WIRE_64 = 1;
    private static final int WIRE_BYTES = 2;
    private static final int WIRE_32 = 5;

    public static final class Writer {

        private final ByteArrayOutputStream out = new ByteArrayOutputStream();

        public Writer int32(int field, int value) {
            if (value == 0) {
                return this;
            }
            return varint64(field, value);
        }

        public Writer sint32(int field, int value) {
            if (value == 0) {
                return this;
            }
            return varint64(field, (value << 1) ^ (value >> 31));
        }

        public Writer int64(int field, long value) {
            if (value == 0L) {
                return this;
            }
            return varint64(field, value);
        }

        public Writer bool(int field, boolean value) {
            if (!value) {
                return this;
            }
            return varint64(field, 1L);
        }

        public Writer string(int field, String value) {
            if (value == null || value.isEmpty()) {
                return this;
            }
            byte[] bytes = value.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            return message(field, bytes);
        }

        public Writer message(int field, byte[] payload) {
            if (payload == null || payload.length == 0) {
                return this;
            }
            out.write((field << 3) | WIRE_BYTES);
            varint(payload.length);
            out.write(payload, 0, payload.length);
            return this;
        }

        public Writer message(int field, Writer writer) {
            return message(field, writer.toByteArray());
        }

        public byte[] toByteArray() {
            return out.toByteArray();
        }

        private Writer varint64(int field, long value) {
            out.write((field << 3) | WIRE_VARINT);
            varint(value);
            return this;
        }

        private void varint(long value) {
            long remaining = value;
            while (true) {
                int current = (int) (remaining & 0x7f);
                remaining >>>= 7;
                if (remaining == 0) {
                    out.write(current);
                    return;
                }
                out.write(current | 0x80);
            }
        }
    }

    public static final class Field {

        public final int number;
        public final int wire;
        public final long varint;
        public final byte[] bytes;

        private Field(int number, int wire, long varint, byte[] bytes) {
            this.number = number;
            this.wire = wire;
            this.varint = varint;
            this.bytes = bytes;
        }

        public Message message() {
            return bytes == null ? Message.EMPTY : Message.parse(bytes);
        }
    }

    public static final class Message {

        public static final Message EMPTY = new Message(new LinkedHashMap<>());

        private final Map<Integer, List<Field>> fields;

        private Message(Map<Integer, List<Field>> fields) {
            this.fields = fields;
        }

        public static Message parse(byte[] data) {
            Map<Integer, List<Field>> parsed = new LinkedHashMap<>();
            int index = 0;
            int size = data == null ? 0 : data.length;
            while (index < size) {
                long key = 0L;
                int shift = 0;
                while (index < size) {
                    int current = data[index++] & 0xff;
                    key |= (long) (current & 0x7f) << shift;
                    shift += 7;
                    if ((current & 0x80) == 0) {
                        break;
                    }
                }
                int number = (int) (key >>> 3);
                int wire = (int) (key & 0x07);
                Field field;
                if (wire == WIRE_VARINT) {
                    long value = 0L;
                    int offset = 0;
                    while (index < size) {
                        int current = data[index++] & 0xff;
                        value |= (long) (current & 0x7f) << offset;
                        offset += 7;
                        if ((current & 0x80) == 0) {
                            break;
                        }
                    }
                    field = new Field(number, wire, value, null);
                } else if (wire == WIRE_BYTES) {
                    int length = 0;
                    int offset = 0;
                    while (index < size) {
                        int current = data[index++] & 0xff;
                        length |= (current & 0x7f) << offset;
                        offset += 7;
                        if ((current & 0x80) == 0) {
                            break;
                        }
                    }
                    if (length < 0 || index + length > size) {
                        break;
                    }
                    byte[] chunk = new byte[length];
                    System.arraycopy(data, index, chunk, 0, length);
                    index += length;
                    field = new Field(number, wire, 0L, chunk);
                } else if (wire == WIRE_32) {
                    index += 4;
                    continue;
                } else if (wire == WIRE_64) {
                    index += 8;
                    continue;
                } else {
                    break;
                }
                parsed.computeIfAbsent(number, key1 -> new ArrayList<>()).add(field);
            }
            return new Message(parsed);
        }

        public boolean has(int number) {
            return fields.containsKey(number);
        }

        public int int32(int number, int fallback) {
            List<Field> values = fields.get(number);
            if (values == null || values.isEmpty()) {
                return fallback;
            }
            return (int) values.get(0).varint;
        }

        public int sint32(int number, int fallback) {
            List<Field> values = fields.get(number);
            if (values == null || values.isEmpty()) {
                return fallback;
            }
            int raw = (int) values.get(0).varint;
            return (raw >>> 1) ^ -(raw & 1);
        }

        public long int64(int number, long fallback) {
            List<Field> values = fields.get(number);
            if (values == null || values.isEmpty()) {
                return fallback;
            }
            return values.get(0).varint;
        }

        public boolean bool(int number) {
            List<Field> values = fields.get(number);
            return values != null && !values.isEmpty() && values.get(0).varint != 0L;
        }

        public String string(int number) {
            List<Field> values = fields.get(number);
            if (values == null || values.isEmpty() || values.get(0).bytes == null) {
                return null;
            }
            return new String(values.get(0).bytes, java.nio.charset.StandardCharsets.UTF_8);
        }

        public Message message(int number) {
            List<Field> values = fields.get(number);
            if (values == null || values.isEmpty()) {
                return EMPTY;
            }
            return values.get(0).message();
        }

        public List<Message> messages(int number) {
            List<Field> values = fields.get(number);
            if (values == null || values.isEmpty()) {
                return new ArrayList<>();
            }
            List<Message> result = new ArrayList<>(values.size());
            for (Field field : values) {
                result.add(field.message());
            }
            return result;
        }
    }
}
