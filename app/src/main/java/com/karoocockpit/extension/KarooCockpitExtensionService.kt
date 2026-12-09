package com.karoocockpit.extension

import android.content.res.Configuration
import com.karoocockpit.data.CockpitRideRepository
import io.hammerhead.karooext.extension.DataTypeImpl
import io.hammerhead.karooext.extension.KarooExtension

class KarooCockpitExtensionService : KarooExtension(EXTENSION_ID, EXTENSION_VERSION) {

    override val types: List<DataTypeImpl> by lazy {
        listOf(CockpitDataType(extension))
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        CockpitRideRepository.getInstance(this).onConfigurationChanged(newConfig)
    }

    companion object {
        const val EXTENSION_ID = "karoo-cockpit"
        const val EXTENSION_VERSION = "1.2.0"
    }
}
