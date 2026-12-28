package app.plainwright.photo.model

/** An edit with everything before it, for Undo, and everything taken back, for Redo. */
data class History<T>(val now: T, val past: List<T> = emptyList(), val future: List<T> = emptyList()) {
    val canUndo: Boolean get() = past.isNotEmpty()
    val canRedo: Boolean get() = future.isNotEmpty()

    /** A new edit. Doing nothing isn't one, and it ends what could be redone. */
    fun then(next: T): History<T> = if (next == now) this else History(next, (past + now).takeLast(LIMIT))

    fun undo(): History<T> = if (canUndo) History(past.last(), past.dropLast(1), listOf(now) + future) else this

    fun redo(): History<T> = if (canRedo) History(future.first(), past + now, future.drop(1)) else this

    private companion object {
        const val LIMIT = 100
    }
}
