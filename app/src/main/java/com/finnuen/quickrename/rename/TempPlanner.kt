package com.finnuen.quickrename.rename

import java.util.Locale

/** One rename the batch is about to perform, in one folder. */
data class Move(
  val id: String,
  val parentId: String,
  val from: String,
  val to: String,
)

/**
 * Which renames cannot run directly because the name they want is still held by another
 * file in the same batch (a swap, a chain, or a case-only rename on a case-insensitive
 * provider). Those go through a temporary name first, which is what stops `A -> B, B -> A`
 * from destroying one of the two files.
 */
object TempPlanner {

  fun needsTemp(moves: List<Move>): List<Boolean> {
    val byName = moves.associateBy {
      it.parentId + '\u0000' + it.from.lowercase(Locale.ROOT)
    }
    return moves.map { move ->
      if (move.to == move.from) return@map false
      if (move.to.lowercase(Locale.ROOT) == move.from.lowercase(Locale.ROOT)) return@map true
      val holder = byName[move.parentId + '\u0000' + move.to.lowercase(Locale.ROOT)]
      holder != null && holder.id != move.id
    }
  }
}
