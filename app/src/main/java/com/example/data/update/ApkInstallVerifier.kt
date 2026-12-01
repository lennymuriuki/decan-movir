package com.example.data.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.security.MessageDigest
import java.util.Locale

sealed interface ApkVerificationResult {
  data class Compatible(val versionCode: Long, val signerSha256: String) : ApkVerificationResult

  data class Rejected(val reason: String) : ApkVerificationResult
}

/**
 * Verifies a downloaded APK's package name, signing certificate SHA-256 digest(s),
 * and monotonic versionCode against the currently installed application before invoking
 * the Android package installer (Fix 33).
 */
object ApkInstallVerifier {
  fun verifyDownloadedApk(context: Context, apkFile: File): ApkVerificationResult {
    if (!apkFile.exists() || apkFile.length() <= 0L) {
      return ApkVerificationResult.Rejected("Downloaded APK file does not exist.")
    }
    val pm = context.packageManager
    val installedPackageName = context.packageName
    val installedInfo =
      getInstalledPackageInfo(pm, installedPackageName)
        ?: return ApkVerificationResult.Rejected("Unable to read installed app signature.")
    val archiveInfo =
      getArchivePackageInfo(pm, apkFile.absolutePath)
        ?: return ApkVerificationResult.Rejected("Downloaded APK archive could not be parsed.")

    val installedVersionCode = extractVersionCode(installedInfo)
    val installedSigners = extractSignerSha256(installedInfo)
    val archiveVersionCode = extractVersionCode(archiveInfo)
    val archiveSigners = extractSignerSha256(archiveInfo)

    return validatePackageCompatibility(
      installedPackageName = installedPackageName,
      installedVersionCode = installedVersionCode,
      installedSignerSha256s = installedSigners,
      archivePackageName = archiveInfo.packageName,
      archiveVersionCode = archiveVersionCode,
      archiveSignerSha256s = archiveSigners,
    )
  }

  internal fun validatePackageCompatibility(
    installedPackageName: String,
    installedVersionCode: Long,
    installedSignerSha256s: Set<String>,
    archivePackageName: String?,
    archiveVersionCode: Long,
    archiveSignerSha256s: Set<String>,
  ): ApkVerificationResult {
    if (archivePackageName.isNullOrBlank() || archivePackageName != installedPackageName) {
      return ApkVerificationResult.Rejected(
        "Update package ID mismatch (${archivePackageName ?: "unknown"} != $installedPackageName)."
      )
    }
    if (installedSignerSha256s.isEmpty() || archiveSignerSha256s.isEmpty()) {
      return ApkVerificationResult.Rejected(
        "Missing signing certificate information; installation blocked."
      )
    }
    if (installedSignerSha256s.intersect(archiveSignerSha256s).isEmpty()) {
      return ApkVerificationResult.Rejected(
        "Update signing certificate does not match the installed app. Install blocked to protect your data."
      )
    }
    if (archiveVersionCode <= installedVersionCode) {
      return ApkVerificationResult.Rejected(
        "Downloaded APK version code ($archiveVersionCode) is not higher than installed version ($installedVersionCode)."
      )
    }
    return ApkVerificationResult.Compatible(
      versionCode = archiveVersionCode,
      signerSha256 = archiveSignerSha256s.first(),
    )
  }

  @Suppress("DEPRECATION")
  private fun getInstalledPackageInfo(pm: PackageManager, packageName: String): PackageInfo? =
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        pm.getPackageInfo(
          packageName,
          PackageManager.GET_SIGNING_CERTIFICATES,
        )
      } else {
        pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
      }
    }.getOrNull()

  @Suppress("DEPRECATION")
  private fun getArchivePackageInfo(pm: PackageManager, archivePath: String): PackageInfo? =
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        pm.getPackageArchiveInfo(
          archivePath,
          PackageManager.GET_SIGNING_CERTIFICATES,
        )
      } else {
        pm.getPackageArchiveInfo(archivePath, PackageManager.GET_SIGNATURES)
      }
    }.getOrNull()

  @Suppress("DEPRECATION")
  private fun extractVersionCode(info: PackageInfo): Long =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode
    else info.versionCode.toLong()

  @Suppress("DEPRECATION")
  private fun extractSignerSha256(info: PackageInfo): Set<String> {
    val rawSignatures =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val signingInfo = info.signingInfo
        when {
          signingInfo == null -> emptyList()
          signingInfo.hasMultipleSigners() -> signingInfo.apkContentsSigners?.toList().orEmpty()
          else -> signingInfo.signingCertificateHistory?.toList().orEmpty()
        }
      } else {
        info.signatures?.toList().orEmpty()
      }
    return rawSignatures
      .mapNotNull { sig ->
        runCatching {
          val digest = MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
          digest.joinToString("") { b -> String.format(Locale.US, "%02x", b) }
        }.getOrNull()
      }
      .toSet()
  }
}
