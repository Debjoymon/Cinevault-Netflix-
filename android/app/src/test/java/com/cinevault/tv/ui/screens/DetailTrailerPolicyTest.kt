package com.cinevault.tv.ui.screens

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailTrailerPolicyTest {

    @Test
    fun blocksAllTrailersWhenDetailsToggleIsOff() {
        assertFalse(
            shouldAutoplayDetailTrailer(
                detailsTrailerEnabled = false,
                autoplayPreviews = true,
                isRouteActive = true,
                isLifecycleResumed = true,
                isDetailLoaded = true,
                isLaunchingWatch = false,
                hasFullScreenTrailer = false,
                hasManualTrailer = true,
                cancelledByNavigation = false,
                networkConnected = true
            )
        )
    }

    @Test
    fun cancelsAutoplayWhenUserNavigatesWithDpad() {
        assertFalse(
            shouldAutoplayDetailTrailer(
                detailsTrailerEnabled = true,
                autoplayPreviews = true,
                isRouteActive = true,
                isLifecycleResumed = true,
                isDetailLoaded = true,
                isLaunchingWatch = false,
                hasFullScreenTrailer = false,
                hasManualTrailer = false,
                cancelledByNavigation = true,
                networkConnected = true
            )
        )
    }

    @Test
    fun allowsAutoplayWhenEnabledAndIdle() {
        assertTrue(
            shouldAutoplayDetailTrailer(
                detailsTrailerEnabled = true,
                autoplayPreviews = true,
                isRouteActive = true,
                isLifecycleResumed = true,
                isDetailLoaded = true,
                isLaunchingWatch = false,
                hasFullScreenTrailer = false,
                hasManualTrailer = false,
                cancelledByNavigation = false,
                networkConnected = true
            )
        )
    }

    @Test
    fun allowsManualTrailerEvenIfAutoplayPreviewsDisabledWhenDetailsToggleOn() {
        assertTrue(
            shouldAutoplayDetailTrailer(
                detailsTrailerEnabled = true,
                autoplayPreviews = false,
                isRouteActive = true,
                isLifecycleResumed = true,
                isDetailLoaded = true,
                isLaunchingWatch = false,
                hasFullScreenTrailer = false,
                hasManualTrailer = true,
                cancelledByNavigation = true,
                networkConnected = true
            )
        )
    }

    @Test
    fun blocksWhenOfflineOrLaunchingWatch() {
        assertFalse(
            shouldAutoplayDetailTrailer(
                detailsTrailerEnabled = true,
                autoplayPreviews = true,
                isRouteActive = true,
                isLifecycleResumed = true,
                isDetailLoaded = true,
                isLaunchingWatch = true,
                hasFullScreenTrailer = false,
                hasManualTrailer = false,
                cancelledByNavigation = false,
                networkConnected = true
            )
        )
        assertFalse(
            shouldAutoplayDetailTrailer(
                detailsTrailerEnabled = true,
                autoplayPreviews = true,
                isRouteActive = true,
                isLifecycleResumed = true,
                isDetailLoaded = true,
                isLaunchingWatch = false,
                hasFullScreenTrailer = false,
                hasManualTrailer = false,
                cancelledByNavigation = false,
                networkConnected = false
            )
        )
    }
}
