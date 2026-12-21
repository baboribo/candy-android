package dev.ema.musicprototype.data.innertube

/**
 * Loosely-typed InnerTube payload. Renderers change shape often, so parsers
 * read by path and tolerate missing nodes instead of decoding rigid models.
 * Self-contained (no JSON library) so the parsers run in plain JVM tests.
 */
sealed interface Json {
    data class Obj(val fields: Map<String, Json>) : Json
    data class Arr(val items: List<Json>) : Json
    data class Str(val value: String) : Json
    data class Num(val value: Double) : Json
    data class Bool(val value: Boolean) : Json
    data object Null : Json

    operator fun get(key: String): Json? = (this as? Obj)?.fields?.get(key)
    operator fun get(index: Int): Json? = (this as? Arr)?.items?.getOrNull(index)

    val string: String? get() = (this as? Str)?.value
    val number: Double? get() = (this as? Num)?.value
    val bool: Boolean? get() = (this as? Bool)?.value
    val array: List<Json> get() = (this as? Arr)?.items ?: emptyList()

    /** `{ "runs": [{ "text": … }] }` or `{ "simpleText": … }` joined. */
    val text: String?
        get() {
            this["simpleText"]?.string?.let { return it }
            val runs = this["runs"]?.array?.mapNotNull { it["text"]?.string }.orEmpty()
            return if (runs.isEmpty()) null else runs.joinToString("")
        }

    /** Walks a dotted path; numeric components index arrays. */
    fun at(path: String): Json? {
        var node: Json? = this
        for (part in path.split('.')) {
            val index = part.toIntOrNull()
            node = if (index != null) node?.get(index) else node?.get(part)
            if (node == null) return null
        }
        return node
    }

    /** Every value stored under [key], depth-first. */
    fun all(key: String): List<Json> {
        val out = mutableListOf<Json>()
        fun walk(n: Json) {
            when (n) {
                is Obj -> for ((k, v) in n.fields) {
                    if (k == key) out += v
                    walk(v)
                }
                is Arr -> n.items.forEach(::walk)
                else -> Unit
            }
        }
        walk(this)
        return out
    }

    fun first(key: String): Json? = all(key).firstOrNull()

    /** Compact serialization for request bodies. */
    fun encode(): String = StringBuilder().also { write(it) }.toString()

    private fun write(out: StringBuilder) {
        when (this) {
            is Obj -> {
                out.append('{')
                fields.entries.forEachIndexed { i, (k, v) ->
                    if (i > 0) out.append(',')
                    quote(k, out); out.append(':'); v.write(out)
                }
                out.append('}')
            }
            is Arr -> {
                out.append('[')
                items.forEachIndexed { i, v -> if (i > 0) out.append(','); v.write(out) }
                out.append(']')
            }
            is Str -> quote(value, out)
            is Num -> if (value % 1.0 == 0.0 && kotlin.math.abs(value) < 1e15) out.append(value.toLong()) else out.append(value)
            is Bool -> out.append(value)
            Null -> out.append("null")
        }
    }

    companion object {
        fun parse(text: String): Json = Parser(text).parseRoot()

        fun obj(vararg pairs: Pair<String, Json>): Json = Obj(linkedMapOf(*pairs))
        fun of(value: String): Json = Str(value)
        fun of(value: Boolean): Json = Bool(value)
        fun arr(vararg items: Json): Json = Arr(items.toList())

        private fun quote(s: String, out: StringBuilder) {
            out.append('"')
            for (c in s) when (c) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                '\b' -> out.append("\\b")
                '\u000C' -> out.append("\\f")
                else -> if (c < ' ') out.append(String.format("\\u%04x", c.code)) else out.append(c)
            }
            out.append('"')
        }
    }
}

class JsonParseException(message: String) : Exception(message)

private class Parser(private val s: String) {
    private var i = 0

    fun parseRoot(): Json {
        val value = value()
        skip()
        if (i != s.length) fail("trailing characters")
        return value
    }

    private fun fail(why: String): Nothing = throw JsonParseException("$why at $i")

    private fun skip() {
        while (i < s.length && s[i].let { it == ' ' || it == '\n' || it == '\r' || it == '\t' }) i++
    }

    private fun value(): Json {
        skip()
        if (i >= s.length) fail("unexpected end")
        return when (val c = s[i]) {
            '{' -> obj()
            '[' -> arr()
            '"' -> Json.Str(str())
            't' -> literal("true", Json.Bool(true))
            'f' -> literal("false", Json.Bool(false))
            'n' -> literal("null", Json.Null)
            else -> if (c == '-' || c.isDigit()) num() else fail("unexpected '$c'")
        }
    }

    private fun literal(word: String, value: Json): Json {
        if (!s.startsWith(word, i)) fail("bad literal")
        i += word.length
        return value
    }

    private fun obj(): Json {
        i++ // {
        val fields = LinkedHashMap<String, Json>()
        skip()
        if (i < s.length && s[i] == '}') { i++; return Json.Obj(fields) }
        while (true) {
            skip()
            if (i >= s.length || s[i] != '"') fail("expected key")
            val key = str()
            skip()
            if (i >= s.length || s[i] != ':') fail("expected ':'")
            i++
            fields[key] = value()
            skip()
            if (i >= s.length) fail("unterminated object")
            when (s[i]) {
                ',' -> i++
                '}' -> { i++; return Json.Obj(fields) }
                else -> fail("expected ',' or '}'")
            }
        }
    }

    private fun arr(): Json {
        i++ // [
        val items = ArrayList<Json>()
        skip()
        if (i < s.length && s[i] == ']') { i++; return Json.Arr(items) }
        while (true) {
            items += value()
            skip()
            if (i >= s.length) fail("unterminated array")
            when (s[i]) {
                ',' -> i++
                ']' -> { i++; return Json.Arr(items) }
                else -> fail("expected ',' or ']'")
            }
        }
    }

    private fun str(): String {
        i++ // opening quote
        val out = StringBuilder()
        while (true) {
            if (i >= s.length) fail("unterminated string")
            val c = s[i++]
            when (c) {
                '"' -> return out.toString()
                '\\' -> {
                    if (i >= s.length) fail("bad escape")
                    when (val e = s[i++]) {
                        '"' -> out.append('"')
                        '\\' -> out.append('\\')
                        '/' -> out.append('/')
                        'b' -> out.append('\b')
                        'f' -> out.append('\u000C')
                        'n' -> out.append('\n')
                        'r' -> out.append('\r')
                        't' -> out.append('\t')
                        'u' -> {
                            if (i + 4 > s.length) fail("bad unicode escape")
                            out.append(s.substring(i, i + 4).toInt(16).toChar())
                            i += 4
                        }
                        else -> fail("bad escape '$e'")
                    }
                }
                else -> out.append(c)
            }
        }
    }

    private fun num(): Json {
        val start = i
        if (s[i] == '-') i++
        while (i < s.length && (s[i].isDigit() || s[i] == '.' || s[i] == 'e' || s[i] == 'E' || s[i] == '+' || s[i] == '-')) i++
        return Json.Num(s.substring(start, i).toDoubleOrNull() ?: fail("bad number"))
    }
}
