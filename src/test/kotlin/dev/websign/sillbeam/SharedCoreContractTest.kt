package dev.websign.sillbeam

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.security.MessageDigest
import java.util.HexFormat

@RunWith(Parameterized::class)
class SharedCoreContractTest(private val label: String, private val case: JsonObject) {
    companion object {
        private const val RESOURCE_ROOT = "/core-data/contracts"
        private const val MANIFEST_SHA256 = "00ae6f3f1804bb0f715cc762deb54d1bba0728334484f6cfee5051d7b8fa33d5"

        private fun read(name: String): ByteArray =
            checkNotNull(SharedCoreContractTest::class.java.getResourceAsStream("$RESOURCE_ROOT/$name")).use { it.readBytes() }

        private fun sha256(bytes: ByteArray): String = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Any>> {
            val manifest = read("manifest.json")
            check(sha256(manifest) == MANIFEST_SHA256) { "Shared fixture manifest differs from the Core handoff" }
            val entries = JsonParser.parseString(manifest.toString(Charsets.UTF_8)).asJsonObject.getAsJsonArray("cases")
            return entries.map { element ->
                val case = element.asJsonObject
                arrayOf<Any>("${case["profile"].asString}/${case["case"].asString}", case)
            }
        }
    }

    @Test fun matchesCoreAcceptanceAndExitCode() {
        val bytes = read(case["file"].asString)
        assertEquals(label, case["sha256"].asString, sha256(bytes))
        val text = bytes.toString(Charsets.UTF_8)
        val body = JsonParser.parseString(text).asJsonObject
        val exit = case["exit"].asInt
        fun parse(): Any = when (case["profile"].asString) {
            "legacy" -> ReportParser.parse(text, exit)
            "live" -> CoreData.parseLive(LocalProcess.Output(exit, text, ""), body.getAsJsonObject("i18n")["requested_locale"].asString)
            "doctor" -> DoctorParser.parse(text, exit)
            else -> error("Unrecognized shared contract profile: $label")
        }
        if (!case["accepted"].asBoolean) {
            assertThrows(label, IllegalArgumentException::class.java) { parse() }
            return
        }
        when (val parsed = parse()) {
            is Report -> {
                val analysis = body.getAsJsonObject("analysis") ?: body
                assertEquals(label, analysis["status"].asString, parsed.status)
                assertEquals(label, analysis["valid"].asBoolean, parsed.valid)
                assertEquals(label, analysis["complete"].asBoolean, parsed.complete)
                val diagnostics = body.getAsJsonObject("diagnostics") ?: body
                assertEquals(label, diagnostics.getAsJsonArray("findings").size(), parsed.findings.size)
            }
            is DoctorReport -> {
                assertEquals(label, body["status"].asString, parsed.status)
                assertEquals(label, exit, parsed.exitCode)
                assertEquals(label, body.getAsJsonArray("checks").size(), parsed.checks.size)
            }
        }
    }
}
