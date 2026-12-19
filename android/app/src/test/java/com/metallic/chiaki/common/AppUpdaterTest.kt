// SPDX-License-Identifier: LicenseRef-AGPL-3.0-only-OpenSSL

package com.metallic.chiaki.common

import org.junit.Assert.*
import org.junit.Test

class AppUpdaterTest
{
	@Test
	fun parseVersionCode_prefersBodyVersionCode()
	{
		val body = "Automated Android build.\n**Version Code:** `106`\n"
		assertEquals(106L, AppUpdater.parseVersionCode("android-v1.10.1-b5", body))
	}

	@Test
	fun parseVersionCode_fallsBackToTagBuildNumber()
	{
		assertEquals(107L, AppUpdater.parseVersionCode("android-v1.10.1-b7", "No version line"))
	}

	@Test
	fun selectApkAsset_picksMatchingAbiFirst()
	{
		val assets = listOf(
			ReleaseAsset("chiaki-ng-android-1.10.1-b6-armeabi-v7a.apk", "https://example.com/v7a.apk", 7_000_000L),
			ReleaseAsset("chiaki-ng-android-1.10.1-b6-arm64-v8a.apk", "https://example.com/arm64.apk", 8_000_000L),
			ReleaseAsset("chiaki-ng-android-1.10.1-b6-universal.apk", "https://example.com/uni.apk", 12_000_000L),
			ReleaseAsset("SHA256SUMS.txt", "https://example.com/SHA256SUMS.txt", 300L)
		)
		val picked = AppUpdater.selectApkAsset(assets, listOf("arm64-v8a", "armeabi-v7a"))
		assertEquals("chiaki-ng-android-1.10.1-b6-arm64-v8a.apk", picked?.name)
	}

	@Test
	fun selectApkAsset_fallsBackToUniversal()
	{
		val assets = listOf(
			ReleaseAsset("chiaki-ng-android-1.10.1-b6-arm64-v8a.apk", "https://example.com/arm64.apk", 8_000_000L),
			ReleaseAsset("chiaki-ng-android-1.10.1-b6-universal.apk", "https://example.com/uni.apk", 12_000_000L)
		)
		val picked = AppUpdater.selectApkAsset(assets, listOf("x86_64"))
		assertEquals("chiaki-ng-android-1.10.1-b6-universal.apk", picked?.name)
	}

	@Test
	fun parseSha256ForFile_extractsMatchingHash()
	{
		val hash = "a".repeat(64)
		val content = """
			${"0".repeat(64)}  chiaki-ng-android-1.10.1-b6-armeabi-v7a.apk
			$hash  chiaki-ng-android-1.10.1-b6-arm64-v8a.apk
		""".trimIndent()
		assertEquals(hash, AppUpdater.parseSha256ForFile(content, "chiaki-ng-android-1.10.1-b6-arm64-v8a.apk"))
	}

	@Test
	fun parseReleaseJson_parsesGitHubLatestResponse()
	{
		val json = """
			{
			  "tag_name": "android-v1.10.1-b6",
			  "name": "chiaki-ng Android v1.10.1 (build 6)",
			  "body": "Automated build\n**Version Code:** `106`",
			  "html_url": "https://github.com/amajust/chiaki-ng-android/releases/tag/android-v1.10.1-b6",
			  "draft": false,
			  "prerelease": false,
			  "assets": [
			    {
			      "name": "chiaki-ng-android-1.10.1-b6-arm64-v8a.apk",
			      "browser_download_url": "https://github.com/amajust/chiaki-ng-android/releases/download/android-v1.10.1-b6/chiaki-ng-android-1.10.1-b6-arm64-v8a.apk",
			      "size": 8500000
			    },
			    {
			      "name": "SHA256SUMS.txt",
			      "browser_download_url": "https://github.com/amajust/chiaki-ng-android/releases/download/android-v1.10.1-b6/SHA256SUMS.txt",
			      "size": 256
			    }
			  ]
			}
		""".trimIndent()

		val release = AppUpdater.parseReleaseJson(json, listOf("arm64-v8a"))
		assertNotNull(release)
		assertEquals(106L, release!!.versionCode)
		assertEquals("chiaki-ng-android-1.10.1-b6-arm64-v8a.apk", release.apkAsset.name)
		assertNotNull(release.sha256Asset)
	}
}
