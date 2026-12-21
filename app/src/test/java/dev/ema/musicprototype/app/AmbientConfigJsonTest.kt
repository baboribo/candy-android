package dev.ema.musicprototype.app

import dev.ema.musicprototype.data.innertube.Json
import dev.ema.musicprototype.ui.components.*
import org.junit.Assert.*
import org.junit.Test

class AmbientConfigJsonTest {
    @Test fun roundTripAllSupportedOptionsAndExportOnlySettings() {
        var tuning=AmbientTuning()
        for(option in AmbientOption.entries) {
            tuning=tuning.with(option,if(option.unit==AmbientUnit.SWITCH) 1-option.initial else option.max)
        }
        val json=AmbientConfigJson.encode(tuning,false)
        val root=Json.parse(json)
        assertEquals(AmbientConfigJson.FORMAT,root["format"]?.string)
        assertEquals(false,root["enabled"]?.bool)
        assertEquals(setOf("format","version","enabled")+AmbientGroup.entries.map{it.key},(root as Json.Obj).fields.keys)
        for(group in AmbientGroup.entries) {
            val obj=root[group.key] as Json.Obj
            assertEquals(AmbientOption.entries.filter{it.group==group}.map{it.key}.toSet(),obj.fields.keys)
        }
        assertEquals(tuning,AmbientConfigJson.decode(json))
    }

    @Test fun preferredDecemberPresetRoundTripsWithoutOverwritingDefaults() {
        val raw=requireNotNull(javaClass.getResourceAsStream("/ambient/preferred-2026-12-07.json"))
            .bufferedReader().use { it.readText() }
        val settings=AmbientConfigJson.decode(raw)
        assertEquals(Json.parse(raw),Json.parse(AmbientConfigJson.encode(settings,true)))
        assertEquals(1f,settings.style(false).opacity,0f)
        assertEquals(.68f,settings.style(true).brightness,.001f)
        assertFalse(settings.halo().enabled)
        assertEquals(17f,settings[AmbientOption.VIDEO_FPS],0f)
        assertNotEquals(settings,AmbientTuning())
    }

    @Test fun legacyPresetRetainsValuesAndDefaultsToNoHiddenDimming() {
        val settings=AmbientConfigJson.decode("""{"format":"candy.ambient.settings","version":1,
            "album":{"opacityPercent":100,"blurPasses":17},"video":{"brightnessPercent":86},"halo":{"opacityPercent":88}}""")
        assertEquals(17,settings.style(false).blurPasses)
        assertEquals(1f,settings.style(false).opacity,0f)
        assertEquals(.86f,settings.style(true).brightness,.001f)
        assertEquals(.88f,settings.halo().opacity,.001f)
        for(video in listOf(false,true)) {
            assertEquals(1f,settings.style(video).roomLimit,0f)
            assertEquals(0f,settings.style(video).vignette,0f)
            assertFalse(settings.style(video).protectText)
        }
        assertEquals(1f,settings.halo().maxLuminance,0f)
        val tuned=settings.with(AmbientOption.ALBUM_LUMINANCE_LIMIT,42f)
            .with(AmbientOption.VIDEO_VIGNETTE,15f).with(AmbientOption.VIDEO_PROTECT_TEXT,1f)
            .with(AmbientOption.HALO_LUMINANCE_LIMIT,65f)
        val exported=Json.parse(AmbientConfigJson.encode(tuned,true))
        assertEquals(42.0,exported["album"]?.get("maxLuminancePercent")?.number)
        assertEquals(15.0,exported["video"]?.get("vignettePercent")?.number)
        assertEquals(true,exported["video"]?.get("protectText")?.bool)
        assertEquals(65.0,exported["halo"]?.get("maxLuminancePercent")?.number)
        assertEquals(tuned,AmbientConfigJson.decode(AmbientConfigJson.encode(tuned,true)))
    }

    @Test fun malformedOrOutOfRangeStoredValuesAreSafe() {
        val config=AmbientConfigJson.decode("""{"format":"candy.ambient.settings","version":1,
            "album":{"blurPasses":999,"warpIntensity":-3,"enabled":"false"},"halo":{"sigmaPercentOfShortSide":-99},
            "performance":{"videoSampleFps":999},"audio":{"threshold":0}}""")
        assertEquals(40f,config[AmbientOption.ALBUM_BLUR],0f)
        assertEquals(0f,config[AmbientOption.ALBUM_WARP],0f)
        assertTrue(config.on(AmbientOption.ALBUM_ENABLED))
        assertEquals(5f,config[AmbientOption.HALO_BLUR],0f)
        assertEquals(24f,config[AmbientOption.VIDEO_FPS],0f)
        assertEquals(.1f,config[AmbientOption.BEAT_THRESHOLD],.0001f)
        assertEquals(AmbientTuning(),AmbientConfigJson.decode("invalid"))
        assertEquals(AmbientTuning(),AmbientConfigJson.decode("""{"format":"candy.ambient.settings","version":9}"""))
    }
}
