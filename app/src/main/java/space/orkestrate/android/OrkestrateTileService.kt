package space.orkestrate.android

import android.content.Intent
import android.service.quicksettings.TileService

/** Quick Settings tile launching the QuickSend sheet. */
class OrkestrateTileService : TileService() {
  override fun onClick() {
    val intent = Intent(this, QuickSendActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (android.os.Build.VERSION.SDK_INT >= 34) {
      startActivityAndCollapse(intent)
    } else {
      @Suppress("DEPRECATION")
      startActivityAndCollapse(intent)
    }
  }
}
