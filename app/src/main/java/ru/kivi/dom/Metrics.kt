package ru.kivi.dom

import android.content.Context

/**
 * Единственный источник правды по геометрии карточек.
 *
 * Входных чисел всего четыре (колонки, отступы, высота подписи, радиус),
 * остальное считается. При ширине 1280px выходят ровно стоковые значения:
 * карточка 128px, баннер 72px, карточка целиком 93px.
 */
class Metrics(context: Context) {

    private val resources = context.resources

    val columns = 7
    val edge = resources.getDimensionPixelSize(R.dimen.edge)
    val gap = resources.getDimensionPixelSize(R.dimen.row_gap)
    val labelHeight = resources.getDimensionPixelSize(R.dimen.label_height)
    val cornerRadius = resources.getDimensionPixelSize(R.dimen.card_corner).toFloat()

    val cardWidth: Int
    val bannerHeight: Int
    val cardHeight: Int

    init {
        val available = resources.displayMetrics.widthPixels - edge * 2
        cardWidth = (available - gap * (columns - 1)) / columns
        bannerHeight = (cardWidth * 9) / 16
        cardHeight = bannerHeight + labelHeight
    }
}
