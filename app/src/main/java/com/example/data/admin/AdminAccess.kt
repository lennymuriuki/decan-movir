package com.example.data.admin

import com.google.firebase.auth.FirebaseUser

/**
 * Single source of truth for Decan Movie administrator authorization.
 * Server-side Firestore rules enforce the exact same verified email check.
 */
object AdminAccess {
  const val ADMIN_EMAIL: String = "lennymuriuki7@gmail.com"

  fun isAdminEmail(email: String?, isEmailVerified: Boolean): Boolean {
    if (!isEmailVerified || email.isNullOrBlank()) return false
    return email.trim().equals(ADMIN_EMAIL, ignoreCase = true)
  }

  fun isAdmin(user: FirebaseUser?): Boolean {
    if (user == null) return false
    return isAdminEmail(email = user.email, isEmailVerified = user.isEmailVerified)
  }
}
