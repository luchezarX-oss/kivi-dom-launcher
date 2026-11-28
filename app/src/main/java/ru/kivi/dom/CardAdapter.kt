package ru.kivi.dom

import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView

class CardAdapter(
    private val metrics: Metrics,
    private val withAdd: Boolean,
    private val onClick: (AppEntry) -> Unit,
    private val onLongClick: (AppEntry) -> Unit,
    private val onAdd: () -> Unit
) : RecyclerView.Adapter<CardAdapter.Holder>() {

    private val items = ArrayList<AppEntry>()

    fun submit(list: List<AppEntry>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    fun entryAt(position: Int): AppEntry? = items.getOrNull(position)

    override fun getItemCount(): Int = items.size + if (withAdd) 1 else 0

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val card = AppCardView(parent.context)
        val params = RecyclerView.LayoutParams(metrics.cardWidth, metrics.cardHeight)
        params.marginEnd = metrics.gap
        card.layoutParams = params
        return Holder(card)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val card = holder.itemView as AppCardView

        if (withAdd && position == items.size) {
            card.bindAdd()
            card.setOnClickListener { onAdd() }
            card.setOnLongClickListener(null)
            return
        }

        val entry = items[position]
        card.setEdgeFlags(
            first = position == 0,
            last = position == itemCount - 1
        )
        card.bind(
            entry,
            metrics.cardWidth,
            metrics.bannerHeight,
            metrics.cornerRadius
        )
        card.setOnClickListener { onClick(entry) }
        card.setOnLongClickListener {
            onLongClick(entry)
            true
        }
    }

    class Holder(view: View) : RecyclerView.ViewHolder(view)
}
