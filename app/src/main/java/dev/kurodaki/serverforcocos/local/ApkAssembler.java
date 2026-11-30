package dev.kurodaki.serverforcocos.local;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Builds a game APK from the prebuilt Cocos2d-x template APK:
 * replaces the native library, the assets and the icon, patches the binary manifest
 * (package, label, version, orientation) and writes a zip-aligned, UNSIGNED apk.
 * Signing is done afterwards with apksig.
 */
public final class ApkAssembler {

    public static final class Options {
        public String packageName;
        public String label;
        public int versionCode = 1;
        public String versionName = "1.0";
        public String orientation = "landscape";
        public boolean debuggable = false;
        public File nativeLib;              // libMyGame.so
        public String abi = "arm64-v8a";
        public File assetsDir;              // project Resources/
        public byte[] icon;                 // optional PNG
        public List<File> extraLibs = new ArrayList<>();
    }

    private static final String LIB_NAME = "libMyGame.so";

    public static int orientationValue(String o) {
        switch (o == null ? "" : o) {
            case "portrait": return 1;
            case "sensor": return 4;
            case "sensorLandscape": return 6;
            case "sensorPortrait": return 7;
            case "fullSensor": return 10;
            case "landscape":
            default: return 0;
        }
    }

    /** Returns the template's original package name. */
    public static String patchManifest(AxmlEditor ax, Options o) {
        AxmlEditor.Attr pkgAttr = ax.find("manifest", "package");
        String oldPkg = pkgAttr.stringValue();
        final String newPkg = o.packageName;
        pkgAttr.setString(newPkg);
        ax.forEachAttribute((el, ns, name, attr) -> {
            if (attr.type() != AxmlEditor.TYPE_STRING) return;
            String v = attr.stringValue();
            if (v == null || !v.contains(oldPkg) || "package".equals(name)) return;
            boolean isClassName = "name".equals(name) && (el.equals("activity") || el.equals("activity-alias")
                || el.equals("service") || el.equals("receiver") || el.equals("provider") || el.equals("application"));
            if (!isClassName) attr.setString(v.replace(oldPkg, newPkg));
        });
        AxmlEditor.Attr vc = ax.find("manifest", "versionCode");
        if (vc != null) vc.setInt(AxmlEditor.TYPE_INT_DEC, o.versionCode);
        AxmlEditor.Attr vn = ax.find("manifest", "versionName");
        if (vn != null) vn.setString(o.versionName);
        AxmlEditor.Attr appLabel = ax.find("application", "label");
        if (appLabel != null) appLabel.setString(o.label);
        AxmlEditor.Attr actLabel = ax.find("activity", "label");
        if (actLabel != null) actLabel.setString(o.label);
        AxmlEditor.Attr orient = ax.find("activity", "screenOrientation");
        if (orient != null) orient.setInt(AxmlEditor.TYPE_INT_DEC, orientationValue(o.orientation));
        AxmlEditor.Attr dbg = ax.find("application", "debuggable");
        if (dbg != null) dbg.setInt(AxmlEditor.TYPE_INT_BOOLEAN, o.debuggable ? -1 : 0);
        return oldPkg;
    }

    public static void assemble(File template, File out, Options o) throws IOException {
        Map<String, byte[]> stored = new LinkedHashMap<>();   // name -> data (kept uncompressed)
        Map<String, byte[]> deflated = new LinkedHashMap<>(); // name -> data (compressed)

        try (ZipFile zf = new ZipFile(template)) {
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                String n = e.getName();
                if (e.isDirectory()) continue;
                if (n.startsWith("META-INF/") && (n.endsWith(".SF") || n.endsWith(".RSA") || n.endsWith(".DSA")
                    || n.endsWith(".EC") || n.equals("META-INF/MANIFEST.MF") || n.startsWith("META-INF/com/android/build/gradle/"))) continue;
                if (n.startsWith("lib/")) continue;           // native libs are replaced
                if (n.startsWith("assets/")) continue;        // assets come from the project
                byte[] data = readAll(zf.getInputStream(e));
                if (n.equals("AndroidManifest.xml")) {
                    AxmlEditor ax = new AxmlEditor(data);
                    patchManifest(ax, o);
                    data = ax.toBytes();
                } else if (o.icon != null && n.startsWith("res/mipmap") && n.contains("ic_launcher") && n.endsWith(".png")) {
                    data = o.icon;
                }
                if (e.getMethod() == ZipEntry.STORED || n.equals("resources.arsc")) stored.put(n, data);
                else deflated.put(n, data);
            }
        }
        deflated.put("lib/" + o.abi + "/" + LIB_NAME, readFile(o.nativeLib));
        for (File f : o.extraLibs) deflated.put("lib/" + o.abi + "/" + f.getName(), readFile(f));
        if (o.assetsDir != null && o.assetsDir.isDirectory()) addAssets(o.assetsDir, "assets/", stored, deflated);

        try (ZipWriter zw = new ZipWriter(new FileOutputStream(out))) {
            // AndroidManifest first, like aapt
            if (deflated.containsKey("AndroidManifest.xml")) zw.add("AndroidManifest.xml", deflated.remove("AndroidManifest.xml"), true);
            if (stored.containsKey("AndroidManifest.xml")) zw.add("AndroidManifest.xml", stored.remove("AndroidManifest.xml"), false);
            for (Map.Entry<String, byte[]> e : stored.entrySet()) zw.add(e.getKey(), e.getValue(), false);
            for (Map.Entry<String, byte[]> e : deflated.entrySet()) zw.add(e.getKey(), e.getValue(), true);
        }
    }

    private static final String[] NO_COMPRESS = {".png", ".jpg", ".jpeg", ".gif", ".webp", ".mp3", ".ogg", ".wav", ".m4a", ".mp4", ".zip", ".ttf"};

    private static void addAssets(File dir, String prefix, Map<String, byte[]> stored, Map<String, byte[]> deflated) throws IOException {
        File[] files = dir.listFiles();
        if (files == null) return;
        java.util.Arrays.sort(files);
        for (File f : files) {
            if (f.getName().startsWith(".")) continue;
            String name = prefix + f.getName();
            if (f.isDirectory()) { addAssets(f, name + "/", stored, deflated); continue; }
            boolean store = false;
            String lower = f.getName().toLowerCase();
            for (String ext : NO_COMPRESS) if (lower.endsWith(ext)) { store = true; break; }
            (store ? stored : deflated).put(name, readFile(f));
        }
    }

    static byte[] readFile(File f) throws IOException {
        try (InputStream in = new java.io.FileInputStream(f)) { return readAll(in); }
    }

    static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
        in.close();
        return o.toByteArray();
    }

    // ------------------------------------------------------------------ zip writer with alignment
    /** Writes a standard zip; stored entries are aligned (4 bytes, 4096 for .so) like zipalign -p. */
    static final class ZipWriter implements AutoCloseable {
        private final OutputStream out;
        private long offset = 0;
        private final ByteArrayOutputStream central = new ByteArrayOutputStream();
        private int count = 0;

        ZipWriter(OutputStream out) { this.out = new java.io.BufferedOutputStream(out, 1 << 16); }

        void add(String name, byte[] data, boolean compress) throws IOException {
            byte[] nameBytes = name.getBytes(StandardCharsets.UTF_8);
            CRC32 crc = new CRC32();
            crc.update(data);
            byte[] payload = data;
            int method = 0;
            if (compress) {
                Deflater d = new Deflater(Deflater.DEFAULT_COMPRESSION, true);
                d.setInput(data);
                d.finish();
                ByteArrayOutputStream bo = new ByteArrayOutputStream(Math.max(64, data.length / 2));
                byte[] buf = new byte[65536];
                while (!d.finished()) { int n = d.deflate(buf); bo.write(buf, 0, n); }
                d.end();
                payload = bo.toByteArray();
                method = 8;
            }
            int extraLen = 0;
            if (method == 0) {
                int align = name.endsWith(".so") ? 4096 : 4;
                long dataStart = offset + 30 + nameBytes.length;
                extraLen = (int) ((align - (dataStart % align)) % align);
            }
            long localOffset = offset;
            ByteBuffer h = ByteBuffer.allocate(30).order(ByteOrder.LITTLE_ENDIAN);
            h.putInt(0x04034b50).putShort((short) 20).putShort((short) 0x0800).putShort((short) method)
                .putShort((short) 0).putShort((short) 0x21) // 1980-01-01 00:00
                .putInt((int) crc.getValue()).putInt(payload.length).putInt(data.length)
                .putShort((short) nameBytes.length).putShort((short) extraLen);
            write(h.array());
            write(nameBytes);
            if (extraLen > 0) write(new byte[extraLen]);
            write(payload);

            ByteBuffer c = ByteBuffer.allocate(46).order(ByteOrder.LITTLE_ENDIAN);
            c.putInt(0x02014b50).putShort((short) 20).putShort((short) 20).putShort((short) 0x0800).putShort((short) method)
                .putShort((short) 0).putShort((short) 0x21).putInt((int) crc.getValue()).putInt(payload.length).putInt(data.length)
                .putShort((short) nameBytes.length).putShort((short) 0).putShort((short) 0).putShort((short) 0).putShort((short) 0)
                .putInt(0).putInt((int) localOffset);
            central.write(c.array());
            central.write(nameBytes);
            count++;
        }

        private void write(byte[] b) throws IOException { out.write(b); offset += b.length; }

        @Override public void close() throws IOException {
            long cdStart = offset;
            byte[] cd = central.toByteArray();
            write(cd);
            ByteBuffer e = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN);
            e.putInt(0x06054b50).putShort((short) 0).putShort((short) 0).putShort((short) count).putShort((short) count)
                .putInt(cd.length).putInt((int) cdStart).putShort((short) 0);
            write(e.array());
            out.close();
        }
    }
}
