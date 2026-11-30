package dev.websign.sillbeam

import com.intellij.ui.JBSplitter
import kotlin.math.abs

/** Fits short content initially; explicit splitter adjustments keep their native proportion. */
internal class ContentSizedSplitter(
    private val contentHeight: (Int) -> Int,
    private val reservedHeight: () -> Int,
) : JBSplitter(true) {
    private var ready = false
    private var layingOut = false
    private var manuallyAdjusted = false
    init { ready = true }

    override fun setProportion(value: Float) {
        if (ready && !layingOut && value != proportion) manuallyAdjusted = true
        super.setProportion(value)
    }

    override fun doLayout() {
        layingOut = true
        try {
            val available = height - dividerWidth
            if (!manuallyAdjusted && firstComponent != null && secondComponent != null && available > 0) {
                val minimum = firstComponent.minimumSize.height.coerceIn(1, available)
                val maximum = maxOf(minimum, available - reservedHeight())
                val requested = contentHeight(width).coerceIn(minimum, maximum)
                val fitted = (requested.toFloat() / available).coerceIn(0.01f, 0.99f)
                if (abs(proportion - fitted) > 0.0001f) super.setProportion(fitted)
            }
            super.doLayout()
        } finally { layingOut = false }
    }
}
