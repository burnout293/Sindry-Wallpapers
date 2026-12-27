package io.github.burnout293.wallpapers.update

import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.security.MessageDigest

/** Why a file will not be installed. */
enum class Refusal(val why: String) {
    ADDRESS("elle ne vient pas du bon dépôt"),
    SIZE("le fichier n’a pas la bonne taille"),
    DIGEST("le fichier est abîmé ou a été modifié"),
    OTHER_APP("le fichier contient une autre appli"),
    NOT_NEWER("elle n’est pas plus récente que la tienne"),
    SIGNATURE("elle n’est pas signée par le même auteur"),
}

/** Everything a file must prove before Android is asked to install it. */
internal class Checks(private val packages: PackageManager, private val here: String, repository: String) {
    private val home = "https://github.com/$repository/releases/download/"

    /** What can be told before any download. */
    fun announced(release: Release): Refusal? = when {
        !release.address.startsWith(home) || release.address.removePrefix(home).split('/').any { it == ".." || it.contains('\\') } -> Refusal.ADDRESS
        release.size !in 1..MOST -> Refusal.SIZE
        else -> null
    }

    fun file(file: File, release: Release): Refusal? {
        announced(release)?.let { return it }
        if (file.length() != release.size) return Refusal.SIZE
        if (release.sha256 != null && !release.sha256.equals(sha256(file), ignoreCase = true)) return Refusal.DIGEST
        val new = packages.getPackageArchiveInfo(file.path, FLAGS)
        if (new == null || new.packageName != here) return Refusal.OTHER_APP
        val mine = packages.getPackageInfo(here, FLAGS)
        if (code(new) <= code(mine)) return Refusal.NOT_NEWER
        val signers = signers(mine)
        return if (signers.isNotEmpty() && signers == newSigners(file, new)) null else Refusal.SIGNATURE
    }

    /** Android 9 forgets the certificates of a file when asked the new way. */
    private fun newSigners(file: File, new: PackageInfo): Set<String> = signers(new).ifEmpty {
        @Suppress("DEPRECATION")
        packages.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNATURES)?.signatures.orEmpty().map { it.toCharsString() }.toSet()
    }

    private fun signers(info: PackageInfo): Set<String> {
        @Suppress("DEPRECATION")
        val all = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures
        return all.orEmpty().map { it.toCharsString() }.toSet()
    }

    @Suppress("DEPRECATION")
    private fun code(info: PackageInfo): Long = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { stream ->
            val part = ByteArray(64 * 1024)
            while (true) {
                val count = stream.read(part)
                if (count < 0) break
                digest.update(part, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val MOST = 150L * 1024 * 1024

        @Suppress("DEPRECATION")
        private val FLAGS = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
    }
}
