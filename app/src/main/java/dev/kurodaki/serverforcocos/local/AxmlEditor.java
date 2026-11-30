package dev.kurodaki.serverforcocos.local;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Minimal editor for Android binary XML (compiled AndroidManifest.xml).
 * Supports: replacing strings, changing attribute values (string / int) and dumping to text.
 * No external dependency, works on Android and on the JVM.
 */
public final class AxmlEditor {
    private static final int RES_STRING_POOL_TYPE = 0x0001;
    private static final int RES_XML_TYPE = 0x0003;
    private static final int RES_XML_START_ELEMENT_TYPE = 0x0102;
    private static final int RES_XML_END_ELEMENT_TYPE = 0x0103;
    private static final int UTF8_FLAG = 0x100;

    public static final int TYPE_REFERENCE = 0x01;
    public static final int TYPE_STRING = 0x03;
    public static final int TYPE_INT_DEC = 0x10;
    public static final int TYPE_INT_BOOLEAN = 0x12;
    public static final String ANDROID_NS = "http://schemas.android.com/apk/res/android";

    private final List<String> strings = new ArrayList<>();
    private boolean utf8;
    private int poolFlags;
    private byte[] styleData = new byte[0];
    private int styleCount;
    private int[] styleOffsets = new int[0];
    /** Everything after the string pool, kept as raw (little endian) bytes and patched in place. */
    private byte[] rest;

    public AxmlEditor(byte[] data) {
        ByteBuffer b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        if ((b.getShort(0) & 0xffff) != RES_XML_TYPE) throw new IllegalArgumentException("Not a binary XML file");
        int headerSize = b.getShort(2) & 0xffff;
        int pos = headerSize;
        if ((b.getShort(pos) & 0xffff) != RES_STRING_POOL_TYPE) throw new IllegalArgumentException("String pool expected");
        int poolHeader = b.getShort(pos + 2) & 0xffff;
        int poolSize = b.getInt(pos + 4);
        int count = b.getInt(pos + 8);
        styleCount = b.getInt(pos + 12);
        poolFlags = b.getInt(pos + 16);
        int stringsStart = b.getInt(pos + 20);
        int stylesStart = b.getInt(pos + 24);
        utf8 = (poolFlags & UTF8_FLAG) != 0;
        int offsetsAt = pos + poolHeader;
        for (int i = 0; i < count; i++) {
            int off = pos + stringsStart + b.getInt(offsetsAt + i * 4);
            strings.add(utf8 ? readUtf8(b, off) : readUtf16(b, off));
        }
        if (styleCount > 0) {
            styleOffsets = new int[styleCount];
            for (int i = 0; i < styleCount; i++) styleOffsets[i] = b.getInt(offsetsAt + count * 4 + i * 4);
            int end = pos + poolSize;
            styleData = new byte[end - (pos + stylesStart)];
            System.arraycopy(data, pos + stylesStart, styleData, 0, styleData.length);
        }
        int restStart = pos + poolSize;
        rest = new byte[data.length - restStart];
        System.arraycopy(data, restStart, rest, 0, rest.length);
    }

    // ------------------------------------------------------------------ strings
    public List<String> strings() { return strings; }

    public int addString(String s) { strings.add(s); return strings.size() - 1; }

    /** Replaces a substring in every string of the pool (like aapt's --rename-manifest-package). */
    public int replaceInStrings(String from, String to) {
        int n = 0;
        for (int i = 0; i < strings.size(); i++) {
            String s = strings.get(i);
            if (s.contains(from)) { strings.set(i, s.replace(from, to)); n++; }
        }
        return n;
    }

    private int indexOf(String s) { return strings.indexOf(s); }

    // ------------------------------------------------------------------ attributes
    public interface AttrVisitor { void visit(String element, String ns, String name, Attr attr); }

    /** A view on one attribute inside {@link #rest}. */
    public final class Attr {
        final int at;
        Attr(int at) { this.at = at; }
        ByteBuffer buf() { return ByteBuffer.wrap(rest).order(ByteOrder.LITTLE_ENDIAN); }
        public int type() { return rest[at + 15] & 0xff; }
        public int data() { return buf().getInt(at + 16); }
        public String stringValue() {
            int raw = buf().getInt(at + 8);
            return raw >= 0 && raw < strings.size() ? strings.get(raw) : (type() == TYPE_STRING ? strings.get(data()) : null);
        }
        public void setString(String value) {
            int idx = indexOf(value);
            if (idx < 0) idx = addString(value);
            ByteBuffer b = buf();
            b.putInt(at + 8, idx);
            b.putShort(at + 12, (short) 8);
            rest[at + 14] = 0;
            rest[at + 15] = (byte) TYPE_STRING;
            b.putInt(at + 16, idx);
        }
        public void setInt(int type, int value) {
            ByteBuffer b = buf();
            b.putInt(at + 8, -1);
            b.putShort(at + 12, (short) 8);
            rest[at + 14] = 0;
            rest[at + 15] = (byte) type;
            b.putInt(at + 16, value);
        }
    }

    public void forEachAttribute(AttrVisitor v) {
        ByteBuffer b = ByteBuffer.wrap(rest).order(ByteOrder.LITTLE_ENDIAN);
        int pos = 0;
        while (pos + 8 <= rest.length) {
            int type = b.getShort(pos) & 0xffff;
            int hsize = b.getShort(pos + 2) & 0xffff;
            int size = b.getInt(pos + 4);
            if (size <= 0) break;
            if (type == RES_XML_START_ELEMENT_TYPE) {
                int ext = pos + hsize;
                String element = str(b.getInt(ext + 4));
                int attrStart = b.getShort(ext + 8) & 0xffff;
                int attrSize = b.getShort(ext + 10) & 0xffff;
                int attrCount = b.getShort(ext + 12) & 0xffff;
                for (int i = 0; i < attrCount; i++) {
                    int a = ext + attrStart + i * attrSize;
                    v.visit(element, str(b.getInt(a)), str(b.getInt(a + 4)), new Attr(a));
                }
            }
            pos += size;
        }
    }

    /** Finds an attribute on the first element with that tag name. */
    public Attr find(String element, String name) {
        final Attr[] found = {null};
        forEachAttribute((el, ns, n, attr) -> {
            if (found[0] == null && el.equals(element) && n.equals(name)) found[0] = attr;
        });
        return found[0];
    }

    private String str(int idx) { return idx >= 0 && idx < strings.size() ? strings.get(idx) : null; }

    // ------------------------------------------------------------------ dump (debug / tests)
    public String dump() {
        StringBuilder sb = new StringBuilder();
        ByteBuffer b = ByteBuffer.wrap(rest).order(ByteOrder.LITTLE_ENDIAN);
        int pos = 0, depth = 0;
        while (pos + 8 <= rest.length) {
            int type = b.getShort(pos) & 0xffff;
            int hsize = b.getShort(pos + 2) & 0xffff;
            int size = b.getInt(pos + 4);
            if (size <= 0) break;
            if (type == RES_XML_START_ELEMENT_TYPE) {
                int ext = pos + hsize;
                for (int d = 0; d < depth; d++) sb.append("  ");
                sb.append('<').append(str(b.getInt(ext + 4)));
                int attrStart = b.getShort(ext + 8) & 0xffff, attrSize = b.getShort(ext + 10) & 0xffff, attrCount = b.getShort(ext + 12) & 0xffff;
                for (int i = 0; i < attrCount; i++) {
                    int a = ext + attrStart + i * attrSize;
                    Attr at = new Attr(a);
                    String val = at.type() == TYPE_STRING ? at.stringValue()
                        : at.type() == TYPE_REFERENCE ? String.format("@0x%08x", at.data()) : String.valueOf(at.data());
                    sb.append(' ').append(b.getInt(a) >= 0 ? "android:" : "").append(str(b.getInt(a + 4))).append("=\"").append(val).append('"');
                }
                sb.append(">\n");
                depth++;
            } else if (type == RES_XML_END_ELEMENT_TYPE) {
                depth = Math.max(0, depth - 1);
            }
            pos += size;
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ write
    public byte[] toBytes() {
        ByteArrayOutputStream sdata = new ByteArrayOutputStream();
        int[] offsets = new int[strings.size()];
        for (int i = 0; i < strings.size(); i++) {
            offsets[i] = sdata.size();
            byte[] enc = utf8 ? encUtf8(strings.get(i)) : encUtf16(strings.get(i));
            sdata.write(enc, 0, enc.length);
        }
        while (sdata.size() % 4 != 0) sdata.write(0);
        int header = 28;
        int stringsStart = header + 4 * strings.size() + 4 * styleCount;
        int stylesStart = styleCount > 0 ? stringsStart + sdata.size() : 0;
        int poolSize = stringsStart + sdata.size() + styleData.length;

        ByteBuffer pool = ByteBuffer.allocate(poolSize).order(ByteOrder.LITTLE_ENDIAN);
        pool.putShort((short) RES_STRING_POOL_TYPE).putShort((short) header).putInt(poolSize)
            .putInt(strings.size()).putInt(styleCount).putInt(poolFlags).putInt(stringsStart).putInt(stylesStart);
        for (int o : offsets) pool.putInt(o);
        for (int o : styleOffsets) pool.putInt(o);
        pool.put(sdata.toByteArray());
        pool.put(styleData);

        int total = 8 + poolSize + rest.length;
        ByteBuffer out = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN);
        out.putShort((short) RES_XML_TYPE).putShort((short) 8).putInt(total);
        out.put(pool.array());
        out.put(rest);
        return out.array();
    }

    // ------------------------------------------------------------------ string codecs
    private static String readUtf8(ByteBuffer b, int off) {
        int[] p = {off};
        readLen8(b, p);              // char count
        int bytes = readLen8(b, p);  // byte count
        byte[] tmp = new byte[bytes];
        for (int i = 0; i < bytes; i++) tmp[i] = b.get(p[0] + i);
        return new String(tmp, StandardCharsets.UTF_8);
    }

    private static int readLen8(ByteBuffer b, int[] p) {
        int v = b.get(p[0]++) & 0xff;
        if ((v & 0x80) != 0) v = ((v & 0x7f) << 8) | (b.get(p[0]++) & 0xff);
        return v;
    }

    private static String readUtf16(ByteBuffer b, int off) {
        int len = b.getShort(off) & 0xffff;
        int p = off + 2;
        if ((len & 0x8000) != 0) { len = ((len & 0x7fff) << 16) | (b.getShort(p) & 0xffff); p += 2; }
        char[] c = new char[len];
        for (int i = 0; i < len; i++) c[i] = b.getChar(p + i * 2);
        return new String(c);
    }

    private static byte[] encUtf8(String s) {
        byte[] bytes = s.getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        writeLen8(o, s.length());
        writeLen8(o, bytes.length);
        o.write(bytes, 0, bytes.length);
        o.write(0);
        return o.toByteArray();
    }

    private static void writeLen8(ByteArrayOutputStream o, int len) {
        if (len > 0x7f) { o.write(((len >> 8) & 0x7f) | 0x80); o.write(len & 0xff); } else o.write(len);
    }

    private static byte[] encUtf16(String s) {
        int len = s.length();
        ByteBuffer b = ByteBuffer.allocate((len > 0x7fff ? 4 : 2) + len * 2 + 2).order(ByteOrder.LITTLE_ENDIAN);
        if (len > 0x7fff) { b.putShort((short) (((len >> 16) & 0x7fff) | 0x8000)); b.putShort((short) (len & 0xffff)); }
        else b.putShort((short) len);
        for (int i = 0; i < len; i++) b.putChar(s.charAt(i));
        b.putShort((short) 0);
        return b.array();
    }
}
