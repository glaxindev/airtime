package app.airtime.tv

import app.airtime.check.CheckActivity

class MainActivity : CheckActivity(tv = true, BuildConfig.TEST_SERVER, BuildConfig.VERSION_NAME, BuildConfig.INCLUDE_FREE_CHANNELS)
