package com.karoocockpit.simulator

import com.itl.karoo.simulator.BaseKarooSimulatorActivity
import com.itl.karoo.simulator.KarooSimulatorPlugin

class CockpitSimulatorActivity : BaseKarooSimulatorActivity() {
    override val plugin: KarooSimulatorPlugin = CockpitSimulatorPlugin()
}
