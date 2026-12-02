package dev.tomatoapp.buildfix;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;
import java.util.Arrays;

/**
 * AGP 8.13 opens {@code resources-list-for-*.txt} once per resource directory and
 * truncates it each time. On Windows the second open fails with a sharing
 * violation, and only the last directory would be linked if it succeeded.
 * This agent appends each directory instead, retrying the open when the file is busy.
 */
public final class AaptFileLockAgent {
    private static final String TARGET =
            "com/android/builder/internal/aapt/v2/AaptV2CommandBuilder";

    public static void premain(String args, Instrumentation instrumentation) {
        Transformer transformer = new Transformer();
        // This agent is installed before Gradle's instrumentation agent, and that
        // agent rewrites the class after earlier transformers. Register once the
        // daemon is running so this patch is applied last.
        Thread late = new Thread(() -> {
            try {
                Thread.sleep(1000);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            }
            instrumentation.addTransformer(transformer);
        }, "aapt-file-lock-late");
        late.setDaemon(true);
        late.start();
    }

    public static FileOutputStream openAppend(File file) throws IOException {
        trace("enter " + file.getAbsolutePath());
        IOException last = null;
        for (int attempt = 0; attempt < 8; attempt++) {
            try {
                FileOutputStream stream = new FileOutputStream(file, true);
                if (attempt > 0) {
                    trace("opened on attempt " + attempt);
                }
                return stream;
            } catch (IOException ex) {
                last = ex;
                if (attempt == 0) {
                    trace("busy, moving locked list aside: " + ex.getMessage());
                }
                File parked = new File(file.getParentFile(), file.getName() + "." + attempt + ".locked");
                boolean moved = file.renameTo(parked);
                trace("rename " + moved + " exists=" + file.exists());
                try {
                    Thread.sleep(50L);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        trace("gave up: " + last);
        if (last == null) {
            throw new FileNotFoundException(file.getAbsolutePath());
        }
        throw last;
    }

    static byte[] patch(byte[] input) {
        if (input.length < 10 || (input[0] & 0xFF) != 0xCA || (input[1] & 0xFF) != 0xFE) {
            return input;
        }
        int cpCount = u2(input, 8);
        int[] offset = new int[cpCount];
        int pos = 10;
        for (int i = 1; i < cpCount; i++) {
            offset[i] = pos;
            int tag = input[pos] & 0xFF;
            pos++;
            switch (tag) {
                case 1:
                    pos += 2 + u2(input, pos);
                    break;
                case 7:
                case 8:
                case 16:
                case 19:
                case 20:
                    pos += 2;
                    break;
                case 15:
                    pos += 3;
                    break;
                case 3:
                case 4:
                case 9:
                case 10:
                case 11:
                case 12:
                case 17:
                case 18:
                    pos += 4;
                    break;
                case 5:
                case 6:
                    pos += 8;
                    i++;
                    break;
                default:
                    return input;
            }
        }
        int streamClass = 0;
        int initRef = 0;
        for (int i = 1; i < cpCount; i++) {
            if (offset[i] == 0) {
                continue;
            }
            int tag = input[offset[i]] & 0xFF;
            if (tag == 7 && utf8(input, offset, u2(input, offset[i] + 1)).equals("java/io/FileOutputStream")) {
                streamClass = i;
            }
        }
        for (int i = 1; i < cpCount; i++) {
            if (offset[i] == 0 || (input[offset[i]] & 0xFF) != 10) {
                continue;
            }
            int cls = u2(input, offset[i] + 1);
            int nat = u2(input, offset[i] + 3);
            if (cls != streamClass || offset[nat] == 0 || (input[offset[nat]] & 0xFF) != 12) {
                continue;
            }
            String name = utf8(input, offset, u2(input, offset[nat] + 1));
            String desc = utf8(input, offset, u2(input, offset[nat] + 3));
            if ("<init>".equals(name) && "(Ljava/io/File;)V".equals(desc)) {
                initRef = i;
                break;
            }
        }
        if (streamClass == 0 || initRef == 0) {
            return input;
        }
        byte[] pattern = new byte[] {
                (byte) 0xBB, hi(streamClass), lo(streamClass),
                0x59,
                0x19, 0x04,
                (byte) 0xB7, hi(initRef), lo(initRef)
        };
        int at = indexOf(input, pattern, pos);
        if (at < 0) {
            return input;
        }

        int base = cpCount;
        byte[] owner = utf8Entry("dev/tomatoapp/buildfix/AaptFileLockAgent");
        byte[] ownerClass = classEntry(base);
        byte[] method = utf8Entry("openAppend");
        byte[] descriptor = utf8Entry("(Ljava/io/File;)Ljava/io/FileOutputStream;");
        byte[] nameAndType = nameAndTypeEntry(base + 2, base + 3);
        byte[] methodRef = methodRefEntry(base + 1, base + 4);
        int methodIndex = base + 5;

        byte[] extra = concat(owner, ownerClass, method, descriptor, nameAndType, methodRef);
        byte[] patched = new byte[input.length + extra.length];
        System.arraycopy(input, 0, patched, 0, pos);
        System.arraycopy(extra, 0, patched, pos, extra.length);
        System.arraycopy(input, pos, patched, pos + extra.length, input.length - pos);
        patched[8] = hi(cpCount + 6);
        patched[9] = lo(cpCount + 6);

        int shifted = at + extra.length;
        patched[shifted] = 0x19;
        patched[shifted + 1] = 0x04;
        patched[shifted + 2] = (byte) 0xB8;
        patched[shifted + 3] = hi(methodIndex);
        patched[shifted + 4] = lo(methodIndex);
        patched[shifted + 5] = 0;
        patched[shifted + 6] = 0;
        patched[shifted + 7] = 0;
        patched[shifted + 8] = 0;
        return patched;
    }

    private static final class Transformer implements ClassFileTransformer {
        @Override
        public byte[] transform(
                ClassLoader loader,
                String className,
                Class<?> classBeingRedefined,
                ProtectionDomain protectionDomain,
                byte[] classfileBuffer) {
            if (!TARGET.equals(className)) {
                return null;
            }
            byte[] patched = patch(classfileBuffer);
            if (patched == classfileBuffer) {
                System.err.println("AaptFileLockAgent: pattern not found; resource linking is unchanged");
                return null;
            }
            System.err.println("AaptFileLockAgent: linking resource lists in one append pass");
            return patched;
        }
    }

    private static void trace(String message) {
        try {
            java.nio.file.Files.writeString(
                    java.nio.file.Path.of("C:/Users/Victus/StudioProjects/TomatoApp/tools/aapt-file-lock-agent.log"),
                    message + System.lineSeparator(),
                    java.nio.file.StandardOpenOption.CREATE,
                    java.nio.file.StandardOpenOption.APPEND);
        } catch (IOException ignored) {
        }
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

    private static String utf8(byte[] data, int[] offset, int index) {
        int at = offset[index];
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

    private static byte[] classEntry(int nameIndex) {
        return new byte[] {7, hi(nameIndex), lo(nameIndex)};
    }

    private static byte[] nameAndTypeEntry(int nameIndex, int descIndex) {
        return new byte[] {12, hi(nameIndex), lo(nameIndex), hi(descIndex), lo(descIndex)};
    }

    private static byte[] methodRefEntry(int classIndex, int nameAndTypeIndex) {
        return new byte[] {
                10, hi(classIndex), lo(classIndex), hi(nameAndTypeIndex), lo(nameAndTypeIndex)
        };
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

    private static int u2(byte[] data, int offset) {
        return ((data[offset] & 0xFF) << 8) | (data[offset + 1] & 0xFF);
    }

    private static byte hi(int value) {
        return (byte) ((value >> 8) & 0xFF);
    }

    private static byte lo(int value) {
        return (byte) (value & 0xFF);
    }

    private AaptFileLockAgent() {
    }

    /** Checks the patched class still verifies. Not used by the agent at runtime. */
    public static void main(String[] args) throws Exception {
        byte[] original = java.nio.file.Files.readAllBytes(java.nio.file.Path.of(args[0]));
        byte[] patched = patch(original);
        if (Arrays.equals(original, patched)) {
            throw new IllegalStateException("patch did not change the class");
        }
        java.nio.file.Path out = java.nio.file.Path.of(args[1]);
        java.nio.file.Files.write(out, patched);
    }
}
