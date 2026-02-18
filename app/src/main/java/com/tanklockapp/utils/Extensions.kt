package com.tanklockapp.utils

import android.content.Context
import android.widget.Toast
import com.google.android.material.snackbar.Snackbar
import android.view.View

fun Context.toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
fun Context.toastLong(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

fun View.snack(msg: String, duration: Int = Snackbar.LENGTH_SHORT) =
    Snackbar.make(this, msg, duration).show()

fun View.snackLong(msg: String) = Snackbar.make(this, msg, Snackbar.LENGTH_LONG).show()

object SessionManager {
    var currentUserId: String = "admin"
    var isLoggedIn: Boolean = false
}
