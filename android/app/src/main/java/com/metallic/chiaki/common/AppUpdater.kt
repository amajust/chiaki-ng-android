// SPDX-License-Identifier: LicenseRef-AGPL-3.0-only-OpenSSL

package com.metallic.chiaki.common

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import androidx.preference.PreferenceManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.metallic.chiaki.R
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

@JsonClass(generateAdapter = true)
internal data class GitHubReleaseAssetDto(
	@Json(name = "name") val name: String,
	@Json(name = "browser_download_url") val browserDownloadUrl: String,
	@Json(name = "size") val size: Long = 0L
)

@JsonClass(generateAdapter = true)
internal data class GitHubReleaseDto(
	@Json(name = "tag_name") val tagName: String,
	@Json(name = "name") val name: String? = null,
	@Json(name = "body") val body: String? = null,
	@Json(name = "html_url") val htmlUrl: String? = null,
	@Json(name = "draft") val draft: Boolean = false,
	@Json(name = "prerelease") val prerelease: Boolean = false,
	@Json(name = "assets") val assets: List<GitHubReleaseAssetDto> = emptyList()
)

data class ReleaseAsset(
	val name: String,
	val downloadUrl: String,
	val sizeBytes: Long
)

data class ReleaseInfo(
	val tagName: String,
	val name: String,
	val body: String,
	val htmlUrl: String,
	val versionCode: Long,
	val apkAsset: ReleaseAsset,
	val sha256Asset: ReleaseAsset?
)

object AppUpdater
{
	private const val TAG = "AppUpdater"
	const val REPO = "amajust/chiaki-ng"
	private const val LATEST_RELEASE_API = "https://api.github.com/repos/$REPO/releases/latest"
	private const val USER_AGENT = "chiaki-ng-android-updater"
	private const val AUTO_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L // 6 hours
	private const val PREF_LAST_CHECK_MS = "updater_last_check_ms"
	private const val PREF_SKIPPED_VERSION_CODE = "updater_skipped_version_code"
	private const val APK_CACHE_DIR = "apk_updates"

	private val moshi: Moshi by lazy { Moshi.Builder().build() }
	private val releaseAdapter by lazy { moshi.adapter(GitHubReleaseDto::class.java) }

	private val bodyVersionCodeRegex = Regex("""Version\s+Code:\s*\*?\*?`?(\d+)`?\*?\*?""", RegexOption.IGNORE_CASE)
	private val tagBuildNumberRegex = Regex("""-b(\d+)$""", RegexOption.IGNORE_CASE)
	private val sha256LineRegex = Regex("""^([0-9a-fA-F]{64})\s+[* ]?(.+)$""")

	fun currentVersionName(context: Context): String = try
	{
		val info = context.packageManager.getPackageInfo(context.packageName, 0)
		info.versionName ?: "unknown"
	}
	catch(_: Exception)
	{
		"unknown"
	}

	fun currentVersionCode(context: Context): Long = try
	{
		val info = context.packageManager.getPackageInfo(context.packageName, 0)
		PackageInfoCompat.getLongVersionCode(info)
	}
	catch(_: Exception)
	{
		0L
	}

	internal fun parseVersionCode(tagName: String, body: String): Long?
	{
		bodyVersionCodeRegex.find(body)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { return it }
		tagBuildNumberRegex.find(tagName.trim())?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { buildNum ->
			return 100L + buildNum
		}
		return null
	}

	internal fun selectApkAsset(assets: List<ReleaseAsset>, supportedAbis: List<String>): ReleaseAsset?
	{
		val apkAssets = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
		if(apkAssets.isEmpty())
			return null

		for(abi in supportedAbis)
		{
			apkAssets.firstOrNull { it.name.endsWith("-$abi.apk", ignoreCase = true) }?.let { return it }
		}
		apkAssets.firstOrNull { it.name.endsWith("-universal.apk", ignoreCase = true) }?.let { return it }
		return apkAssets.first()
	}

	internal fun parseSha256ForFile(checksumsContent: String, fileName: String): String?
	{
		val targetName = fileName.substringAfterLast('/')
		for(rawLine in checksumsContent.lineSequence())
		{
			val line = rawLine.trim()
			val match = sha256LineRegex.matchEntire(line) ?: continue
			val hash = match.groupValues[1].lowercase()
			val listedName = match.groupValues[2].trim().substringAfterLast('/')
			if(listedName == targetName)
				return hash
		}
		return null
	}

	internal fun parseReleaseJson(json: String, supportedAbis: List<String>): ReleaseInfo?
	{
		val dto = releaseAdapter.fromJson(json) ?: return null
		if(dto.draft)
			return null

		val body = dto.body ?: ""
		val versionCode = parseVersionCode(dto.tagName, body) ?: return null
		val assets = dto.assets.map { ReleaseAsset(it.name, it.browserDownloadUrl, it.size) }
		val apkAsset = selectApkAsset(assets, supportedAbis) ?: return null
		val sha256Asset = assets.firstOrNull { it.name.equals("SHA256SUMS.txt", ignoreCase = true) }

		return ReleaseInfo(
			tagName = dto.tagName,
			name = dto.name?.takeIf { it.isNotBlank() } ?: dto.tagName,
			body = body,
			htmlUrl = dto.htmlUrl ?: "https://github.com/$REPO/releases/tag/${dto.tagName}",
			versionCode = versionCode,
			apkAsset = apkAsset,
			sha256Asset = sha256Asset
		)
	}

	fun checkInBackground(activity: Activity, scope: CoroutineScope)
	{
		val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
		val now = System.currentTimeMillis()
		val lastCheck = prefs.getLong(PREF_LAST_CHECK_MS, 0L)
		if(now - lastCheck < AUTO_CHECK_INTERVAL_MS)
			return

		prefs.edit().putLong(PREF_LAST_CHECK_MS, now).apply()
		checkForUpdate(activity, scope, manual = false)
	}

	fun checkManually(activity: Activity, scope: CoroutineScope)
	{
		Toast.makeText(activity, R.string.updater_checking, Toast.LENGTH_SHORT).show()
		checkForUpdate(activity, scope, manual = true)
	}

	private fun checkForUpdate(activity: Activity, scope: CoroutineScope, manual: Boolean)
	{
		val appContext = activity.applicationContext
		val installedVersionCode = currentVersionCode(appContext)
		val installedVersionName = currentVersionName(appContext)
		val supportedAbis = Build.SUPPORTED_ABIS.toList()

		scope.launch {
			val result = runCatching {
				withContext(Dispatchers.IO) {
					val json = fetchText(LATEST_RELEASE_API)
					parseReleaseJson(json, supportedAbis)
				}
			}

			if(activity.isFinishing || activity.isDestroyed)
				return@launch

			result.onFailure { err ->
				Log.w(TAG, "Update check failed", err)
				if(manual)
				{
					Toast.makeText(
						activity,
						activity.getString(R.string.updater_check_failed, err.message ?: err.javaClass.simpleName),
						Toast.LENGTH_LONG
					).show()
				}
			}

			result.onSuccess { release ->
				if(release == null || release.versionCode <= installedVersionCode)
				{
					if(manual)
					{
						Toast.makeText(
							activity,
							activity.getString(R.string.updater_up_to_date, installedVersionName),
							Toast.LENGTH_SHORT
						).show()
					}
					return@onSuccess
				}

				if(!manual)
				{
					val prefs = PreferenceManager.getDefaultSharedPreferences(appContext)
					val skipped = prefs.getLong(PREF_SKIPPED_VERSION_CODE, -1L)
					if(skipped == release.versionCode)
						return@onSuccess
				}

				showUpdateAvailableDialog(activity, scope, release, installedVersionName, manual)
			}
		}
	}

	private fun showUpdateAvailableDialog(
		activity: Activity,
		scope: CoroutineScope,
		release: ReleaseInfo,
		installedVersionName: String,
		manual: Boolean
	)
	{
		if(activity.isFinishing || activity.isDestroyed)
			return

		val sizeMb = if(release.apkAsset.sizeBytes > 0L)
			String.format("%.1f MB", release.apkAsset.sizeBytes / (1024.0 * 1024.0))
		else
			"?"

		val message = activity.getString(
			R.string.updater_dialog_message,
			installedVersionName,
			release.tagName,
			release.apkAsset.name,
			sizeMb
		)

		val builder = MaterialAlertDialogBuilder(activity)
			.setTitle(R.string.updater_dialog_title)
			.setMessage(message)
			.setPositiveButton(R.string.updater_action_download) { _, _ ->
				startDownloadAndInstall(activity, scope, release)
			}
			.setNegativeButton(R.string.updater_action_later, null)

		if(!manual)
		{
			builder.setNeutralButton(R.string.updater_action_skip) { _, _ ->
				PreferenceManager.getDefaultSharedPreferences(activity.applicationContext)
					.edit()
					.putLong(PREF_SKIPPED_VERSION_CODE, release.versionCode)
					.apply()
			}
		}

		builder.show()
	}

	private fun startDownloadAndInstall(activity: Activity, scope: CoroutineScope, release: ReleaseInfo)
	{
		if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !activity.packageManager.canRequestPackageInstalls())
		{
			MaterialAlertDialogBuilder(activity)
				.setTitle(R.string.updater_permission_title)
				.setMessage(R.string.updater_permission_message)
				.setPositiveButton(R.string.updater_permission_open_settings) { _, _ ->
					val intent = Intent(
						Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
						Uri.parse("package:${activity.packageName}")
					)
					activity.startActivity(intent)
				}
				.setNegativeButton(R.string.action_connect_cancel_connect, null)
				.show()
			return
		}

		var downloadJob: Job? = null
		val progressDialog = MaterialAlertDialogBuilder(activity)
			.setTitle(R.string.updater_downloading_title)
			.setMessage(activity.getString(R.string.updater_downloading_progress, 0))
			.setCancelable(false)
			.setNegativeButton(R.string.action_connect_cancel_connect) { _, _ ->
				downloadJob?.cancel()
			}
			.create()
		progressDialog.show()

		downloadJob = scope.launch {
			val result = runCatching {
				withContext(Dispatchers.IO) {
					val expectedSha256 = release.sha256Asset?.let { shaAsset ->
						runCatching {
							parseSha256ForFile(fetchText(shaAsset.downloadUrl), release.apkAsset.name)
						}.getOrNull()
					}

					downloadApk(activity.applicationContext, release.apkAsset, expectedSha256) { percent ->
						scope.launch(Dispatchers.Main) {
							if(progressDialog.isShowing)
							{
								progressDialog.setMessage(
									activity.getString(R.string.updater_downloading_progress, percent)
								)
							}
						}
					}
				}
			}

			if(progressDialog.isShowing)
				progressDialog.dismiss()

			result.onFailure { err ->
				if(err is CancellationException)
					return@onFailure
				Log.e(TAG, "APK download failed", err)
				if(!activity.isFinishing && !activity.isDestroyed)
				{
					Toast.makeText(
						activity,
						activity.getString(R.string.updater_download_failed, err.message ?: err.javaClass.simpleName),
						Toast.LENGTH_LONG
					).show()
				}
			}

			result.onSuccess { apkFile ->
				if(!activity.isFinishing && !activity.isDestroyed)
					installApk(activity, apkFile)
			}
		}
	}

	private suspend fun downloadApk(
		context: Context,
		asset: ReleaseAsset,
		expectedSha256: String?,
		onProgress: (Int) -> Unit
	): File
	{
		val cacheDir = File(context.cacheDir, APK_CACHE_DIR).apply { mkdirs() }
		cacheDir.listFiles()?.forEach { it.delete() }

		val safeFileName = asset.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
		val outFile = File(cacheDir, safeFileName)

		val conn = openConnectionFollowingRedirects(asset.downloadUrl, readTimeoutMs = 30_000)
		try
		{
			val totalBytes = conn.contentLengthLong.takeIf { it > 0L } ?: asset.sizeBytes
			val digest = MessageDigest.getInstance("SHA-256")
			var downloaded = 0L
			var lastPercent = -1

			conn.inputStream.use { input ->
				FileOutputStream(outFile).use { output ->
					val buf = ByteArray(16 * 1024)
					while(true)
					{
						if(!coroutineContext.isActive)
							throw CancellationException("Download cancelled")
						val read = input.read(buf)
						if(read < 0)
							break
						output.write(buf, 0, read)
						digest.update(buf, 0, read)
						downloaded += read
						if(totalBytes > 0L)
						{
							val percent = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
							if(percent != lastPercent)
							{
								lastPercent = percent
								onProgress(percent)
							}
						}
					}
				}
			}

			if(expectedSha256 != null)
			{
				val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
				if(!actualSha256.equals(expectedSha256, ignoreCase = true))
				{
					outFile.delete()
					throw IOException("SHA-256 checksum mismatch")
				}
			}
		}
		catch(e: Throwable)
		{
			outFile.delete()
			throw e
		}
		finally
		{
			conn.disconnect()
		}

		return outFile
	}

	private fun installApk(activity: Activity, apkFile: File)
	{
		val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", apkFile)
		val intent = Intent(Intent.ACTION_VIEW).apply {
			setDataAndType(uri, "application/vnd.android.package-archive")
			addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
			addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
		}
		activity.startActivity(intent)
	}

	private fun fetchText(urlString: String): String
	{
		val conn = openConnectionFollowingRedirects(urlString, readTimeoutMs = 15_000)
		return try
		{
			conn.inputStream.bufferedReader().use { it.readText() }
		}
		finally
		{
			conn.disconnect()
		}
	}

	private fun openConnectionFollowingRedirects(urlString: String, readTimeoutMs: Int): HttpURLConnection
	{
		var currentUrl = urlString
		repeat(5) {
			val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
				requestMethod = "GET"
				connectTimeout = 10_000
				readTimeout = readTimeoutMs
				instanceFollowRedirects = false
				setRequestProperty("Accept", "application/vnd.github+json")
				setRequestProperty("User-Agent", USER_AGENT)
			}
			val code = conn.responseCode
			if(code in 300..399)
			{
				val location = conn.getHeaderField("Location")
				conn.disconnect()
				if(location.isNullOrBlank())
					throw IOException("HTTP $code redirect without Location")
				currentUrl = URL(URL(currentUrl), location).toString()
			}
			else if(code in 200..299)
			{
				return conn
			}
			else
			{
				conn.disconnect()
				throw IOException("HTTP $code")
			}
		}
		throw IOException("Too many redirects")
	}
}
