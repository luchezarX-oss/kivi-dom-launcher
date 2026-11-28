package ru.kivi.dom

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

/**
 * Обычный RecyclerView прокручивается к элементу под фокусом рывком.
 * Эти менеджеры просят прокрутку плавно — тогда пульт двигает ряд мягко,
 * а не перескакивает.
 */
class SmoothLinearLayoutManager(context: Context) :
    LinearLayoutManager(context, HORIZONTAL, false) {

    override fun requestChildRectangleOnScreen(
        parent: RecyclerView,
        child: View,
        rect: Rect,
        immediate: Boolean,
        focusedChildVisible: Boolean
    ): Boolean = super.requestChildRectangleOnScreen(parent, child, rect, false, focusedChildVisible)
}

class SmoothGridLayoutManager(context: Context, spanCount: Int) :
    GridLayoutManager(context, spanCount) {

    override fun requestChildRectangleOnScreen(
        parent: RecyclerView,
        child: View,
        rect: Rect,
        immediate: Boolean,
        focusedChildVisible: Boolean
    ): Boolean = super.requestChildRectangleOnScreen(parent, child, rect, false, focusedChildVisible)
}
