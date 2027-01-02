package io.github.aedev.flow.data.profile

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Runs post-switch cleanup from Application once after a profile switch.
 */
@Singleton
class PostSwitchWork
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        suspend fun runIfSwitched() {
            ActiveProfile.registry(context).finishPostSwitch()
        }
    }
