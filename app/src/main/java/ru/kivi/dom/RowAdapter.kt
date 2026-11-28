package ru.kivi.dom

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class RowAdapter(
    private val iconSizePx: Int,
    private val onClick: (AppEntry) -> Unit
) : RecyclerView.Adapter<RowAdapter.Holder>() {

    private val items = ArrayList<AppEntry>()

    fun submit(list: List<AppEntry>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_row, parent, false)
        return Holder(view)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val entry = items[position]
        holder.label.text = entry.label
        holder.icon.tag = entry.key
        holder.icon.setImageDrawable(null)
        holder.icon.background = holder.icon.context.getDrawable(R.drawable.bg_placeholder)

        IconLoader.load(holder.itemView.context, entry, iconSizePx, iconSizePx, 0f) { bitmap ->
            if (holder.icon.tag != entry.key) return@load
            if (bitmap != null) {
                holder.icon.background = null
                holder.icon.setImageBitmap(bitmap)
            }
        }

        holder.itemView.setOnClickListener { onClick(entry) }
    }

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val icon: ImageView = view.findViewById(R.id.rowIcon)
        val label: TextView = view.findViewById(R.id.rowLabel)
    }
}
