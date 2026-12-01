package com.khovakrishnapilato.pixelpaper.data.edit

/** What an edit is at one moment: the recipe, and the marks before they have a file. */
data class Edit(val recipe: Recipe = Recipe(), val marks: List<Mark> = emptyList())

/** Every step since the editor was opened. Immutable, so it can be observed as one value. */
data class EditHistory(val steps: List<Edit>, val index: Int) {
    val current: Edit get() = steps[index]
    val canUndo: Boolean get() = index > 0
    val canRedo: Boolean get() = index < steps.lastIndex
    val isChanged: Boolean get() = current != steps.first()

    fun push(edit: Edit): EditHistory {
        if (edit == current) return this
        val kept = (steps.take(index + 1) + edit).let {
            if (it.size >
                LIMIT
            ) {
                listOf(it.first()) + it.takeLast(LIMIT - 1)
            } else {
                it
            }
        }
        return EditHistory(kept, kept.lastIndex)
    }

    fun undo(): EditHistory = if (canUndo) copy(index = index - 1) else this

    fun redo(): EditHistory = if (canRedo) copy(index = index + 1) else this

    companion object {
        const val LIMIT = 100

        fun of(edit: Edit) = EditHistory(listOf(edit), 0)
    }
}
