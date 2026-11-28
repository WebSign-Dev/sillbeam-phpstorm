package dev.websign.sillbeam

import com.intellij.util.messages.Topic

interface SillbeamListener {
    fun showDiagnosis(owner: Snapshot, id: String) {}
    fun changed() {}
    fun invalidated() {}
}
object SillbeamEvents { val TOPIC: Topic<SillbeamListener> = Topic.create("Sillbeam project state", SillbeamListener::class.java) }
