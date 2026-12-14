package com.fktm.app.update

import java.io.File

/** 只处理更新器生成的安装包和临时文件。 */
internal fun clearUpdaterCache(dir: File): Int {
    if (!dir.exists()) return 0
    val files = dir.listFiles() ?: throw java.io.IOException("无法读取更新目录")
    var removed = 0
    files.filter { it.isFile && it.name.matches(Regex("tmkey-[A-Za-z0-9._-]+\\.apk(?:\\.part)?")) }
        .forEach {
            if (it.delete()) removed++ else if (it.exists()) throw java.io.IOException("部分缓存无法删除")
        }
    return removed
}
