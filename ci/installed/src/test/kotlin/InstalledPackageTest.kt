import com.intellij.ide.plugins.PluginManagerCore
import com.intellij.openapi.extensions.PluginId
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.zip.ZipFile

/** Confirms that the IDE loads the unmodified candidate's JARs from its installed plugin directory. */
class InstalledPackageTest : BasePlatformTestCase() {
    fun testExactCandidateIsInstalledAndRegistered() {
        val pluginId = PluginId.getId("dev.websign.sillbeam")
        assertTrue("Candidate must be loaded", pluginId in PluginManagerCore.getLoadedPluginIds())
        val plugin = PluginManagerCore.getPlugin(pluginId)!!
        val installed = plugin.pluginPath
        val type = plugin.pluginClassLoader!!.loadClass("dev.websign.sillbeam.AnalysisService")
        assertEquals(plugin.pluginClassLoader, type.classLoader)
        val resource = type.getResource("AnalysisService.class")!!
        assertEquals("jar", resource.protocol)
        val origin = Path.of(java.net.URI.create(resource.toExternalForm().removePrefix("jar:").substringBefore("!/")))
        assertTrue("Production class must originate in installed ZIP: $origin", origin.startsWith(installed))
        val digest = MessageDigest.getInstance("SHA-256")
        ZipFile(System.getProperty("sillbeam.candidate.zip")).use { zip ->
            val jars = zip.entries().asSequence().filter { it.name.endsWith(".jar") }.toList()
            assertFalse(jars.isEmpty())
            for (entry in jars) {
                val relative = entry.name.substringAfter('/')
                assertTrue("Installed JAR absent: $relative", Files.isRegularFile(installed.resolve(relative)))
                assertTrue("Installed JAR differs: $relative", digest.digest(zip.getInputStream(entry).readBytes())
                    .contentEquals(digest.digest(Files.readAllBytes(installed.resolve(relative)))))
            }
        }
    }
}
