package ru.kivi.dom

import android.content.Context

fun Context.dp(value: Number): Int =
    (value.toFloat() * resources.displayMetrics.density + 0.5f).toInt()
