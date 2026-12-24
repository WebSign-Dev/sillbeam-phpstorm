package dev.websign.sillbeam

import com.intellij.DynamicBundle
import org.jetbrains.annotations.PropertyKey

object SillbeamBundle {
    private const val BUNDLE = "messages.SillbeamBundle"
    private val bundle = DynamicBundle(SillbeamBundle::class.java, BUNDLE)

    fun message(@PropertyKey(resourceBundle = BUNDLE) key: String, vararg params: Any): String =
        bundle.getMessage(key, *params)
}
