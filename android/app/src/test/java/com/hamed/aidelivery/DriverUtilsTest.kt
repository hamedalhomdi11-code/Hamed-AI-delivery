package com.hamed.aidelivery

import org.junit.Assert.assertEquals
import org.junit.Test

class DriverUtilsTest {
    @Test
    fun formatsZeroDuration() {
        assertEquals("00:00:00", formatDuration(0L))
    }

    @Test
    fun formatsHoursMinutesAndSeconds() {
        assertEquals("01:01:01", formatDuration(3_661_000L))
    }

    @Test
    fun clampsNegativeDurationToZero() {
        assertEquals("00:00:00", formatDuration(-1_000L))
    }

    @Test
    fun prefersGpsOnlyWhenPrecisePermissionIsGranted() {
        assertEquals(android.location.LocationManager.GPS_PROVIDER, chooseLocationProvider(true, true, true))
    }

    @Test
    fun usesNetworkProviderForApproximateLocationPermission() {
        assertEquals(android.location.LocationManager.NETWORK_PROVIDER, chooseLocationProvider(false, true, true))
    }

    @Test
    fun returnsNoProviderWhenLocationServicesAreUnavailable() {
        assertEquals(null, chooseLocationProvider(false, false, false))
    }

    @Test
    fun keepsOnlyDigitsAndDecimalSeparatorsInEarnings() {
        assertEquals("125.50", sanitizeEarningsInput("SAR 125.50 ريال"))
    }
}
