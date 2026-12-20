package com.focuslock.app.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.util.concurrent.Executors

data class LogEntry(val time: Long, val pkg: String, val kind: String, val detail: String)

/** Small persisted ring buffer (last 200 entries) used by the Diagnostics screen. */
object EventLog {
    private const val MAX = 200
    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries
    private val _debounced = MutableStateFlow(0)
    val debounced: StateFlow<Int> = _debounced

    @Volatile private var file: File? = null
    private val io = Executors.newSingleThreadExecutor()

    @Synchronized
    fun init(ctx: Context) {
        if (file != null) return
        val f = File(ctx.applicationContext.filesDir, "events.log")
        file = f
        if (f.exists()) {
            val loaded = runCatching { f.readLines().mapNotNull(::parse) }.getOrDefault(emptyList())
            _entries.value = loaded.take(MAX)
        }
    }

    fun add(pkg: String, kind: String, detail: String) {
        val e = LogEntry(System.currentTimeMillis(), pkg, kind, detail.replace('\t', ' ').replace('\n', '¶'))
        _entries.update { (listOf(e) + it).take(MAX) }
        persist()
    }

    fun countDebounce() = _debounced.update { it + 1 }

    fun clear() {
        _entries.value = emptyList()
        _debounced.value = 0
        persist()
    }

    private fun persist() {
        val f = file ?: return
        val snap = _entries.value
        io.execute {
            runCatching {
                f.writeText(snap.joinToString("\n") { "${it.time}\t${it.pkg}\t${it.kind}\t${it.detail}" })
            }
        }
    }

    private fun parse(line: String): LogEntry? {
        val p = line.split('\t', limit = 4)
        if (p.size < 4) return null
        val t = p[0].toLongOrNull() ?: return null
        return LogEntry(t, p[1], p[2], p[3])
    }
}
