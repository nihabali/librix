package com.example.download

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.LibrixApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DownloadActionReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val taskId = intent.getStringExtra(EXTRA_TASK_ID) ?: return
    val app = context.applicationContext as? LibrixApplication ?: return
    val manager = app.container.downloadManager
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val pendingResult = goAsync()

    CoroutineScope(Dispatchers.IO).launch {
      try {
        when (intent.action) {
          ACTION_PAUSE -> {
            manager.pauseDownload(taskId)
          }
          ACTION_RESUME -> {
            manager.resumeDownload(taskId)
          }
          ACTION_CANCEL -> {
            manager.cancelDownload(taskId)
            nm.cancel(taskId.hashCode())
            nm.cancel(taskId.hashCode() + 20000)
          }
        }
      } finally {
        pendingResult.finish()
      }
    }
  }

  companion object {
    const val ACTION_PAUSE = "com.example.download.ACTION_PAUSE"
    const val ACTION_RESUME = "com.example.download.ACTION_RESUME"
    const val ACTION_CANCEL = "com.example.download.ACTION_CANCEL"
    const val EXTRA_TASK_ID = "extra_task_id"
  }
}
