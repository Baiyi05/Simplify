package com.simplify.app.data.auth

import com.simplify.app.data.session.Session
import com.simplify.app.data.session.SessionMode

/** Room stores UI state, not credentials. A persisted real account needs the matching SDK session. */
object AuthRestoration {
    fun reconcile(saved: Session, user: User?): Session = when {
        saved.mode != SessionMode.Google || saved.userId == null -> saved // demo / legacy local profile
        user?.id == saved.userId -> saved.copy(name = user.name)
        else -> Session(SessionMode.None)
    }
}
