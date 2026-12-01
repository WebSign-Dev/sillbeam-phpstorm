package dev.websign.sillbeam

import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import java.util.concurrent.CancellationException

class ApplicationFilesTest {
    private fun app(root: Path, vendor: String = "vendor"): Path {
        Files.createDirectories(root.resolve("bin")); Files.writeString(root.resolve("bin/console"), "<?php")
        Files.writeString(root.resolve("composer.json"), """{"config":{"vendor-dir":"$vendor"}}""")
        Files.createDirectories(root.resolve("$vendor/composer"))
        Files.writeString(root.resolve("$vendor/composer/installed.json"), """[{"name":"websign-dev/sillbeam-core","version":"v0.3.0"}]""")
        Files.createDirectories(root.resolve("$vendor/websign-dev/sillbeam-core"))
        Files.writeString(root.resolve("$vendor/websign-dev/sillbeam-core/composer.json"), """{"name":"websign-dev/sillbeam-core"}""")
        return root
    }
    @Test fun discoversNestedApplicationsAcrossOverlappingRootsAndSkipsCustomVendorsAndSymlinks() {
        val root = Files.createTempDirectory("sillbeam-monorepo").toRealPath()
        val a = app(Files.createDirectories(root.resolve("apps/a")), "lib/deps")
        val b = app(Files.createDirectories(root.resolve("apps/b")))
        app(Files.createDirectories(a.resolve("lib/deps/example")))
        app(Files.createDirectories(root.resolve("node_modules/hidden")))
        val outside = app(Files.createTempDirectory("sillbeam-outside").toRealPath())
        Files.createSymbolicLink(root.resolve("linked"), outside)
        val found = CoreDetector.discover(listOf(root, a))
        assertEquals(setOf(a.toRealPath(), b.toRealPath()), found.applications.map { it.root }.toSet())
        assertEquals(a.resolve("lib/deps").toRealPath(), found.applications.first { it.root == a }.vendor)
        Files.delete(b.resolve("bin/console")); Files.createSymbolicLink(b.resolve("bin/console"), outside.resolve("bin/console"))
        assertNull(CoreDetector.application(b))
        assertThrows(CancellationException::class.java) { CoreDetector.discover(listOf(root)) { true } }
    }
    @Test fun discoveryIsDepthBoundedButAnExplicitDeepRootWorks() {
        val root = Files.createTempDirectory("sillbeam-depth").toRealPath()
        var deep = root
        repeat(9) { deep = Files.createDirectory(deep.resolve("level")) }
        app(deep)
        assertTrue(CoreDetector.discover(listOf(root)).applications.isEmpty())
        assertEquals(deep.toRealPath(), CoreDetector.application(deep)!!.root)
    }
    @Test fun savedContentFingerprintSharesWatchPolicyAndNeverRetainsEnvironmentValues() {
        val root = app(Files.createTempDirectory("sillbeam-evidence").toRealPath(), "deps")
        val application = CoreDetector.application(root)!!
        val empty = Fingerprint.capture(application)
        fun write(name: String, value: String) {
            Files.createDirectories(root.resolve(name).parent); Files.writeString(root.resolve(name), value)
        }
        for (name in listOf(".env", ".env.local", ".env.dev", ".env.prod", ".env.test", ".env.staging.local", ".env.local.php", "config/test.XML", "config/test.yml", "resources/test.json", "assets/deps.lock", "bin/console")) {
            assertTrue(name, SourceFiles.isRelevant(application, root.resolve(name)))
            write(name, "PRIVATE_TEST_VALUE=first")
            val first = Fingerprint.capture(application)
            write(name, "PRIVATE_TEST_VALUE=other")
            Files.setLastModifiedTime(root.resolve(name), FileTime.fromMillis(1000))
            assertNotEquals(first.fingerprint, Fingerprint.capture(application).fingerprint)
            write(name, "PRIVATE_TEST_VALUE=first")
            assertEquals(first.fingerprint, Fingerprint.capture(application).fingerprint)
            assertFalse(first.contents.keys.any { it.fileName.toString().startsWith(".env") })
            Files.delete(root.resolve(name))
        }
        val beforeIgnored = Fingerprint.capture(application)
        for (name in listOf("notes.txt", "var/cache/a.php", "deps/library.php", "vendor/test.php", "build/test.php", "dist/test.php", "node_modules/x.php", ".vscode/settings.json", ".idea/settings.json")) {
            assertFalse(name, SourceFiles.isRelevant(application, root.resolve(name)))
            write(name, "ignored")
        }
        assertEquals(beforeIgnored.fingerprint, Fingerprint.capture(application).fingerprint)
        write("src/Foo.php", "<?php\r\n// foo\r\n")
        val php = Fingerprint.capture(application)
        assertEquals("<?php\n// foo\n", php.contents[root.resolve("src/Foo.php")])
        assertTrue(SourceFiles.changed(application, root.resolve("src"), true, php.directories))
        Files.createSymbolicLink(root.resolve("symlink.php"), root.resolve("src/Foo.php"))
        assertEquals(php.fingerprint, Fingerprint.capture(application).fingerprint)
        assertNotEquals(empty.fingerprint, php.fingerprint)
        assertThrows(CancellationException::class.java) { Fingerprint.capture(application) { true } }
    }

    @Test fun hashOnlyFollowupCapturesKeepIdenticalEvidenceWithoutRetainingPhpText() {
        val root = app(Files.createTempDirectory("sillbeam-hash-only").toRealPath())
        Files.createDirectories(root.resolve("src"))
        Files.writeString(root.resolve("src/Example.php"), "<?php\r\n// saved editor evidence\r\n")
        Files.writeString(root.resolve(".env.local.php"), "PRIVATE_TEST_VALUE=not-editor-text")
        val application = CoreDetector.application(root)!!
        val full = Fingerprint.capture(application)
        assertEquals("<?php\n// saved editor evidence\n", full.contents[root.resolve("src/Example.php")])
        val hashOnly = Fingerprint.capture(application, retainEditorContents = false)
        assertEquals(full.fingerprint, hashOnly.fingerprint)
        assertEquals(full.directories, hashOnly.directories)
        assertTrue("Follow-up checks need only byte hashes, not a second PHP text snapshot", hashOnly.contents.isEmpty())
        Files.writeString(root.resolve("src/Example.php"), "<?php\n// changed\n")
        assertNotEquals(full.fingerprint, Fingerprint.capture(application, retainEditorContents = false).fingerprint)
        assertThrows(CancellationException::class.java) { Fingerprint.capture(application, retainEditorContents = false) { true } }
    }
}
