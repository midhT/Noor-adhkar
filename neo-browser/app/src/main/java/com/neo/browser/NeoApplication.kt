package com.neo.browser

import android.app.Application
import com.neo.browser.data.NeoDatabase

class NeoApplication : Application() {
    val database: NeoDatabase by lazy { NeoDatabase.getInstance(this) }
}
