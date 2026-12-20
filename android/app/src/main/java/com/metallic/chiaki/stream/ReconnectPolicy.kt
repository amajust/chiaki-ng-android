// SPDX-License-Identifier: LicenseRef-AGPL-3.0-only-OpenSSL

package com.metallic.chiaki.stream

object ReconnectPolicy
{
	// Matches CHIAKI_QUIT_REASON_SESSION_REQUEST_RP_IN_USE in lib/include/chiaki/session.h
	const val QUIT_REASON_SESSION_REQUEST_RP_IN_USE = 4

	const val MAX_RP_IN_USE_RETRIES = 6
	const val RP_IN_USE_RETRY_DELAY_MS = 1500L
	const val MANUAL_RECONNECT_DELAY_MS = 1000L

	fun isRemoteAlreadyInUse(reasonValue: Int, reasonString: String?): Boolean =
		reasonValue == QUIT_REASON_SESSION_REQUEST_RP_IN_USE ||
			(reasonString != null && (
				reasonString.contains("0x80108b10", ignoreCase = true) ||
					reasonString.contains("already in use", ignoreCase = true)
				))

	fun shouldAutoRetry(
		reasonValue: Int,
		reasonIsError: Boolean,
		reasonString: String?,
		currentRetries: Int
	): Boolean =
		reasonIsError &&
			currentRetries < MAX_RP_IN_USE_RETRIES &&
			isRemoteAlreadyInUse(reasonValue, reasonString)
}
