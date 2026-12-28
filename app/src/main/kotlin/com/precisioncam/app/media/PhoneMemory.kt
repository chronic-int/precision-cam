package com.precisioncam.app.media

import android.app.ActivityManager
import android.content.Context
import com.precisioncam.core.performance.MemoryRoom

/** What the app may use at this moment: its own limit, or less when the phone itself has less. Any thread. */
internal object PhoneMemory {
    fun room(context: Context): Long {
        val runtime = Runtime.getRuntime(); val total = runtime.totalMemory(); val free = runtime.freeMemory(); val most = runtime.maxMemory()
        val phone = ActivityManager.MemoryInfo(); val told = runCatching { context.getSystemService(ActivityManager::class.java).getMemoryInfo(phone) }.isSuccess && phone.availMem > 0
        return if (told) MemoryRoom.of(most, total, free, phone.availMem, phone.threshold) else most - (total - free)
    }
}
