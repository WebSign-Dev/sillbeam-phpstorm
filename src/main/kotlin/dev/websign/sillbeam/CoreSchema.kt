package dev.websign.sillbeam

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.Strictness
import com.google.gson.stream.JsonToken
import com.google.gson.stream.JsonReader
import com.google.gson.JsonPrimitive
import java.time.OffsetDateTime

/** Offline evaluator for the keywords used by the bundled official Core schemas.
 * No remote refs or plugin-owned architecture rules. Unknown keywords fail closed.
 */
internal object CoreSchema {
    private val names = listOf("doctor-report.schema.json", "architecture-report.schema.json", "core-data-common.v1.schema.json", "core-data-capabilities.v1.schema.json", "core-data-live.v1.schema.json")
    private val documents = names.associateWith { name ->
        JsonParser.parseString(CoreSchema::class.java.getResource("/schemas/$name")!!.readText()).asJsonObject
    }
    private val keywords = setOf("\$schema", "\$id", "title", "description", "\$defs", "\$ref", "type", "const", "enum", "properties", "required", "additionalProperties", "items", "uniqueItems", "minLength", "minimum", "pattern", "propertyNames", "patternProperties", "minProperties", "oneOf", "anyOf", "minItems", "maxItems", "allOf", "if", "then", "format")

    fun read(text: String, name: String, label: String, exit: Int): JsonObject {
        val value = try {
            JsonReader(text.reader()).use { reader ->
                reader.strictness = Strictness.STRICT
                val parsed = JsonParser.parseReader(reader)
                require(reader.peek() == JsonToken.END_DOCUMENT)
                parsed
            }
        } catch (_: Exception) {
            throw IllegalArgumentException("Invalid Core $label JSON (exit $exit)")
        }
        validate(value, documents.getValue(name), name, "$")
        return value.asJsonObject
    }

    private fun validate(value: JsonElement, schema: JsonElement, document: String, path: String) {
        fun insist(ok: Boolean, constraint: String) { require(ok) { "Invalid Core schema at $path ($constraint)" } }
        if (schema.isJsonPrimitive) { insist(schema.asBoolean, "false schema"); return }
        val s = schema.asJsonObject
        insist(s.keySet().all { it in keywords }, "unsupported schema keyword")
        s["\$ref"]?.asString?.let { ref ->
            val target = ref.substringBefore('#').ifEmpty { document }.substringAfterLast('/')
            var resolved: JsonElement = documents.getValue(target)
            ref.substringAfter('#', "").split('/').drop(1).forEach { part ->
                resolved = resolved.asJsonObject[part.replace("~1", "/").replace("~0", "~")]
            }
            validate(value, resolved, target, path)
        }
        fun matches(candidate: JsonElement) = try { validate(value, candidate, document, path); true } catch (_: IllegalArgumentException) { false }
        s["oneOf"]?.asJsonArray?.let { insist(it.count(::matches) == 1, "oneOf") }
        s["anyOf"]?.asJsonArray?.let { insist(it.any(::matches), "anyOf") }
        s["allOf"]?.asJsonArray?.forEach { validate(value, it, document, path) }
        s["if"]?.let { if (matches(it)) s["then"]?.let { branch -> validate(value, branch, document, path) } }
        s["const"]?.let { insist(value == it, "const") }
        s["enum"]?.asJsonArray?.let { insist(it.any { item -> item == value }, "enum") }
        fun type(t: String): Boolean = when (t) {
            "null" -> value.isJsonNull
            "object" -> value.isJsonObject
            "array" -> value.isJsonArray
            "string" -> value.isJsonPrimitive && value.asJsonPrimitive.isString
            "boolean" -> value.isJsonPrimitive && value.asJsonPrimitive.isBoolean
            "integer" -> value.isJsonPrimitive && value.asJsonPrimitive.isNumber && value.asBigDecimal.stripTrailingZeros().scale() <= 0
            "number" -> value.isJsonPrimitive && value.asJsonPrimitive.isNumber
            else -> false
        }
        s["type"]?.let { t -> insist(if (t.isJsonArray) t.asJsonArray.any { type(it.asString) } else type(t.asString), "type") }
        if (value.isJsonObject) {
            val obj = value.asJsonObject
            s["required"]?.asJsonArray?.forEach { insist(obj.has(it.asString), "required ${it.asString}") }
            s["minProperties"]?.let { insist(obj.size() >= it.asInt, "minProperties") }
            val properties = s["properties"]?.asJsonObject
            val patterns = s["patternProperties"]?.asJsonObject
            obj.entrySet().forEach { (key, item) ->
                s["propertyNames"]?.let { validate(JsonPrimitive(key), it, document, "$path.<key>") }
                var known = false
                properties?.get(key)?.let { known = true; validate(item, it, document, "$path.$key") }
                patterns?.entrySet()?.forEach { (pattern, rule) ->
                    if (Regex(pattern).containsMatchIn(key)) { known = true; validate(item, rule, document, "$path.$key") }
                }
                if (!known) s["additionalProperties"]?.let { validate(item, it, document, "$path.$key") }
            }
        }
        if (value.isJsonArray) {
            val items = value.asJsonArray
            s["minItems"]?.let { insist(items.size() >= it.asInt, "minItems") }
            s["maxItems"]?.let { insist(items.size() <= it.asInt, "maxItems") }
            s["uniqueItems"]?.let { if (it.asBoolean) insist(items.toSet().size == items.size(), "uniqueItems") }
            s["items"]?.let { rule -> items.forEachIndexed { i, item -> validate(item, rule, document, "$path[$i]") } }
        }
        if (type("string")) {
            val text = value.asString
            s["minLength"]?.let { insist(text.codePointCount(0, text.length) >= it.asInt, "minLength") }
            s["pattern"]?.let { insist(Regex(it.asString).containsMatchIn(text), "pattern") }
            s["format"]?.let { format ->
                insist(when (format.asString) {
                    "uuid" -> Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}").matches(text)
                    "date-time" -> try { OffsetDateTime.parse(text.uppercase()); true } catch (_: Exception) { false }
                    else -> false
                }, "format")
            }
        }
        if (type("number")) {
            s["minimum"]?.let { insist(value.asBigDecimal >= it.asBigDecimal, "minimum") }
            // The wire models use Long; reject oversized integers before Gson can truncate them.
            if (s.has("type") && type("integer")) {
                insist(value.asBigDecimal >= Long.MIN_VALUE.toBigDecimal() && value.asBigDecimal <= Long.MAX_VALUE.toBigDecimal(), "integer range")
            }
        }
    }
}
