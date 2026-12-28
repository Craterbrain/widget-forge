package app.plait.forge

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.widget.Toast
import com.android.apksig.ApkSigner
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.security.auth.x500.X500Principal

/**
 * A real icon pack for launchers that apply packs (Nova, Lawnchair, Niagara, Smart Launcher, Action, ADW...): one APK holding an icon for every app plus the
 * `appfilter.xml` that says which icon belongs to which app, so the launcher re-themes every icon at once, with no badge and no prompt per icon.
 *
 * It is made on the phone from a ready-made empty pack (`assets/iconpack-template.apk`, built by `tools/iconpack/make_template.sh`): the placeholder pictures are
 * replaced with the real icons, the mapping file is added, the result is signed with a key that never leaves the phone's keystore, and Android's own installer
 * asks the person to confirm. Rebuilding gives the same package, so it updates in place.
 */
object IconPack {
    const val PKG = "app.plait.forge.iconpack"
    const val SLOTS = 400
    const val GLYPH = "material-fill:widgets"
    private const val ALIAS = "forge-iconpack"
    private const val RES = "res/drawable-nodpi-v4/"

    class Item(val component: ComponentName, val icon: Bitmap)

    /** Keep the picker and pack in sync. Forge itself is themeable, only the generated pack is excluded. */
    fun launcherActivities(ctx: Context): List<android.content.pm.ResolveInfo> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return ctx.packageManager.queryIntentActivities(intent, 0).filterNot { it.activityInfo.packageName == PKG }
    }

    fun launchables(ctx: Context): Map<String, List<ComponentName>> =
        launcherActivities(ctx).map { it.activityInfo }
            .groupBy({ it.packageName }) { ComponentName(it.packageName, it.name) }

    fun appFilter(items: List<Item>, scale: Float): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n  <iconback img1=\"iconback\"/>\n  <iconmask img1=\"iconmask\"/>\n  <iconupon img1=\"iconupon\"/>\n  <scale factor=\"$scale\"/>\n")
        // The pack has its own drawable even on first install, before PackActivity is discoverable.
        append("  <item component=\"ComponentInfo{$PKG/$PKG.PackActivity}\" drawable=\"pack_icon\"/>\n")
        items.forEachIndexed { n, it -> append("  <item component=\"ComponentInfo{${it.component.packageName}/${it.component.className}}\" drawable=\"icon_${"%04d".format(n + 1)}\"/>\n") }
        append("</resources>\n")
    }

    private fun png(b: Bitmap): ByteArray = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

    /** The unsigned pack: the template with [items] in its first slots, [back] and [mask] as the fallback for apps with no icon of their own. */
    fun assemble(ctx: Context, items: List<Item>, packIcon: Bitmap, back: Bitmap, mask: Bitmap, scale: Float, out: File) {
        val repl = HashMap<String, ByteArray>()
        items.take(SLOTS).forEachIndexed { n, it -> repl["${RES}icon_${"%04d".format(n + 1)}.png"] = png(it.icon) }
        repl["${RES}pack_icon.png"] = png(packIcon)
        repl["${RES}iconback.png"] = png(back); repl["${RES}iconmask.png"] = png(mask)
        repl["assets/appfilter.xml"] = appFilter(items.take(SLOTS), scale).toByteArray()
        ZipOutputStream(out.outputStream().buffered()).use { z ->
            ZipInputStream(ctx.assets.open("iconpack-template.apk")).use { zin ->
                while (true) {
                    val e = zin.nextEntry ?: break
                    if (e.isDirectory || e.name.startsWith("META-INF/")) continue
                    val data = repl.remove(e.name) ?: zin.readBytes()
                    put(z, e.name, data, stored = e.name == "resources.arsc")
                }
            }
            repl.forEach { (name, data) -> put(z, name, data, stored = false) }
        }
    }

    private fun put(z: ZipOutputStream, name: String, data: ByteArray, stored: Boolean) {
        val e = ZipEntry(name); e.time = 1767225600000L
        if (stored) { e.method = ZipEntry.STORED; e.size = data.size.toLong(); e.compressedSize = data.size.toLong(); e.crc = CRC32().also { it.update(data) }.value }
        z.putNextEntry(e); z.write(data); z.closeEntry()
    }

    /** The signing key lives in the phone's keystore under this app and is made the first time. Same key every time, so an update replaces the old pack. */
    private fun key(): Pair<PrivateKey, X509Certificate> {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!ks.containsAlias(ALIAS)) {
            KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore").apply {
                initialize(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN).setKeySize(2048).setDigests(KeyProperties.DIGEST_SHA256)
                    .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1).setCertificateSubject(X500Principal("CN=Widget Forge icon pack"))
                    .setCertificateNotAfter(java.util.Date(4102444800000L)).build())
            }.generateKeyPair()
        }
        return (ks.getKey(ALIAS, null) as PrivateKey) to (ks.getCertificate(ALIAS) as X509Certificate)
    }

    fun sign(unsigned: File, signed: File) {
        val (k, cert) = key()
        ApkSigner.Builder(listOf(ApkSigner.SignerConfig.Builder("forge", k, listOf(cert)).build()))
            .setInputApk(unsigned).setOutputApk(signed).setMinSdkVersion(31)
            .setV1SigningEnabled(false).setV2SigningEnabled(true).setV3SigningEnabled(true).build().sign()
    }

    fun installed(ctx: Context) = runCatching { ctx.packageManager.getPackageInfo(PKG, 0); true }.getOrDefault(false)
    fun mayInstall(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()
    fun allowIntent(ctx: Context) = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Hands the signed APK to Android's installer; the person confirms there. The result comes back to [IconPackInstallReceiver]. */
    fun install(ctx: Context, apk: File) {
        val pi = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(PKG) }
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            apk.inputStream().use { i -> s.openWrite("pack.apk", 0, apk.length()).use { o -> i.copyTo(o); s.fsync(o) } }
            val cb = PendingIntent.getBroadcast(ctx, id, Intent(ctx, IconPackInstallReceiver::class.java).setPackage(ctx.packageName), PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            s.commit(cb.intentSender)
        }
    }
}

/** What happened to the pack install, shown on screen. */
object IconPackStatus { @Volatile var message: String? = null }

class IconPackInstallReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        when (val status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                androidx.core.content.IntentCompat.getParcelableExtra(i, Intent.EXTRA_INTENT, Intent::class.java)?.let { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            PackageInstaller.STATUS_SUCCESS -> { IconPackStatus.message = "Installed"; Toast.makeText(ctx, "Icon pack installed. Choose it in your launcher's settings.", Toast.LENGTH_LONG).show() }
            else -> { IconPackStatus.message = "Failed: " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE); Toast.makeText(ctx, "The icon pack was not installed (${i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: status}).", Toast.LENGTH_LONG).show() }
        }
    }
}
