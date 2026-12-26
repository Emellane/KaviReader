package com.kavita.android

import android.app.Application
import com.kavita.android.data.KavitaAppContainer

class KavitaApplication : Application() {
    val container: KavitaAppContainer by lazy { KavitaAppContainer(this) }
}
