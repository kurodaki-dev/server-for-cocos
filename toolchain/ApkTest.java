import com.android.apksig.ApkSigner;
import dev.kurodaki.serverforcocos.local.ApkAssembler;
import dev.kurodaki.serverforcocos.local.DevCert;
import java.io.File;
import java.util.Collections;

/** JVM harness running the exact on-device packaging code: template + libMyGame.so -> signed APK. */
public class ApkTest {
    public static void main(String[] a) throws Exception {
        File template = new File(a[0]), so = new File(a[1]), assets = new File(a[2]), out = new File(a[3]);
        ApkAssembler.Options o = new ApkAssembler.Options();
        o.packageName = "com.serverforcocos.ondevice"; o.label = "On-device Test"; o.versionCode = 3; o.versionName = "1.2";
        o.orientation = "landscape"; o.nativeLib = so; o.assetsDir = assets;
        out.getAbsoluteFile().getParentFile().mkdirs();
        File unsigned = new File(out.getPath() + ".unsigned");
        ApkAssembler.assemble(template, unsigned, o);
        DevCert cert = DevCert.loadOrCreate(new File(out.getAbsoluteFile().getParentFile(), "keys"), "Server for Cocos");
        ApkSigner.SignerConfig sc = new ApkSigner.SignerConfig.Builder("sfc", cert.key, Collections.singletonList(cert.cert)).build();
        new ApkSigner.Builder(Collections.singletonList(sc)).setInputApk(unsigned).setOutputApk(out).setMinSdkVersion(21)
            .setV1SigningEnabled(true).setV2SigningEnabled(true).setV3SigningEnabled(false).build().sign();
        System.out.println("signed " + out + " " + out.length());
    }
}
