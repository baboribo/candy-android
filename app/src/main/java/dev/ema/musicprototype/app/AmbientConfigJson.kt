package dev.ema.musicprototype.app

import dev.ema.musicprototype.data.innertube.Json
import dev.ema.musicprototype.ui.components.AmbientGroup
import dev.ema.musicprototype.ui.components.AmbientOption
import dev.ema.musicprototype.ui.components.AmbientTuning
import dev.ema.musicprototype.ui.components.AmbientUnit

/** Versioned whitelist. No device identifiers, song data, cookies, secrets, or audio are exported. */
internal object AmbientConfigJson {
    const val FORMAT="candy.ambient.settings"
    const val VERSION=1

    fun encode(tuning: AmbientTuning,enabled: Boolean): String {
        val fields=linkedMapOf<String,Json>("format" to Json.Str(FORMAT),
            "version" to Json.Num(VERSION.toDouble()),"enabled" to Json.Bool(enabled))
        for(group in AmbientGroup.entries) {
            val options=AmbientOption.entries.filter { it.group==group }.associate { option ->
                val value=if(option.unit==AmbientUnit.SWITCH) Json.Bool(tuning.on(option))
                    else Json.Num(tuning[option].toString().toDouble())
                option.key to value
            }
            fields[group.key]=Json.Obj(options)
        }
        return pretty(Json.Obj(fields),0)+"\n"
    }

    fun decode(raw: String?): AmbientTuning {
        if(raw.isNullOrBlank()) return AmbientTuning()
        val root=runCatching { Json.parse(raw) }.getOrNull() ?: return AmbientTuning()
        if(root["format"]?.string!=FORMAT||root["version"]?.number!=VERSION.toDouble()) return AmbientTuning()
        var settings=AmbientTuning()
        for(option in AmbientOption.entries) {
            val value=root[option.group.key]?.get(option.key) ?: continue
            val n=if(option.unit==AmbientUnit.SWITCH) value.bool?.let { if(it) 1f else 0f }
                else value.number?.toFloat()
            if(n!=null) settings=settings.with(option,n)
        }
        return settings
    }

    private fun pretty(value: Json,depth: Int): String = when(value) {
        is Json.Obj -> value.fields.entries.joinToString(",\n","{\n","\n"+"  ".repeat(depth)+"}") {
            "  ".repeat(depth+1)+Json.Str(it.key).encode()+": "+pretty(it.value,depth+1)
        }
        else -> value.encode()
    }
}
