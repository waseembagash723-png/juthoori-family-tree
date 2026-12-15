package com.example

import com.example.core.ads.AdConfig
import com.example.core.ads.AdDisplayController
import org.junit.Assert.*
import org.junit.Test

class AdDisplayControllerTest {

    @Test
    fun ad_config_uses_configured_url_zone_and_50_percent_cadence() {
        assertEquals("https://asiafilm.org/4/60497e9f96d142334c56f9aa8b8ea220", AdConfig.AD_DIRECT_URL)
        assertEquals("32841069", AdConfig.AD_ZONE_ID)
        assertEquals(50, AdConfig.DISPLAY_FREQUENCY_PERCENT)

        val controller = AdDisplayController()
        assertTrue(controller.shouldShowInlineSlot(AdDisplayController.SLOT_HOME))
        assertTrue(controller.shouldShowInlineSlot(AdDisplayController.SLOT_MEMORIES))
        assertFalse(controller.shouldShowInlineSlot("tree"))
        assertFalse(controller.shouldShowInlineSlot("members"))

        // 1st tab switch -> does not show sheet (false)
        controller.onTabTransition("tree")
        assertFalse(controller.showHalfSheetAd.value)

        // 2nd tab switch -> shows 50% height sheet (true)
        controller.onTabTransition("members")
        assertTrue(controller.showHalfSheetAd.value)

        controller.dismissHalfSheetAd()
        assertFalse(controller.showHalfSheetAd.value)
    }
}
