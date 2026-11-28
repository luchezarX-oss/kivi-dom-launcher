package ru.kivi.dom

import android.app.Dialog
import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

class SearchDialog(
    context: Context,
    private val apps: List<AppEntry>,
    private val onPick: (AppEntry) -> Unit
) : Dialog(context) {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.dialog_search)

        val ctx = context
        window?.setBackgroundDrawable(ColorDrawable(0xFF171717.toInt()))

        val input = findViewById<EditText>(R.id.searchInput)
        val empty = findViewById<TextView>(R.id.searchEmpty)
        val results = findViewById<RecyclerView>(R.id.searchResults)

        val adapter = RowAdapter(ctx.dp(36)) { entry ->
            onPick(entry)
            dismiss()
        }
        results.layoutManager = LinearLayoutManager(ctx)
        results.adapter = adapter
        results.itemAnimator = null
        adapter.submit(apps)

        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val query = s?.toString()?.trim().orEmpty()
                val filtered = if (query.isEmpty()) {
                    apps
                } else {
                    apps.filter { it.label.contains(query, ignoreCase = true) }
                }
                adapter.submit(filtered)
                empty.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
            }
        })

        input.requestFocus()
    }

    override fun onStart() {
        super.onStart()
        val dm = context.resources.displayMetrics
        window?.setLayout((dm.widthPixels * 0.72f).toInt(), (dm.heightPixels * 0.78f).toInt())
    }
}
