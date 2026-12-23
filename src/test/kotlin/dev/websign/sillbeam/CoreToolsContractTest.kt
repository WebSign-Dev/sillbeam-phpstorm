package dev.websign.sillbeam

import org.junit.Assert.*
import org.junit.Test

class CoreToolsContractTest {
    @Test fun doctorPreservesRepeatedCheckIdentitiesAndCoreVerdicts() {
        for ((exit, status) in listOf("verified", "action required", "not verified").withIndex()) {
            val report = """{"schema_version":1,"status":"$status","exit_code":$exit,"summary":{"verified":${if(exit==0) 2 else 0},"action required":${if(exit==1) 2 else 0},"not verified":${if(exit==2) 2 else 0}},"checks":[{"id":"console.adapter","status":"$status","description":"Original","detail":"Core detail"},{"id":"console.adapter","status":"$status","description":"Original","detail":"Core detail"}],"errors":[]}"""
            val parsed = DoctorParser.parse(report, exit)
            assertEquals(status, parsed.status); assertEquals(2, parsed.checks.size)
            assertEquals("Core detail", parsed.checks[1].detail)
            assertThrows(IllegalArgumentException::class.java) { DoctorParser.parse(report, (exit + 1) % 3) }
        }
    }
    @Test fun graphExitCodesDistinguishDiagnosticsUsageAndRendererFailure() {
        for (exit in 0..2) GraphSvg.checkExit(exit)
        for (exit in listOf(-1, 3, 4, 5)) assertThrows(IllegalArgumentException::class.java) { GraphSvg.checkExit(exit) }
    }
    @Test fun acceptsRealCoreSvgAndRejectsMalformedActiveOrExternalDocuments() {
        GraphSvg.validate(javaClass.getResource("/auxiliary/core-architecture.svg")!!.readText())
        val root = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"100\" height=\"100\">"
        for (fragment in listOf("<script>alert(1)</script>", "<foreignObject/>", "<image href=\"https://example.com\"/>", "<rect onclick=\"x()\"/>", "<style>@import 'x';</style>", "<a href=\"&#104;ttps://example.com\"/>", "<style>.x{fill:url(https://example.com)}</style>", "<g></svg>", "<text>&unknown;</text>")) {
            assertThrows(fragment, IllegalArgumentException::class.java) { GraphSvg.validate(root + fragment + "</svg>") }
        }
        for (svg in listOf("<!DOCTYPE svg [<!ENTITY x SYSTEM 'file:///etc/passwd'>]>" + root + "</svg>", "<svg xmlns='urn:wrong'/>", root + "</svg><svg/>", "<?xml-stylesheet href='file:///etc/passwd'?>" + root + "</svg>"))
            assertThrows(IllegalArgumentException::class.java) { GraphSvg.validate(svg) }
    }

    @Test fun graphOutputCannotFollowSymlinksAndCleanupNeverFollowsThem() {
        val directory = java.nio.file.Files.createTempDirectory("sillbeam-output")
        val outside = java.nio.file.Files.createTempDirectory("sillbeam-outside")
        val original = java.nio.file.Files.writeString(outside.resolve("original.svg"), "<svg xmlns=\"http://www.w3.org/2000/svg\"/>")
        java.nio.file.Files.createSymbolicLink(directory.resolve("architecture.svg"), original)
        assertThrows(IllegalArgumentException::class.java) { GraphSvg.readOutput(directory, directory.resolve("architecture.svg")) }
        GraphSvg.removeDirectory(directory)
        assertTrue(java.nio.file.Files.isRegularFile(original))
        assertFalse(java.nio.file.Files.exists(directory))
    }
    @Test fun svgNativeRasterDimensionsAreBoundedBeforeRendering() {
        for (dimension in listOf("1e9", "1000000pt", "Infinity", "-1", "200000%"))
            assertThrows(IllegalArgumentException::class.java) { GraphSvg.validate("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"$dimension\" height=\"100\"/>") }
        val root = "<svg xmlns=\"http://www.w3.org/2000/svg\""
        for (svg in listOf("$root viewBox='0 0 90000 90000'/>", "$root width='100%' height='100%' viewBox='0 0 90000 90000'/>",
            "$root width='10' height='10' style='width/**/:90000px;height/**/:90000px'/>",
            "$root width='10' height='10' style='/**/width:90000px;/**/height:90000px'/>",
            "$root width='10' height='10'><style>svg{width/**/:90000px;height/**/:90000px}</style></svg>"))
            assertThrows(svg, IllegalArgumentException::class.java) { GraphSvg.validate(svg) }
        GraphSvg.validate("$root width='10' height='10' viewBox='0 0 90000 90000'/>")
    }

    @Test fun doctorRejectsSchemaInconsistencyAndMalformedJson() {
        val json = """{"schema_version":1,"status":"verified","exit_code":0,"summary":{"verified":1,"action required":0,"not verified":0},"checks":[{"id":"bundle.registration","status":"verified","description":"Bundle","detail":""}],"errors":[]}"""
        assertEquals("verified", DoctorParser.parse(json, 0).status)
        for (invalid in listOf("not JSON", json.replace("\"verified\":1", "\"verified\":-1"), json.replace("\"errors\":[]", "\"errors\":[{\"code\":\"doctor.execution\",\"message\":\"Core error\"}]")))
            assertThrows(IllegalArgumentException::class.java) { DoctorParser.parse(invalid, 0) }
    }
}
