package com.h4ckm310n.s5w2c

import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

enum class LogLevel { DEBUG, ERROR }

data class LogItem(
    val id: Long,
    val level: LogLevel,
    val content: String
)

object Logger {
    private const val logTag = "S5W2C"
    private var nextLogId = 0L
    val items = mutableStateListOf<LogItem>()

    fun log(content: String) {
        MainScope().launch(Dispatchers.Main) {
            Log.d(logTag, content)
            items.add(LogItem(nextLogId++, LogLevel.DEBUG, content))
        }
    }

    fun err(content: String) {
        MainScope().launch(Dispatchers.Main) {
            Log.e(logTag, content)
            items.add(LogItem(nextLogId++, LogLevel.ERROR, content))
        }
    }

    fun clearLogs() {
        MainScope().launch(Dispatchers.Main) {
            items.clear()
        }
    }
}
