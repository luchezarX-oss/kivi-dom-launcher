package ru.kivi.dom

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

class PickerDialog(
    context: Context,
    private val apps: List<AppEntry>,
    private val onPick: (AppEntry) -> Unit
) : Dialog(context) {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.dialog_picker)

        val ctx = context
        window?.setBackgroundDrawable(ColorDrawable(0xFF171717.toInt()))

        val adapter = CardAdapter(
            metrics = Metrics(ctx),
            withAdd = false,
            onClick = { entry ->
                onPick(entry)
                dismiss()
            },
            onLongClick = {},
            onAdd = {}
        )
        adapter.submit(apps)

        val grid = findViewById<RecyclerView>(R.id.pickerGrid)
        grid.layoutManager = GridLayoutManager(ctx, 6)
        grid.adapter = adapter
        grid.itemAnimator = null
    }

    override fun onStart() {
        super.onStart()
        val dm = context.resources.displayMetrics
        window?.setLayout((dm.widthPixels * 0.86f).toInt(), (dm.heightPixels * 0.80f).toInt())
    }
}
