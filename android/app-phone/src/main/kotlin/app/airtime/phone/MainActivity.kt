package app.airtime.phone

import app.airtime.check.CheckActivity

class MainActivity : CheckActivity(tv = false, BuildConfig.TEST_SERVER, BuildConfig.VERSION_NAME, BuildConfig.INCLUDE_FREE_CHANNELS)
