package com.citymesh.poc.run

import com.citymesh.poc.contract.RunHeader
import com.citymesh.poc.contract.RunLog

/** Records openRun/closeRun. */
class FakeRunLog : RunLog {
    val headers = mutableListOf<RunHeader>()
    var closed = 0

    override fun openRun(header: RunHeader) {
        headers += header
    }

    override fun closeRun() {
        closed++
    }
}
