package pt.paulinoo.dbotkt.ui

import pt.paulinoo.dbotkt.audio.ActionResult

/** Explains why an action was not carried out, or returns null when it was. */
fun ActionResult.problem(): String? =
    when (this) {
        ActionResult.SUCCESS -> null
        ActionResult.NO_PLAYER -> "There is no active player in this server."
        ActionResult.NOTHING_PLAYING -> "Nothing is currently playing."
        ActionResult.EMPTY_QUEUE -> "The queue is empty."
        ActionResult.INVALID_POSITION -> "That queue position is not valid."
        ActionResult.NOT_SEEKABLE -> "This track cannot be seeked."
        ActionResult.INVALID_TIME -> "That time is past the end of the track."
    }
