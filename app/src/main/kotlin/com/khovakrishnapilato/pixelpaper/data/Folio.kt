package com.khovakrishnapilato.pixelpaper.data

/** Leaves are counted, not pages: each has a front (recto) and a back (verso). Side 0 is 1r, side 1 is 1v. */
@JvmInline
value class Folio(val side: Int) {
    val next: Folio get() = Folio(side + 1)

    override fun toString(): String = "${side / 2 + 1}${if (side % 2 == 0) "r" else "v"}"

    /** The name a photograph gets: "Ms. 12, c. 4r". */
    fun label(shelfmark: String): String = "$shelfmark, c. $this"

    companion object {
        private val PATTERN = Regex("""(\d{1,5})([rv]?)""")

        fun parse(text: String): Folio? {
            val (leaf, side) = PATTERN.matchEntire(text.trim().lowercase())?.destructured ?: return null
            val number = leaf.toInt()
            return if (number < 1) null else Folio((number - 1) * 2 + if (side == "v") 1 else 0)
        }
    }
}
