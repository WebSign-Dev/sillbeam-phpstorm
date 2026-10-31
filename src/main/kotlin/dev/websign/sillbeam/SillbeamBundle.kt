package dev.websign.sillbeam

import com.intellij.DynamicBundle
import org.jetbrains.annotations.PropertyKey

object SillbeamBundle : DynamicBundle("messages.SillbeamBundle") {
    fun message(@PropertyKey(resourceBundle = "messages.SillbeamBundle") key: String, vararg params: Any): String = getMessage(key, *params)
}
