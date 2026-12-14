package com.fktm.app.water

import android.content.Context
import java.io.File
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.Locale

/**
 * 饮水模块的诊断落盘（**只写名字和状态，绝不写 cookie 值**）。
 *
 * 为什么需要它：`GET_CAMPUS_USER_ERROR` 这类错要判断到底是「账号不对」
 * 还是「服务端抽风」，光看界面上一行字不够，得知道当时手里有哪些 cookie、
 * 账号 ID 是什么、服务端 ret 原文是什么。
 *
 * 文件名 `water_diag.txt`，写满 16KB 就轮换，只保留最近一轮，避免越积越大。
 */
object WaterDiag {

    private const val FILE = "water_diag.txt"
    private const val MAX_BYTES = 16 * 1024

    fun file(context: Context): File = File(context.filesDir, FILE)

    private val clock = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US)
    // 诊断日志允许丢弃积压的旧记录，不让慢存储阻塞页面或无限占用内存。
    private val writer = ThreadPoolExecutor(
        1, 1, 30L, TimeUnit.SECONDS, ArrayBlockingQueue(128), ThreadPoolExecutor.DiscardOldestPolicy(),
    ).apply { allowCoreThreadTimeOut(true) }

    fun log(context: Context, event: String, detail: String = "") {
        val app = context.applicationContext
        val time = LocalTime.now()
        writer.execute {
            runCatching {
                val f = file(app)
                if (f.length() > MAX_BYTES) f.delete()
                f.appendText("${time.format(clock)} $event${if (detail.isBlank()) "" else " | $detail"}\n")
            }
        }
    }

    /** cookie 只描述「有哪些名字、几个」，值一律不落盘。 */
    fun cookieSummary(jar: Map<String, String>): String {
        val names = jar.keys.sorted()
        val account = WaterSession.accountId(jar)
        return "account=${WaterSession.maskAccount(account)}(len=${account.length}) " +
            "count=${jar.size} names=$names"
    }
}
