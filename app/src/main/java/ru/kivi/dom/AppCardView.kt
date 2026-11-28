package ru.kivi.dom

import android.content.Context
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Карточка приложения в пропорциях стока: баннер 16:9 + полоса подписи,
 * которая появляется только под фокусом. Фокус — масштаб 1.292 и подъём,
 * ровно как в animator/app_animator оригинального лаунчера.
 */
class AppCardView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private val iconView: ImageView
    private val titleView: TextView
    private val placeholder: Drawable?

    var boundLabel: String = ""
        private set

    private var longPressHandled = false
    private var pivotAtStart = false
    private var pivotAtEnd = false

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        background = context.getDrawable(R.drawable.bg_card)
        isFocusable = true
        isFocusableInTouchMode = false
        descendantFocusability = FOCUS_BLOCK_DESCENDANTS

        LayoutInflater.from(context).inflate(R.layout.view_app_card, this, true)
        iconView = findViewById(R.id.icon)
        titleView = findViewById(R.id.title)
        placeholder = context.getDrawable(R.drawable.bg_placeholder)

        setOnFocusChangeListener { _, focused ->
            applyPivot()

            animate()
                .scaleX(if (focused) FOCUS_SCALE else 1f)
                .scaleY(if (focused) FOCUS_SCALE else 1f)
                .setDuration(FOCUS_DURATION)
                .setInterpolator(DecelerateInterpolator(1.6f))
                .withLayer()
                .start()

            elevation = if (focused) resources.displayMetrics.density * 8f else 0f

            titleView.animate().cancel()
            if (focused) {
                titleView.visibility = View.VISIBLE
                titleView.animate().alpha(1f).setDuration(FOCUS_DURATION).start()
            } else {
                titleView.animate().alpha(0f).setDuration(FOCUS_DURATION).withEndAction {
                    if (!isFocused) titleView.visibility = View.INVISIBLE
                }.start()
            }
        }
    }

    /** Первая карточка растёт вправо, последняя — влево, как в стоковом лаунчере. */
    fun setEdgeFlags(first: Boolean, last: Boolean) {
        pivotAtStart = first
        pivotAtEnd = last
    }

    private fun applyPivot() {
        pivotX = when {
            pivotAtStart -> 0f
            pivotAtEnd -> width.toFloat()
            else -> width / 2f
        }
    }

    private fun resetFocusState() {
        animate().cancel()
        scaleX = 1f
        scaleY = 1f
        elevation = 0f
        titleView.animate().cancel()
        titleView.alpha = 0f
        titleView.visibility = View.INVISIBLE
    }

    fun bind(entry: AppEntry, widthPx: Int, heightPx: Int, cornerRadiusPx: Float) {
        resetFocusState()
        boundLabel = entry.label
        titleView.text = entry.label
        iconView.tag = entry.key
        iconView.setImageDrawable(null)
        iconView.background = null

        IconLoader.load(context, entry, widthPx, heightPx, cornerRadiusPx) { bitmap ->
            if (iconView.tag != entry.key) return@load
            if (bitmap != null) {
                iconView.setImageBitmap(bitmap)
            } else {
                iconView.background = placeholder
            }
        }
    }

    fun bindAdd() {
        resetFocusState()
        boundLabel = "+"
        titleView.text = context.getString(R.string.add_app)
        iconView.tag = null
        iconView.background = null
        iconView.setImageResource(R.drawable.ic_plus)
    }

    /**
     * Долгое нажатие на пульте приходит повторами KEYCODE_DPAD_CENTER,
     * поэтому обрабатываем его вручную. Кнопка «Меню» делает то же самое.
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            return performLongClick()
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER) {
            if (event.repeatCount == 0) {
                longPressHandled = false
            } else if (!longPressHandled) {
                longPressHandled = true
                return performLongClick()
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private companion object {
        const val FOCUS_SCALE = 1.292f
        const val FOCUS_DURATION = 180L
    }
}
