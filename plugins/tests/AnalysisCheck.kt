package org.telegram.messenger

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

fun main() {
    fun report(s:String)=PluginAnalysis.inspect(s.toByteArray(), false)
    check(report("import math").risk==0)
    check(report("import requests").risk==1)
    check(report("import requests\nauth_key = None").risk==2)
    check(report("import subprocess").risk==2)
    fun archive(path:String):ByteArray {
        val out=ByteArrayOutputStream()
        ZipOutputStream(out).use {
            it.putNextEntry(ZipEntry(path))
            it.write("import socket".toByteArray())
        }
        return out.toByteArray()
    }
    check(PluginAnalysis.inspect(archive("nested/test.py"),true).risk==1)
    check(runCatching { PluginAnalysis.inspect(archive("../test.py"),true) }.isFailure)
    check(runCatching { PluginAnalysis.inspect(byteArrayOf(1),true) }.isFailure)
    check(runCatching { PluginAnalysis.read(byteArrayOf(1,2).inputStream(),1) }.isFailure)
    val index=TaskIndex(listOf("typing animation","remove ads","play games","музыкальный плеер"))
    check(index.rank("Хочу убрать рекламу").first()==1)
    check(index.rank("хочу поиграть в чате").first()==2)
    check(index.rank("анимация ввода").first()==0)
    check(index.rank("безрезультатно").isEmpty())
    repeat(5) { PluginJournal.record("demo","Warning",5) }
    check(PluginJournal.snapshot().single().count==5)
    repeat(350) { PluginJournal.record("test","[abc] Traceback (error $it)",4) }
    check(PluginJournal.snapshot().size==300)
    check(PluginJournal.snapshot().first().plugin=="abc")
    PluginJournal.clear()
    check(PluginJournal.dump().isEmpty())
    println("Analysis, ranking and journal passed")
}
