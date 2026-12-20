// SPDX-License-Identifier: LicenseRef-AGPL-3.0-only-OpenSSL

package com.metallic.chiaki.stream

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReconnectPolicyTest
{
	@Test
	fun detectsRpInUseByEnumValueWhenReasonStringIsNull()
	{
		// Exact payload sent by libchiaki when PS4 responds with 0x80108b10
		assertTrue(
			ReconnectPolicy.isRemoteAlreadyInUse(
				reasonValue = ReconnectPolicy.QUIT_REASON_SESSION_REQUEST_RP_IN_USE,
				reasonString = null
			)
		)
	}

	@Test
	fun autoRetriesForRpInUseUntilLimitReached()
	{
		for(attempt in 0 until ReconnectPolicy.MAX_RP_IN_USE_RETRIES)
		{
			assertTrue(
				"Expected retry on attempt $attempt",
				ReconnectPolicy.shouldAutoRetry(
					reasonValue = ReconnectPolicy.QUIT_REASON_SESSION_REQUEST_RP_IN_USE,
					reasonIsError = true,
					reasonString = null,
					currentRetries = attempt
				)
			)
		}

		assertFalse(
			"Expected no retry once limit reached",
			ReconnectPolicy.shouldAutoRetry(
				reasonValue = ReconnectPolicy.QUIT_REASON_SESSION_REQUEST_RP_IN_USE,
				reasonIsError = true,
				reasonString = null,
				currentRetries = ReconnectPolicy.MAX_RP_IN_USE_RETRIES
			)
		)
	}

	@Test
	fun doesNotAutoRetryWhenNotAnErrorOrDifferentReason()
	{
		assertFalse(
			ReconnectPolicy.shouldAutoRetry(
				reasonValue = ReconnectPolicy.QUIT_REASON_SESSION_REQUEST_RP_IN_USE,
				reasonIsError = false,
				reasonString = null,
				currentRetries = 0
			)
		)
		assertFalse(
			ReconnectPolicy.shouldAutoRetry(
				reasonValue = 3, // CHIAKI_QUIT_REASON_SESSION_REQUEST_CONNECTION_REFUSED
				reasonIsError = true,
				reasonString = null,
				currentRetries = 0
			)
		)
		assertFalse(
			ReconnectPolicy.shouldAutoRetry(
				reasonValue = 5, // CHIAKI_QUIT_REASON_SESSION_REQUEST_RP_CRASH
				reasonIsError = true,
				reasonString = "Remote Play on Console has crashed",
				currentRetries = 0
			)
		)
	}

	@Test
	fun detectsRpInUseFromReasonStringFallback()
	{
		assertTrue(
			ReconnectPolicy.isRemoteAlreadyInUse(
				reasonValue = 2,
				reasonString = "Reported Application Reason: 0x80108b10"
			)
		)
		assertTrue(
			ReconnectPolicy.isRemoteAlreadyInUse(
				reasonValue = 2,
				reasonString = "Remote Play on Console is already in use"
			)
		)
	}

	@Test
	fun quitReasonValueMatchesNativeHeader()
	{
		assertEquals(4, ReconnectPolicy.QUIT_REASON_SESSION_REQUEST_RP_IN_USE)
	}
}
