import java.nio.file.Files;
import java.nio.file.Path;

/** Patches AGP's resource-list writer to append, so Windows can link the app. */
public final class PatchBuilderMain {
    public static void main(String[] args) throws Exception {
        byte[] original = Files.readAllBytes(Path.of(args[0]));
        byte[] patched = patch(original);
        Files.write(Path.of(args[1]), patched);
    }

    static byte[] patch(byte[] input) {
        int cpCount = u2(input, 8);
        int[] offset = new int[cpCount];
        int pos = 10;
        for (int i = 1; i < cpCount; i++) {
            offset[i] = pos;
            int tag = input[pos] & 0xFF;
            pos++;
            switch (tag) {
                case 1 -> pos += 2 + u2(input, pos);
                case 7, 8, 16, 19, 20 -> pos += 2;
                case 15 -> pos += 3;
                case 3, 4, 9, 10, 11, 12, 17, 18 -> pos += 4;
                case 5, 6 -> {
                    pos += 8;
                    i++;
                }
                default -> throw new IllegalStateException("bad tag " + tag);
            }
        }
        int cpEnd = pos;
        int streamClass = 0;
        int initName = 0;
        int codeName = 0;
        for (int i = 1; i < cpCount; i++) {
            if (offset[i] == 0 || (input[offset[i]] & 0xFF) != 1) {
                continue;
            }
            String value = utf8(input, offset[i]);
            if ("java/io/FileOutputStream".equals(value)) {
                for (int c = 1; c < cpCount; c++) {
                    if (offset[c] != 0 && (input[offset[c]] & 0xFF) == 7 && u2(input, offset[c] + 1) == i) {
                        streamClass = c;
                    }
                }
            } else if ("<init>".equals(value)) {
                initName = i;
            } else if ("Code".equals(value)) {
                codeName = i;
            }
        }
        if (streamClass == 0 || initName == 0 || codeName == 0) {
            throw new IllegalStateException("missing pool entries");
        }
        int thisClass = u2(input, cpEnd + 2);

        int base = cpCount;
        int descInit = base;
        int nameOpen = base + 1;
        int descOpen = base + 2;
        int natInit = base + 3;
        int refInit = base + 4;
        int natOpen = base + 5;
        int refOpen = base + 6;
        byte[] extra = concat(
                utf8Entry("(Ljava/io/File;Z)V"),
                utf8Entry("openAppend"),
                utf8Entry("(Ljava/io/File;)Ljava/io/FileOutputStream;"),
                nameAndType(initName, descInit),
                methodRef(streamClass, natInit),
                nameAndType(nameOpen, descOpen),
                methodRef(thisClass, natOpen));

        byte[] withPool = new byte[input.length + extra.length];
        System.arraycopy(input, 0, withPool, 0, cpEnd);
        System.arraycopy(extra, 0, withPool, cpEnd, extra.length);
        System.arraycopy(input, cpEnd, withPool, cpEnd + extra.length, input.length - cpEnd);
        withPool[8] = hi(cpCount + 7);
        withPool[9] = lo(cpCount + 7);

        byte[] pattern = new byte[] {
                (byte) 0xBB, hi(streamClass), lo(streamClass),
                0x59, 0x19, 0x04,
                (byte) 0xB7, 0x01, 0x0C
        };
        // The invokespecial index is resolved below from the original pool, not hardcoded.
        int initRef = findInitRef(input, offset, cpCount, streamClass, initName);
        pattern[7] = hi(initRef);
        pattern[8] = lo(initRef);
        int at = indexOf(withPool, pattern, cpEnd + extra.length);
        if (at < 0) {
            throw new IllegalStateException("open sequence not found");
        }
        withPool[at] = 0x19;
        withPool[at + 1] = 0x04;
        withPool[at + 2] = (byte) 0xB8;
        withPool[at + 3] = hi(refOpen);
        withPool[at + 4] = lo(refOpen);
        withPool[at + 5] = 0;
        withPool[at + 6] = 0;
        withPool[at + 7] = 0;
        withPool[at + 8] = 0;

        int cursor = cpEnd + extra.length + 8; // access, this, super, interfaces count
        cursor += u2(withPool, cursor - 2) * 2;
        int fieldCount = u2(withPool, cursor);
        cursor += 2;
        for (int f = 0; f < fieldCount; f++) {
            cursor += 6;
            int attrCount = u2(withPool, cursor);
            cursor += 2;
            for (int a = 0; a < attrCount; a++) {
                cursor += 6 + u4(withPool, cursor + 2);
            }
        }
        int methodsCountAt = cursor;
        int methodCount = u2(withPool, methodsCountAt);
        cursor += 2;
        for (int m = 0; m < methodCount; m++) {
            cursor += 6;
            int attrCount = u2(withPool, cursor);
            cursor += 2;
            for (int a = 0; a < attrCount; a++) {
                cursor += 6 + u4(withPool, cursor + 2);
            }
        }
        byte[] method = method(nameOpen, descOpen, codeName, streamClass, refInit);
        byte[] out = new byte[withPool.length + method.length];
        System.arraycopy(withPool, 0, out, 0, cursor);
        System.arraycopy(method, 0, out, cursor, method.length);
        System.arraycopy(withPool, cursor, out, cursor + method.length, withPool.length - cursor);
        out[methodsCountAt] = hi(methodCount + 1);
        out[methodsCountAt + 1] = lo(methodCount + 1);
        return out;
    }

    private static int findInitRef(byte[] input, int[] offset, int cpCount, int streamClass, int initName) {
        for (int i = 1; i < cpCount; i++) {
            if (offset[i] == 0 || (input[offset[i]] & 0xFF) != 10) {
                continue;
            }
            if (u2(input, offset[i] + 1) != streamClass) {
                continue;
            }
            int nat = u2(input, offset[i] + 3);
            if ((input[offset[nat]] & 0xFF) == 12 && u2(input, offset[nat] + 1) == initName) {
                String desc = utf8(input, offset[u2(input, offset[nat] + 3)]);
                if ("(Ljava/io/File;)V".equals(desc)) {
                    return i;
                }
            }
        }
        throw new IllegalStateException("FileOutputStream init ref missing");
    }

    private static byte[] method(int name, int desc, int codeName, int streamClass, int initRef) {
        byte[] code = new byte[] {
                0x2A,
                (byte) 0xBB, hi(streamClass), lo(streamClass),
                0x59,
                0x2A,
                0x04,
                (byte) 0xB7, hi(initRef), lo(initRef),
                (byte) 0xB0
        };
        byte[] body = new byte[18 + code.length];
        int p = 0;
        body[p++] = hi(codeName);
        body[p++] = lo(codeName);
        int attrLen = 2 + 2 + 4 + code.length + 2 + 2;
        body[p++] = (byte) (attrLen >> 24);
        body[p++] = (byte) (attrLen >> 16);
        body[p++] = (byte) (attrLen >> 8);
        body[p++] = (byte) attrLen;
        body[p++] = 0;
        body[p++] = 4; // max stack
        body[p++] = 0;
        body[p++] = 1; // max locals
        body[p++] = 0;
        body[p++] = 0;
        body[p++] = 0;
        body[p++] = (byte) code.length;
        System.arraycopy(code, 0, body, p, code.length);
        p += code.length;
        // exception table length and code attributes count stay zero
        byte[] info = new byte[8 + body.length];
        info[0] = 0;
        info[1] = 0x09; // public static
        info[2] = hi(name);
        info[3] = lo(name);
        info[4] = hi(desc);
        info[5] = lo(desc);
        info[6] = 0;
        info[7] = 1;
        System.arraycopy(body, 0, info, 8, body.length);
        return info;
    }

    private static String utf8(byte[] data, int at) {
        int len = u2(data, at + 1);
        return new String(data, at + 3, len);
    }

    private static byte[] utf8Entry(String value) {
        byte[] bytes = value.getBytes();
        byte[] entry = new byte[3 + bytes.length];
        entry[0] = 1;
        entry[1] = hi(bytes.length);
        entry[2] = lo(bytes.length);
        System.arraycopy(bytes, 0, entry, 3, bytes.length);
        return entry;
    }

    private static byte[] nameAndType(int name, int desc) {
        return new byte[] {12, hi(name), lo(name), hi(desc), lo(desc)};
    }

    private static byte[] methodRef(int type, int nat) {
        return new byte[] {10, hi(type), lo(type), hi(nat), lo(nat)};
    }

    private static byte[] concat(byte[]... parts) {
        int size = 0;
        for (byte[] part : parts) {
            size += part.length;
        }
        byte[] out = new byte[size];
        int at = 0;
        for (byte[] part : parts) {
            System.arraycopy(part, 0, out, at, part.length);
            at += part.length;
        }
        return out;
    }

    private static int indexOf(byte[] data, byte[] pattern, int from) {
        outer:
        for (int i = from; i <= data.length - pattern.length; i++) {
            for (int j = 0; j < pattern.length; j++) {
                if (data[i + j] != pattern[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }

    private static int u2(byte[] data, int offset) {
        return ((data[offset] & 0xFF) << 8) | (data[offset + 1] & 0xFF);
    }

    private static int u4(byte[] data, int offset) {
        return ((data[offset] & 0xFF) << 24)
                | ((data[offset + 1] & 0xFF) << 16)
                | ((data[offset + 2] & 0xFF) << 8)
                | (data[offset + 3] & 0xFF);
    }

    private static byte hi(int value) {
        return (byte) ((value >> 8) & 0xFF);
    }

    private static byte lo(int value) {
        return (byte) (value & 0xFF);
    }
}
